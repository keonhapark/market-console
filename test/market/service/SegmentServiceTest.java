package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import market.TestDb;
import market.dao.AnalyticsDao;
import market.db.Tx;
import market.domain.CustomerSegment;
import market.domain.DailySales;
import market.domain.DashboardKpi;
import market.domain.Segment;
import market.domain.SegmentSummary;
import market.service.impl.SegmentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 고객 등급 서비스 테스트. AnalyticsDao의 JDBC 구현(W4)이 아직 없어 rfm 결과를 고정한 가짜 DAO를 씁니다. 실제 NTILE 쿼리와 합친 통합 테스트는
 * W4 병합 뒤 추가합니다.
 */
@Tag("db")
class SegmentServiceTest {
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 15, 0);
  private static final LocalDate TODAY = NOW.toLocalDate();

  private FakeAnalyticsDao dao;
  private SegmentService service;

  @BeforeEach
  void setUp() {
    dao = new FakeAnalyticsDao();
    service = new SegmentServiceImpl(new Tx(TestDb.fresh()), dao, () -> NOW);
  }

  private static CustomerSegment row(
      int id, int r, int f, int m, int orders, String amount, int firstDaysAgo) {
    return new CustomerSegment(
        id,
        "고객" + id,
        r,
        f,
        m,
        orders,
        new BigDecimal(amount),
        TODAY.minusDays(firstDaysAgo).atTime(9, 0),
        TODAY.minusDays(1).atTime(9, 0),
        null);
  }

  /** 다섯 등급이 모두 나오도록 고른 고정 RFM 결과입니다(가상 고객). */
  private static List<CustomerSegment> sample() {
    return List.of(
        row(1, 5, 5, 5, 14, "1250000.00", 170),
        row(2, 4, 4, 4, 9, "830000.50", 160),
        row(3, 2, 4, 3, 7, "410000.00", 175),
        row(4, 5, 1, 1, 1, "15900.00", 7),
        row(5, 3, 3, 2, 5, "120000.00", 140),
        row(6, 3, 1, 1, 1, "9900.00", 60),
        row(7, 1, 2, 2, 2, "33000.25", 178));
  }

  // ---- 계획 입력 사례 표 ----

  @Test
  void noOrdersGivesEmpty() {
    dao.rows = List.of();
    assertTrue(service.segments().isEmpty());
    List<SegmentSummary> summary = service.summary();
    assertEquals(5, summary.size());
    for (SegmentSummary s : summary) {
      assertEquals(0, s.customerCount());
      assertEquals(0, BigDecimal.ZERO.compareTo(s.revenue()));
      assertEquals(0.0, s.revenueShare());
    }
  }

  @Test
  void summarySharesSumToOne() {
    dao.rows = sample();
    double sum = service.summary().stream().mapToDouble(SegmentSummary::revenueShare).sum();
    assertEquals(1.0, sum, 0.001);
  }

  // ---- 추가 사례 ----

  @Test
  void segmentsAppliesRulesAndPassesTodayAndWindow() {
    dao.rows = sample();
    List<CustomerSegment> result = service.segments();
    assertEquals(TODAY, dao.lastToday);
    assertEquals(SegmentService.WINDOW_DAYS, dao.lastWindow);
    assertEquals(
        List.of(
            Segment.VIP,
            Segment.VIP,
            Segment.AT_RISK,
            Segment.NEW,
            Segment.LOYAL,
            Segment.REGULAR,
            Segment.REGULAR),
        result.stream().map(CustomerSegment::segment).toList());
    // 점수와 금액은 DAO 값 그대로입니다.
    assertEquals(dao.rows.get(2).totalAmount(), result.get(2).totalAmount());
    assertEquals(dao.rows.get(2).recency(), result.get(2).recency());
  }

  @Test
  void summaryCountsAndRevenuePerSegmentInEnumOrder() {
    dao.rows = sample();
    List<SegmentSummary> summary = service.summary();
    assertEquals(List.of(Segment.values()), summary.stream().map(SegmentSummary::segment).toList());
    SegmentSummary vip = summary.get(0);
    assertEquals(2, vip.customerCount());
    assertEquals(new BigDecimal("2080000.50"), vip.revenue());
    BigDecimal total = new BigDecimal("2668800.75");
    assertEquals(
        new BigDecimal("2080000.50").doubleValue() / total.doubleValue(), vip.revenueShare(), 1e-9);
    SegmentSummary regular = summary.get(4);
    assertEquals(2, regular.customerCount());
    assertEquals(new BigDecimal("42900.25"), regular.revenue());
  }

  @Test
  void allFiveSegmentsAppearInSample() {
    dao.rows = sample();
    Set<Segment> seen = EnumSet.noneOf(Segment.class);
    service.segments().forEach(s -> seen.add(s.segment()));
    assertEquals(EnumSet.allOf(Segment.class), seen);
  }

  @Test
  void zeroRevenueCustomersGiveZeroShareNotNaN() {
    dao.rows = new ArrayList<>(List.of(row(1, 3, 1, 1, 1, "0.00", 60)));
    for (SegmentSummary s : service.summary()) {
      assertEquals(0.0, s.revenueShare());
    }
    assertEquals(1, service.summary().get(4).customerCount());
  }

  /** rfm 결과만 돌려주는 가짜 DAO. 다른 메서드는 이 테스트에서 쓰지 않습니다. */
  private static final class FakeAnalyticsDao implements AnalyticsDao {
    List<CustomerSegment> rows = List.of();
    LocalDate lastToday;
    int lastWindow;

    @Override
    public List<CustomerSegment> rfm(Connection c, LocalDate today, int windowDays) {
      lastToday = today;
      lastWindow = windowDays;
      return rows;
    }

    @Override
    public DashboardKpi kpi(Connection c, LocalDate today) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<DailySales> daily(Connection c, LocalDate from, LocalDate to) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Map<Integer, Double> avgDailySales(Connection c, LocalDateTime now, int windowDays) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Map<Integer, Integer> plannedIncoming(Connection c) {
      throw new UnsupportedOperationException();
    }
  }
}
