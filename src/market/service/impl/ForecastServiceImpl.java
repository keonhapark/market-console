package market.service.impl;

import java.math.BigInteger;
import java.time.LocalDateTime;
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
import market.util.SalesWindow;

/**
 * 재고 소진 예측과 발주 제안(C1) 구현입니다.
 *
 * <p>상품 목록, 상품별 일평균 판매량, 입고 예정 합계를 한 번의 읽기에서 가져온 뒤 계산은 메모리에서 합니다. 입고 예정 등록(planAll)은 이 서비스가 부르지 않고
 * 화면이 StockInService로 부릅니다.
 */
public final class ForecastServiceImpl implements ForecastService {
  /** 남은 일수가 이 값 이하이면 CRITICAL입니다. */
  static final int CRITICAL_DAYS = 3;

  /** 남은 일수가 이 값 이하이면 WARNING입니다. */
  static final int WARNING_DAYS = 7;

  /** 하루의 초입니다. */
  static final long DAY_SECONDS = SalesWindow.DAY_SECONDS;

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
   * @param clock 지금 시각을 정하는 시계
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
    LocalDateTime now = clock.now();
    Snapshot s =
        tx.read(c ->
            new Snapshot(
                products.search(c, ProductQuery.all()),
                analytics.avgDailySales(c, now, WINDOW_DAYS),
                analytics.plannedIncoming(c)));
    long windowSeconds = SalesWindow.seconds(now, WINDOW_DAYS);
    List<StockForecast> out = new ArrayList<>(s.products().size());
    for (Product p : s.products()) {
      // DAO는 일평균(double)을 주므로 창 길이를 곱해 정수 판매 수량으로 되돌립니다. 수량이 정수라 반올림하면 정확합니다.
      double avg = s.avgDaily().getOrDefault(p.id(), 0.0);
      long sold = Math.round(avg * windowSeconds / DAY_SECONDS);
      int incoming = s.incoming().getOrDefault(p.id(), 0);
      out.add(of(p, sold, windowSeconds, incoming));
    }
    out.sort(ORDER);
    return out;
  }

  /**
   * 상품 하나의 예측을 계산합니다. 판매가 없으면 남은 일수는 null이고 위험도는 NO_SALES입니다.
   *
   * <p>일평균은 {@code sold ÷ (windowSeconds ÷ 86400)}입니다. 부동소수 오차로 경계가 어긋나지 않도록(재고 17, 14일 판매 34가
   * 7.000000000000001일이 되어 OK로 바뀌는 문제) 위험도와 추천 수량은 정수로만 계산하고, 화면에 보일 일평균과 남은 일수만 double로 둡니다.
   *
   * @param p 상품
   * @param sold 기간 안 판매 수량(취소 제외)
   * @param windowSeconds 기간 길이(초)
   * @param incoming 입고 예정 수량
   */
  static StockForecast of(Product p, long sold, long windowSeconds, int incoming) {
    double avgDaily = sold * (double) DAY_SECONDS / windowSeconds;
    Double daysLeft = sold > 0 ? p.stock() * (double) windowSeconds / (sold * DAY_SECONDS) : null;
    // 추천 = ceil(일평균 × (리드타임 + 14)) + 안전재고 − 재고 − 입고 예정, 0 미만이면 0.
    // ceil(sold × 86400 × (리드타임 + 14) ÷ windowSeconds)를 정수 나눗셈으로 계산합니다(큰 값도 넘치지 않게 BigInteger).
    BigInteger num =
        BigInteger.valueOf(sold)
            .multiply(BigInteger.valueOf(DAY_SECONDS))
            .multiply(BigInteger.valueOf((long) p.leadTimeDays() + COVER_DAYS));
    BigInteger[] qr = num.divideAndRemainder(BigInteger.valueOf(windowSeconds));
    BigInteger demand = qr[1].signum() > 0 ? qr[0].add(BigInteger.ONE) : qr[0];
    BigInteger recommended =
        demand
            .add(BigInteger.valueOf(p.safetyStock()))
            .subtract(BigInteger.valueOf(p.stock()))
            .subtract(BigInteger.valueOf(incoming))
            .max(BigInteger.ZERO)
            .min(BigInteger.valueOf(Integer.MAX_VALUE));
    return new StockForecast(
        p.id(),
        p.name(),
        p.stock(),
        avgDaily,
        daysLeft,
        incoming,
        recommended.intValue(),
        risk(p.stock(), sold, windowSeconds));
  }

  /**
   * 남은 일수 = stock ÷ (sold × 86400 ÷ windowSeconds) ≤ N 을 양변에 곱해 정수로 비교합니다: stock × windowSeconds ≤
   * N × sold × 86400. stock은 INT, windowSeconds는 수백만 초, sold × 86400 × 7도 long 범위 안입니다.
   */
  static Risk risk(long stock, long sold, long windowSeconds) {
    if (sold <= 0) {
      return Risk.NO_SALES;
    }
    long lhs = stock * windowSeconds;
    long perDay = sold * DAY_SECONDS;
    if (lhs <= CRITICAL_DAYS * perDay) {
      return Risk.CRITICAL;
    }
    return lhs <= WARNING_DAYS * perDay ? Risk.WARNING : Risk.OK;
  }

  /** 한 번의 읽기에서 가져온 원자료입니다. */
  private record Snapshot(
      List<Product> products, Map<Integer, Double> avgDaily, Map<Integer, Integer> incoming) {}
}
