package market.service.impl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import market.dao.AnalyticsDao;
import market.dao.ProductDao;
import market.db.Tx;
import market.domain.Product;
import market.domain.ProductQuery;
import market.domain.Risk;
import market.domain.StockForecast;
import market.event.EventBus;
import market.service.ForecastService;
import market.util.Clock;

/**
 * 재고 소진 예측과 발주 제안(C1) 구현입니다.
 *
 * <p>상품 목록, 상품별 일평균 판매량, 입고 예정 합계를 한 번의 읽기에서 가져온 뒤 계산은 메모리에서 합니다. 입고 예정 등록(planAll)은 이 서비스가 부르지 않고
 * 화면이 StockInService로 부릅니다.
 */
public final class ForecastServiceImpl implements ForecastService {
  /** 남은 일수가 이 값 이하이면 CRITICAL입니다. */
  static final double CRITICAL_DAYS = 3;

  /** 남은 일수가 이 값 이하이면 WARNING입니다. */
  static final double WARNING_DAYS = 7;

  /**
   * 올림 전에 빼는 작은 값입니다. 일평균은 "수량 ÷ 14"라 1/14 × 14가 1.0000000000000002처럼 계산되면 올림이 1 커집니다. 수량이 정수라 실제
   * 값과의 차이는 이보다 훨씬 큽니다.
   */
  private static final double CEIL_EPSILON = 1e-9;

  /** 위험도 → 남은 일수(없으면 맨 뒤) → 상품 id 순서입니다. */
  private static final Comparator<StockForecast> ORDER =
      Comparator.comparing(StockForecast::risk)
          .thenComparing(StockForecast::daysLeft, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparingInt(StockForecast::productId);

  private final Tx tx;
  private final AnalyticsDao analytics;
  private final ProductDao products;
  private final Clock clock;

  /**
   * 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param analytics 집계 DAO
   * @param products 상품 DAO(목록만 씀)
   * @param bus 이벤트 버스(읽기 전용 서비스라 쓰지 않지만 생성자 규약을 맞춥니다)
   * @param clock 오늘 날짜를 정하는 시계
   */
  public ForecastServiceImpl(
      Tx tx, AnalyticsDao analytics, ProductDao products, EventBus bus, Clock clock) {
    this.tx = tx;
    this.analytics = analytics;
    this.products = products;
    this.clock = clock;
  }

  @Override
  public List<StockForecast> forecast() {
    LocalDate today = clock.today();
    Snapshot s =
        tx.read(c ->
            new Snapshot(
                products.search(c, ProductQuery.all()),
                analytics.avgDailySales(c, today, WINDOW_DAYS),
                analytics.plannedIncoming(c)));
    List<StockForecast> out = new ArrayList<>(s.products().size());
    for (Product p : s.products()) {
      double avg = s.avgDaily().getOrDefault(p.id(), 0.0);
      int incoming = s.incoming().getOrDefault(p.id(), 0);
      out.add(of(p, avg, incoming));
    }
    out.sort(ORDER);
    return out;
  }

  /** 상품 하나의 예측을 계산합니다. 판매가 없으면 남은 일수는 null이고 위험도는 NO_SALES입니다. */
  static StockForecast of(Product p, double avgDaily, int incoming) {
    Double daysLeft = avgDaily > 0 ? p.stock() / avgDaily : null;
    // 추천 = ceil(일평균 × (리드타임 + 14)) + 안전재고 − 재고 − 입고 예정, 0 미만이면 0
    long demand = (long) Math.ceil(avgDaily * (p.leadTimeDays() + COVER_DAYS) - CEIL_EPSILON);
    long recommended = demand + p.safetyStock() - p.stock() - incoming;
    int qty = (int) Math.min(Integer.MAX_VALUE, Math.max(0, recommended));
    return new StockForecast(
        p.id(), p.name(), p.stock(), avgDaily, daysLeft, incoming, qty, risk(daysLeft));
  }

  private static Risk risk(Double daysLeft) {
    if (daysLeft == null) {
      return Risk.NO_SALES;
    }
    if (daysLeft <= CRITICAL_DAYS) {
      return Risk.CRITICAL;
    }
    return daysLeft <= WARNING_DAYS ? Risk.WARNING : Risk.OK;
  }

  /** 한 번의 읽기에서 가져온 원자료입니다. */
  private record Snapshot(
      List<Product> products, Map<Integer, Double> avgDaily, Map<Integer, Integer> incoming) {}
}
