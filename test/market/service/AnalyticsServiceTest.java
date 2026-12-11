package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import market.TestDb;
import market.dao.jdbc.JdbcAnalyticsDao;
import market.db.ConnectionProvider;
import market.db.Tx;
import market.domain.CustomerSegment;
import market.domain.DailySales;
import market.domain.DashboardKpi;
import market.error.ValidationException;
import market.event.EventBus;
import market.service.impl.AnalyticsServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("db")
class AnalyticsServiceTest {
  /** 테스트의 "지금"은 2026-12-11 15:00으로 고정합니다. */
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 15, 0);

  private static final LocalDate TODAY = NOW.toLocalDate();

  private ConnectionProvider provider;
  private Tx tx;
  private JdbcAnalyticsDao dao;
  private AnalyticsService service;
  private SalesFixture fx;

  @BeforeEach
  void setUp() {
    provider = TestDb.fresh();
    tx = new Tx(provider);
    dao = new JdbcAnalyticsDao();
    Clock clock = () -> NOW;
    service = new AnalyticsServiceImpl(tx, dao, new EventBus(), clock);
    fx = new SalesFixture(provider);
  }

  private static void assertMoney(String expected, BigDecimal actual) {
    assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> expected + " != " + actual);
  }

  // ---- 계획 입력 사례 ----

  @Test
  void kpiOnEmptyDb() {
    DashboardKpi k = service.kpi();
    assertMoney("0", k.todaySales());
    assertMoney("0", k.yesterdaySales());
    assertEquals(0, k.todayOrders());
    assertEquals(0, k.yesterdayOrders());
    assertMoney("0", k.averageOrderValue());
    assertEquals(0, k.lowStockCount());
  }

  @Test
  void kpiTodayVsYesterday() throws SQLException {
    int p = fx.product("펜", 10_000, 100, 10, 3);
    int cu = fx.customer("가상 고객");
    fx.paid(cu, NOW.minusHours(2), p, 1, 10_000);
    fx.paid(cu, NOW.minusHours(1), p, 3, 10_000);
    fx.paid(cu, NOW.minusDays(1), p, 2, 10_000);

    DashboardKpi k = service.kpi();
    assertMoney("40000", k.todaySales());
    assertEquals(2, k.todayOrders());
    assertMoney("20000", k.yesterdaySales());
    assertEquals(1, k.yesterdayOrders());
    assertMoney("20000", k.averageOrderValue());
  }

  @Test
  void dailyFillsGaps() throws SQLException {
    int p = fx.product("펜", 1_000, 100, 10, 3);
    int cu = fx.customer("가상 고객");
    fx.paid(cu, NOW.minusDays(6), p, 1, 1_000);
    fx.paid(cu, NOW.minusDays(3), p, 2, 1_000);
    fx.paid(cu, NOW.minusDays(3).minusHours(1), p, 1, 1_000);
    fx.paid(cu, NOW, p, 5, 1_000);

    List<DailySales> days = service.daily(7);
    assertEquals(7, days.size());
    assertEquals(TODAY.minusDays(6), days.get(0).date());
    assertEquals(TODAY, days.get(6).date());
    assertMoney("1000", days.get(0).amount());
    assertMoney("0", days.get(1).amount());
    assertEquals(0, days.get(1).orderCount());
    assertMoney("3000", days.get(3).amount());
    assertEquals(2, days.get(3).orderCount());
    assertMoney("5000", days.get(6).amount());
    long empty = days.stream().filter(d -> d.orderCount() == 0).count();
    assertEquals(4, empty);
  }

  @Test
  void rfmUsesNtile() throws SQLException {
    int p = fx.product("펜", 1_000, 1_000, 10, 3);
    // 고객 5명: 최근성, 빈도, 금액이 모두 다르게. i번째 고객은 (5-i)일 전에 마지막 주문, i+1건, 금액 (i+1)만 원 단위
    int[] ids = new int[5];
    for (int i = 0; i < 5; i++) {
      ids[i] = fx.customer("가상 고객 " + i);
      for (int n = 0; n <= i; n++) {
        fx.paid(ids[i], NOW.minusDays(5 - i).minusHours(n), p, i + 1, 1_000);
      }
    }

    List<CustomerSegment> rows = tx.read(c -> dao.rfm(c, TODAY, SegmentService.WINDOW_DAYS));
    assertEquals(5, rows.size());
    Map<Integer, CustomerSegment> byId =
        rows.stream().collect(Collectors.toMap(CustomerSegment::customerId, Function.identity()));
    for (CustomerSegment s : rows) {
      assertTrue(s.recency() >= 1 && s.recency() <= 5, "R 범위: " + s);
      assertTrue(s.frequency() >= 1 && s.frequency() <= 5, "F 범위: " + s);
      assertTrue(s.monetary() >= 1 && s.monetary() <= 5, "M 범위: " + s);
      assertEquals(null, s.segment(), "segment는 서비스(W3)가 채웁니다");
    }
    CustomerSegment newest = byId.get(ids[4]);
    assertEquals(5, newest.recency(), "가장 최근 주문 고객의 R=5");
    assertEquals(5, newest.frequency());
    assertEquals(5, newest.monetary());
    assertEquals(1, byId.get(ids[0]).recency());
    assertEquals(5, newest.orderCount());
    assertMoney("25000", newest.totalAmount());
  }

  // ---- 표 밖 경계 사례 ----

  @Test
  void kpiExcludesCancelledAndCountsLowStock() throws SQLException {
    int low = fx.product("부족", 1_000, 3, 10, 3);
    fx.product("딱 안전 재고", 1_000, 10, 10, 3);
    fx.product("충분", 1_000, 50, 10, 3);
    int cu = fx.customer("가상 고객");
    fx.paid(cu, NOW.minusHours(1), low, 1, 1_000);
    fx.order(cu, NOW.minusHours(1), "CANCELLED", low, 9, 1_000);
    fx.order(cu, NOW.minusDays(1), "CANCELLED", low, 9, 1_000);
    fx.order(cu, NOW.minusHours(1), "DELIVERED", low, 2, 1_000);

    DashboardKpi k = service.kpi();
    assertMoney("3000", k.todaySales());
    assertEquals(2, k.todayOrders());
    assertMoney("0", k.yesterdaySales());
    assertEquals(0, k.yesterdayOrders());
    assertMoney("1500", k.averageOrderValue());
    assertEquals(1, k.lowStockCount(), "재고가 안전 재고보다 적은 상품만 셉니다");
  }

  @Test
  void kpiAverageOrderValueUsesTodayOnly() throws SQLException {
    int p = fx.product("펜", 10_000, 100, 10, 3);
    int cu = fx.customer("가상 고객");
    fx.paid(cu, NOW.minusHours(2), p, 1, 10_000);
    fx.paid(cu, NOW.minusHours(1), p, 3, 10_000);
    fx.paid(cu, NOW.minusDays(1), p, 5, 10_000);

    // 오늘 기준이면 40000 ÷ 2 = 20000, 이틀 치로 잘못 계산하면 90000 ÷ 3 = 30000
    assertMoney("20000", service.kpi().averageOrderValue());
  }

  @Test
  void rfmScoresColumnsIndependently() throws SQLException {
    int p = fx.product("펜", 1_000, 10_000, 10, 3);
    // 최근일수록 주문 수는 적고 금액은 크게 만들어 R·F·M 순위가 서로 다르게 합니다.
    int[] ids = new int[5];
    for (int i = 0; i < 5; i++) {
      ids[i] = fx.customer("가상 고객 " + i);
      LocalDateTime last = NOW.minusDays(5 - i);
      fx.paid(ids[i], last, p, (i + 1) * 10, 1_000);
      for (int n = 1; n < 5 - i; n++) {
        fx.paid(ids[i], last.minusDays(n), p, 1, 1_000);
      }
    }

    Map<Integer, CustomerSegment> byId =
        tx.read(c -> dao.rfm(c, TODAY, SegmentService.WINDOW_DAYS)).stream()
            .collect(Collectors.toMap(CustomerSegment::customerId, Function.identity()));
    CustomerSegment newest = byId.get(ids[4]);
    assertEquals(
        List.of(5, 1, 5), List.of(newest.recency(), newest.frequency(), newest.monetary()));
    CustomerSegment oldest = byId.get(ids[0]);
    assertEquals(
        List.of(1, 5, 1), List.of(oldest.recency(), oldest.frequency(), oldest.monetary()));
  }

  @Test
  void rfmTiesGetSameScore() throws SQLException {
    int p = fx.product("펜", 1_000, 10_000, 10, 3);
    // 고객 10명 중 주문 수·금액이 같은 두 고객(3, 4번)이 NTILE 경계(2구간/3구간)에 걸리게 합니다.
    int[] orders = {1, 2, 3, 5, 5, 6, 7, 8, 9, 10};
    int[] ids = new int[orders.length];
    for (int i = 0; i < orders.length; i++) {
      ids[i] = fx.customer("가상 고객 " + i);
      for (int n = 0; n < orders[i]; n++) {
        fx.paid(ids[i], NOW.minusDays(1 + n).minusMinutes(i), p, 1, 1_000);
      }
    }

    Map<Integer, CustomerSegment> byId =
        tx.read(c -> dao.rfm(c, TODAY, SegmentService.WINDOW_DAYS)).stream()
            .collect(Collectors.toMap(CustomerSegment::customerId, Function.identity()));
    CustomerSegment a = byId.get(ids[3]);
    CustomerSegment b = byId.get(ids[4]);
    assertEquals(a.frequency(), b.frequency(), "주문 수가 같으면 F가 같아야 합니다");
    assertEquals(a.monetary(), b.monetary(), "금액이 같으면 M이 같아야 합니다");
    assertEquals(3, a.frequency(), "경계에 걸친 같은 값은 위 구간으로 맞춥니다");
  }

  @Test
  void rfmWithFewerThanFiveCustomersTopsAtCount() throws SQLException {
    int p = fx.product("펜", 1_000, 1_000, 10, 3);
    int[] ids = new int[3];
    for (int i = 0; i < 3; i++) {
      ids[i] = fx.customer("가상 고객 " + i);
      fx.paid(ids[i], NOW.minusDays(3 - i), p, i + 1, 1_000);
    }

    Map<Integer, CustomerSegment> byId =
        tx.read(c -> dao.rfm(c, TODAY, SegmentService.WINDOW_DAYS)).stream()
            .collect(Collectors.toMap(CustomerSegment::customerId, Function.identity()));
    assertEquals(3, byId.get(ids[2]).recency(), "고객이 3명이면 NTILE(5)의 최고 점수는 3입니다");
    assertEquals(1, byId.get(ids[0]).recency());
  }

  @Test
  void rfmFirstOrderIgnoresCancelled() throws SQLException {
    int p = fx.product("펜", 1_000, 1_000, 10, 3);
    int cu = fx.customer("가상 고객");
    fx.order(cu, NOW.minusDays(300), "CANCELLED", p, 1, 1_000);
    fx.paid(cu, NOW.minusDays(10), p, 1, 1_000);

    CustomerSegment s = tx.read(c -> dao.rfm(c, TODAY, SegmentService.WINDOW_DAYS)).get(0);
    assertEquals(NOW.minusDays(10), s.firstOrderAt(), "취소된 더 오래된 주문은 첫 주문이 아닙니다");
  }

  @Test
  void kpiIgnoresTwoDaysAgoAndFuture() throws SQLException {
    int p = fx.product("펜", 1_000, 100, 10, 3);
    int cu = fx.customer("가상 고객");
    fx.paid(cu, TODAY.minusDays(1).atStartOfDay().minusSeconds(1), p, 1, 1_000);
    fx.paid(cu, TODAY.plusDays(1).atStartOfDay(), p, 1, 1_000);
    fx.paid(cu, TODAY.atStartOfDay(), p, 1, 1_000);
    fx.paid(cu, TODAY.minusDays(1).atStartOfDay(), p, 1, 1_000);

    DashboardKpi k = service.kpi();
    assertEquals(1, k.todayOrders());
    assertEquals(1, k.yesterdayOrders());
  }

  @Test
  void dailyOnEmptyDbIsAllZero() {
    List<DailySales> days = service.daily(14);
    assertEquals(14, days.size());
    assertTrue(days.stream().allMatch(d -> d.orderCount() == 0 && d.amount().signum() == 0));
  }

  @Test
  void dailyRejectsBadDays() {
    assertThrows(ValidationException.class, () -> service.daily(0));
    assertThrows(ValidationException.class, () -> service.daily(-1));
    assertThrows(ValidationException.class, () -> service.daily(367));
    assertEquals(366, service.daily(366).size());
  }

  @Test
  void rfmOnEmptyDbIsEmpty() {
    assertTrue(tx.read(c -> dao.rfm(c, TODAY, SegmentService.WINDOW_DAYS)).isEmpty());
  }

  @Test
  void rfmExcludesCancelledAndOutsideWindow() throws SQLException {
    int p = fx.product("펜", 1_000, 1_000, 10, 3);
    int onlyCancelled = fx.customer("취소만");
    fx.order(onlyCancelled, NOW.minusDays(1), "CANCELLED", p, 1, 1_000);
    int old = fx.customer("오래전");
    fx.paid(old, TODAY.minusDays(181).atTime(12, 0), p, 1, 1_000);
    int mixed = fx.customer("섞임");
    fx.paid(mixed, NOW.minusDays(2), p, 1, 1_000);
    fx.order(mixed, NOW.minusDays(1), "CANCELLED", p, 5, 1_000);
    fx.paid(mixed, TODAY.minusDays(200).atTime(9, 0), p, 1, 1_000);

    List<CustomerSegment> rows = tx.read(c -> dao.rfm(c, TODAY, SegmentService.WINDOW_DAYS));
    assertEquals(1, rows.size());
    CustomerSegment s = rows.get(0);
    assertEquals(mixed, s.customerId());
    assertEquals(1, s.orderCount(), "기간 밖·취소 주문은 세지 않습니다");
    assertMoney("1000", s.totalAmount());
    assertEquals(NOW.minusDays(2), s.lastOrderAt());
    assertEquals(
        TODAY.minusDays(200).atTime(9, 0), s.firstOrderAt(), "첫 주문 시각은 기간과 상관없이 가장 이른 주문입니다");
  }
}
