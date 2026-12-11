package market.dao.jdbc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import market.dao.AnalyticsDao;
import market.domain.CustomerSegment;
import market.domain.DailySales;
import market.domain.DashboardKpi;
import market.util.SalesWindow;

/**
 * 대시보드·예측·등급용 집계 쿼리의 MySQL 구현입니다.
 *
 * <p>기간 조건은 모두 {@code ordered_at >= 시작 AND ordered_at < 끝}(반열린 구간)으로 써서 {@code
 * idx_orders_ordered_at} 인덱스를 탈 수 있게 합니다. 시각은 {@code LocalDateTime}으로 그대로 넘겨 JVM 시간대와 상관없이 DATETIME
 * 값과 맞춥니다. {@code DATE(ordered_at) = ?}처럼 열에 함수를 씌우지 않습니다. 취소 주문은 모든 집계에서 뺍니다.
 */
public final class JdbcAnalyticsDao implements AnalyticsDao {
  private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2);

  /** 어제 0시부터 내일 0시 전까지의 주문을 한 번에 읽어 오늘·어제로 나눕니다. */
  private static final String KPI_ORDERS_SQL =
      """
      SELECT
        COALESCE(SUM(CASE WHEN ordered_at >= ? THEN total_amount END), 0) AS today_sales,
        COALESCE(SUM(CASE WHEN ordered_at <  ? THEN total_amount END), 0) AS yesterday_sales,
        COUNT(CASE WHEN ordered_at >= ? THEN 1 END) AS today_orders,
        COUNT(CASE WHEN ordered_at <  ? THEN 1 END) AS yesterday_orders
      FROM orders
      WHERE status <> 'CANCELLED' AND ordered_at >= ? AND ordered_at < ?
      """;

  /** 재고가 안전 재고보다 적은 상품 수입니다. */
  private static final String LOW_STOCK_SQL =
      "SELECT COUNT(*) FROM products WHERE stock < safety_stock";

  private static final String DAILY_SQL =
      """
      SELECT DATE(ordered_at) AS d, SUM(total_amount) AS amount, COUNT(*) AS cnt
      FROM orders
      WHERE status <> 'CANCELLED' AND ordered_at >= ? AND ordered_at < ?
      GROUP BY DATE(ordered_at)
      """;

  private static final String AVG_DAILY_SQL =
      """
      SELECT oi.product_id, SUM(oi.quantity) AS qty
      FROM orders o
      JOIN order_items oi ON oi.order_id = o.id
      WHERE o.status <> 'CANCELLED' AND o.ordered_at >= ? AND o.ordered_at <= ?
      GROUP BY oi.product_id
      """;

  private static final String PLANNED_SQL =
      """
      SELECT product_id, SUM(quantity) AS qty
      FROM stock_ins
      WHERE status = 'PLANNED'
      GROUP BY product_id
      """;

  /**
   * 기간 안 주문을 고객별로 모은 뒤 R·F·M을 각각 NTILE(5)로 1~5점으로 나눕니다. 오름차순으로 나누므로 마지막 주문이 가장 최근인 고객, 주문이 가장 많은
   * 고객, 금액이 가장 큰 고객이 높은 점수입니다. NTILE은 같은 값도 경계에서 다른 구간으로 나누므로, 값이 같은 고객끼리는 그중 가장 높은 구간(MAX)으로 맞춥니다.
   * 그래서 주문 이력이 같은 두 고객이 id 때문에 다른 등급이 되지 않습니다. 고객이 5명보다 적으면 최고 점수는 고객 수입니다(NTILE 동작). 첫 주문 시각은 기간과
   * 상관없이 그 고객의 가장 이른 주문(취소 제외)이라 "신규" 판정(W3)에 씁니다.
   */
  private static final String RFM_SQL =
      """
      WITH agg AS (
        SELECT o.customer_id,
               COUNT(*) AS order_count,
               SUM(o.total_amount) AS total_amount,
               MAX(o.ordered_at) AS last_at
        FROM orders o
        WHERE o.status <> 'CANCELLED' AND o.ordered_at >= ? AND o.ordered_at < ?
        GROUP BY o.customer_id
      ),
      tiles AS (
        SELECT a.*,
               NTILE(5) OVER (ORDER BY a.last_at, a.customer_id) AS r0,
               NTILE(5) OVER (ORDER BY a.order_count, a.customer_id) AS f0,
               NTILE(5) OVER (ORDER BY a.total_amount, a.customer_id) AS m0
        FROM agg a
      )
      SELECT t.customer_id, cu.name, t.order_count, t.total_amount, t.last_at,
             (SELECT MIN(f.ordered_at) FROM orders f
               WHERE f.customer_id = t.customer_id AND f.status <> 'CANCELLED') AS first_at,
             MAX(t.r0) OVER (PARTITION BY t.last_at) AS r,
             MAX(t.f0) OVER (PARTITION BY t.order_count) AS f,
             MAX(t.m0) OVER (PARTITION BY t.total_amount) AS m
      FROM tiles t
      JOIN customers cu ON cu.id = t.customer_id
      ORDER BY t.customer_id
      """;

  /** 기본 생성자입니다. 상태가 없어 하나를 여러 서비스가 함께 써도 됩니다. */
  public JdbcAnalyticsDao() {
    // 상태 없음
  }

  @Override
  public DashboardKpi kpi(Connection c, LocalDate today) throws SQLException {
    LocalDateTime todayStart = today.atStartOfDay();
    LocalDateTime yesterdayStart = today.minusDays(1).atStartOfDay();
    LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
    BigDecimal todaySales;
    BigDecimal yesterdaySales;
    int todayOrders;
    int yesterdayOrders;
    try (PreparedStatement ps = c.prepareStatement(KPI_ORDERS_SQL)) {
      ps.setObject(1, todayStart);
      ps.setObject(2, todayStart);
      ps.setObject(3, todayStart);
      ps.setObject(4, todayStart);
      ps.setObject(5, yesterdayStart);
      ps.setObject(6, tomorrowStart);
      try (ResultSet rs = ps.executeQuery()) {
        requireRow(rs);
        todaySales = money(rs.getBigDecimal("today_sales"));
        yesterdaySales = money(rs.getBigDecimal("yesterday_sales"));
        todayOrders = rs.getInt("today_orders");
        yesterdayOrders = rs.getInt("yesterday_orders");
      }
    }
    // 평균 객단가는 오늘 주문 기준입니다. 주문이 없으면 0으로 나누지 않고 0을 돌려줍니다.
    BigDecimal aov =
        todayOrders == 0
            ? ZERO_MONEY
            : todaySales.divide(BigDecimal.valueOf(todayOrders), 2, RoundingMode.HALF_UP);
    int lowStock;
    try (PreparedStatement ps = c.prepareStatement(LOW_STOCK_SQL);
        ResultSet rs = ps.executeQuery()) {
      requireRow(rs);
      lowStock = rs.getInt(1);
    }
    return new DashboardKpi(
        todaySales, yesterdaySales, todayOrders, yesterdayOrders, aov, lowStock);
  }

  @Override
  public List<DailySales> daily(Connection c, LocalDate from, LocalDate to) throws SQLException {
    if (from.isAfter(to)) {
      return List.of();
    }
    Map<LocalDate, DailySales> found = new HashMap<>();
    try (PreparedStatement ps = c.prepareStatement(DAILY_SQL)) {
      ps.setObject(1, from.atStartOfDay());
      ps.setObject(2, to.plusDays(1).atStartOfDay());
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          LocalDate d = rs.getObject("d", LocalDate.class);
          found.put(d, new DailySales(d, money(rs.getBigDecimal("amount")), rs.getInt("cnt")));
        }
      }
    }
    // 판매가 없는 날도 0으로 채워 차트의 x축이 끊기지 않게 합니다.
    List<DailySales> out = new ArrayList<>();
    for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
      out.add(found.getOrDefault(d, new DailySales(d, ZERO_MONEY, 0)));
    }
    return out;
  }

  @Override
  public Map<Integer, Double> avgDailySales(Connection c, LocalDateTime now, int windowDays)
      throws SQLException {
    if (windowDays <= 0) {
      throw new IllegalArgumentException("windowDays는 1 이상이어야 합니다: " + windowDays);
    }
    // 어제까지 windowDays일에 오늘 지금까지를 더해, 시뮬레이터가 만든 오늘 판매가 바로 예측에 반영되게 합니다.
    double days = SalesWindow.seconds(now, windowDays) / (double) SalesWindow.DAY_SECONDS;
    Map<Integer, Double> out = new HashMap<>();
    try (PreparedStatement ps = c.prepareStatement(AVG_DAILY_SQL)) {
      ps.setObject(1, SalesWindow.start(now, windowDays));
      ps.setObject(2, now);
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          out.put(rs.getInt("product_id"), rs.getLong("qty") / days);
        }
      }
    }
    return out;
  }

  @Override
  public Map<Integer, Integer> plannedIncoming(Connection c) throws SQLException {
    Map<Integer, Integer> out = new HashMap<>();
    try (PreparedStatement ps = c.prepareStatement(PLANNED_SQL);
        ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        // 합계가 INT 범위를 넘을 수 있어 long으로 읽고 상한에서 자릅니다.
        long qty = rs.getLong("qty");
        out.put(rs.getInt("product_id"), (int) Math.min(qty, Integer.MAX_VALUE));
      }
    }
    return out;
  }

  @Override
  public List<CustomerSegment> rfm(Connection c, LocalDate today, int windowDays)
      throws SQLException {
    if (windowDays <= 0) {
      throw new IllegalArgumentException("windowDays는 1 이상이어야 합니다: " + windowDays);
    }
    List<CustomerSegment> out = new ArrayList<>();
    try (PreparedStatement ps = c.prepareStatement(RFM_SQL)) {
      // 오늘 주문까지 포함하고, 내일 0시 이후(미래 시각) 주문은 뺍니다.
      ps.setObject(1, today.minusDays(windowDays).atStartOfDay());
      ps.setObject(2, today.plusDays(1).atStartOfDay());
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          out.add(
              new CustomerSegment(
                  rs.getInt("customer_id"),
                  rs.getString("name"),
                  rs.getInt("r"),
                  rs.getInt("f"),
                  rs.getInt("m"),
                  rs.getInt("order_count"),
                  money(rs.getBigDecimal("total_amount")),
                  rs.getObject("first_at", LocalDateTime.class),
                  rs.getObject("last_at", LocalDateTime.class),
                  null));
        }
      }
    }
    return out;
  }

  /** GROUP BY 없는 집계 쿼리는 행이 항상 하나입니다. 없으면 드라이버나 쿼리가 잘못된 것이라 SQLException으로 알립니다. */
  private static void requireRow(ResultSet rs) throws SQLException {
    if (!rs.next()) {
      throw new SQLException("집계 결과 행이 없습니다");
    }
  }

  /** 금액을 scale 2로 맞춥니다. SUM 결과의 scale이 드라이버마다 달라 비교·표시가 흔들리지 않게 합니다. */
  private static BigDecimal money(BigDecimal v) {
    return v == null ? ZERO_MONEY : v.setScale(2, RoundingMode.HALF_UP);
  }
}
