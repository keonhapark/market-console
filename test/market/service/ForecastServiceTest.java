package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import market.TestDb;
import market.dao.jdbc.JdbcAnalyticsDao;
import market.db.ConnectionProvider;
import market.db.Tx;
import market.domain.Risk;
import market.domain.StockForecast;
import market.event.EventBus;
import market.service.impl.ForecastServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("db")
class ForecastServiceTest {
  /** 테스트의 "지금"은 2026-12-11 15:00으로 고정합니다. */
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 15, 0);

  private static final double EPS = 1e-9;

  private ForecastService service;
  private SalesFixture fx;
  private int customer;

  @BeforeEach
  void setUp() throws SQLException {
    ConnectionProvider provider = TestDb.fresh();
    service =
        new ForecastServiceImpl(
            new Tx(provider),
            new JdbcAnalyticsDao(),
            new ProductSearchOnlyDao(),
            new EventBus(),
            () -> NOW);
    fx = new SalesFixture(provider);
    customer = fx.customer("가상 고객");
  }

  /** 1일 전부터 14일 전까지 하루 perDay개씩 판매합니다(합계 perDay × 14). */
  private void sellDaily(int productId, int perDay, String status) throws SQLException {
    for (int d = 1; d <= ForecastService.WINDOW_DAYS; d++) {
      fx.order(customer, NOW.minusDays(d), status, productId, perDay, 1_000);
    }
  }

  private StockForecast only() {
    List<StockForecast> all = service.forecast();
    assertEquals(1, all.size());
    return all.get(0);
  }

  private StockForecast find(int productId) {
    return service.forecast().stream()
        .filter(f -> f.productId() == productId)
        .findFirst()
        .orElseThrow();
  }

  // ---- 계획 입력 사례 ----

  @Test
  void computesDaysLeftAndQty() throws SQLException {
    int p = fx.product("펜", 1_000, 4, 10, 3);
    sellDaily(p, 2, "PAID");

    StockForecast f = only();
    assertEquals(2.0, f.avgDailySales(), EPS);
    assertEquals(2.0, f.daysLeft(), EPS);
    assertEquals(0, f.incoming());
    assertEquals(40, f.recommendedQty(), "ceil(2×17)+10−4");
    assertEquals(Risk.CRITICAL, f.risk());
    assertEquals(4, f.stock());
    assertEquals("펜", f.productName());
  }

  @Test
  void incomingReducesRecommendation() throws SQLException {
    int p = fx.product("펜", 1_000, 4, 10, 3);
    sellDaily(p, 2, "PAID");
    fx.plannedStockIn(p, 15);
    fx.receivedStockIn(p, 100); // 이미 입고된 건은 재고에 반영된 것이라 입고 예정에서 뺍니다

    StockForecast f = only();
    assertEquals(15, f.incoming());
    assertEquals(25, f.recommendedQty());
  }

  @Test
  void cancelledExcluded() throws SQLException {
    int p = fx.product("펜", 1_000, 4, 10, 3);
    sellDaily(p, 1, "PAID");
    sellDaily(p, 1, "CANCELLED");

    assertEquals(1.0, only().avgDailySales(), EPS);
  }

  @Test
  void outsideWindowExcluded() throws SQLException {
    int p = fx.product("펜", 1_000, 100, 10, 3);
    fx.paid(customer, NOW.minusDays(15), p, 70, 1_000);
    fx.paid(customer, NOW.minusDays(14), p, 14, 1_000);

    assertEquals(1.0, only().avgDailySales(), EPS, "14일 전은 포함, 15일 전은 제외");
  }

  @Test
  void noSalesGivesNullDaysLeft() throws SQLException {
    fx.product("펜", 1_000, 4, 10, 3);

    StockForecast f = only();
    assertNull(f.daysLeft());
    assertEquals(0.0, f.avgDailySales(), EPS);
    assertEquals(Risk.NO_SALES, f.risk());
    assertEquals(6, f.recommendedQty(), "max(0, 10−4)");
  }

  // ---- 표 밖 경계 사례 ----

  @Test
  void emptyDbGivesEmptyList() {
    assertTrue(service.forecast().isEmpty());
  }

  @Test
  void noSalesAboveSafetyRecommendsZero() throws SQLException {
    fx.product("펜", 1_000, 50, 10, 3);
    assertEquals(0, only().recommendedQty());
  }

  @Test
  void todayAndFutureSalesExcluded() throws SQLException {
    int p = fx.product("펜", 1_000, 100, 10, 3);
    fx.paid(customer, NOW.minusMinutes(1), p, 50, 1_000);
    fx.paid(customer, NOW.plusDays(1), p, 50, 1_000);

    assertEquals(Risk.NO_SALES, only().risk(), "평균은 오늘 이전 14일(완결된 날)만 씁니다");
  }

  @Test
  void windowBoundaryAtMidnight() throws SQLException {
    int p = fx.product("펜", 1_000, 100, 10, 3);
    LocalDateTime windowStart = NOW.toLocalDate().minusDays(14).atStartOfDay();
    fx.paid(customer, windowStart, p, 14, 1_000);
    fx.paid(customer, windowStart.minusSeconds(1), p, 70, 1_000);
    fx.paid(customer, NOW.toLocalDate().atStartOfDay().minusSeconds(1), p, 14, 1_000);

    assertEquals(2.0, only().avgDailySales(), EPS, "14일 전 0시와 어제 23:59:59는 포함, 그 전은 제외");
  }

  @Test
  void plannedIncomingIsSummed() throws SQLException {
    int p = fx.product("펜", 1_000, 4, 10, 3);
    fx.plannedStockIn(p, 3);
    fx.plannedStockIn(p, 2);

    StockForecast f = only();
    assertEquals(5, f.incoming());
    assertEquals(1, f.recommendedQty(), "max(0, 10−4−5)");
  }

  @Test
  void riskBoundaries() throws SQLException {
    int three = fx.product("3일", 1_000, 6, 0, 0);
    int seven = fx.product("7일", 1_000, 14, 0, 0);
    int overSeven = fx.product("7.5일", 1_000, 15, 0, 0);
    int zeroStock = fx.product("품절", 1_000, 0, 0, 0);
    for (int p : new int[] {three, seven, overSeven, zeroStock}) {
      sellDaily(p, 2, "PAID");
    }

    assertEquals(Risk.CRITICAL, find(three).risk());
    assertEquals(Risk.WARNING, find(seven).risk());
    assertEquals(Risk.OK, find(overSeven).risk());
    assertEquals(0.0, find(zeroStock).daysLeft(), EPS);
    assertEquals(Risk.CRITICAL, find(zeroStock).risk());
  }

  @Test
  void sortsByRiskThenDaysLeft() throws SQLException {
    int ok = fx.product("OK", 1_000, 100, 0, 0);
    int noSales = fx.product("판매 없음", 1_000, 0, 0, 0);
    int warning = fx.product("WARNING", 1_000, 12, 0, 0);
    int critical2 = fx.product("CRITICAL 2일", 1_000, 4, 0, 0);
    int critical1 = fx.product("CRITICAL 1일", 1_000, 2, 0, 0);
    for (int p : new int[] {ok, warning, critical2, critical1}) {
      sellDaily(p, 2, "PAID");
    }

    List<Integer> order = service.forecast().stream().map(StockForecast::productId).toList();
    assertEquals(List.of(critical1, critical2, warning, ok, noSales), order);
  }

  @Test
  void fractionalAverageCeilsWithoutFloatingError() throws SQLException {
    int p = fx.product("펜", 1_000, 0, 0, 0);
    fx.paid(customer, NOW.minusDays(3), p, 1, 1_000);

    StockForecast f = only();
    assertEquals(1.0 / 14, f.avgDailySales(), EPS);
    assertEquals(1, f.recommendedQty(), "ceil(1/14 × 14) = 1 (부동소수 오차로 2가 되면 안 됨)");
  }
}
