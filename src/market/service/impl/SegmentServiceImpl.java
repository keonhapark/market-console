package market.service.impl;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import market.dao.AnalyticsDao;
import market.db.Tx;
import market.domain.CustomerSegment;
import market.domain.Segment;
import market.domain.SegmentSummary;
import market.service.SegmentService;
import market.util.Clock;

/** 고객 등급 분석(C4). AnalyticsDao.rfm의 NTILE 점수에 SegmentRules를 적용합니다. 읽기만 하므로 이벤트를 발행하지 않습니다. */
public final class SegmentServiceImpl implements SegmentService {
  private final Tx tx;
  private final AnalyticsDao analytics;
  private final Clock clock;

  /**
   * 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param analytics 집계 DAO
   * @param clock 기준일을 정하는 시계
   */
  public SegmentServiceImpl(Tx tx, AnalyticsDao analytics, Clock clock) {
    this.tx = tx;
    this.analytics = analytics;
    this.clock = clock;
  }

  @Override
  public List<CustomerSegment> segments() {
    LocalDate today = clock.today();
    List<CustomerSegment> rows = tx.read(c -> analytics.rfm(c, today, WINDOW_DAYS));
    List<CustomerSegment> result = new ArrayList<>(rows.size());
    for (CustomerSegment s : rows) {
      Segment seg =
          SegmentRules.classify(
              s.recency(), s.frequency(), s.monetary(), s.orderCount(), s.firstOrderAt(), today);
      result.add(
          new CustomerSegment(
              s.customerId(),
              s.customerName(),
              s.recency(),
              s.frequency(),
              s.monetary(),
              s.orderCount(),
              s.totalAmount(),
              s.firstOrderAt(),
              s.lastOrderAt(),
              seg));
    }
    return List.copyOf(result);
  }

  @Override
  public List<SegmentSummary> summary() {
    // 주문이 없는 등급도 0명·0원으로 채워 다섯 등급을 항상 같은 순서로 돌려줍니다.
    Map<Segment, Integer> counts = new EnumMap<>(Segment.class);
    Map<Segment, BigDecimal> revenue = new EnumMap<>(Segment.class);
    for (Segment seg : Segment.values()) {
      counts.put(seg, 0);
      revenue.put(seg, BigDecimal.ZERO);
    }
    BigDecimal total = BigDecimal.ZERO;
    for (CustomerSegment s : segments()) {
      counts.merge(s.segment(), 1, Integer::sum);
      revenue.merge(s.segment(), s.totalAmount(), BigDecimal::add);
      total = total.add(s.totalAmount());
    }
    List<SegmentSummary> result = new ArrayList<>();
    for (Segment seg : Segment.values()) {
      result.add(
          new SegmentSummary(
              seg, counts.get(seg), revenue.get(seg), share(revenue.get(seg), total)));
    }
    return List.copyOf(result);
  }

  /** 매출 비중(0~1). 전체 매출이 0이면 0으로 나누지 않고 0.0입니다. */
  private static double share(BigDecimal part, BigDecimal total) {
    if (total.signum() == 0) {
      return 0.0;
    }
    return part.divide(total, MathContext.DECIMAL64).doubleValue();
  }
}
