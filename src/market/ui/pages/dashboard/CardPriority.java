package market.ui.pages.dashboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import market.domain.DashboardKpi;
import market.domain.Risk;
import market.domain.StockForecast;

/**
 * 대시보드 카드의 상황 점수입니다. 점수가 높은 카드가 위로 올라옵니다(데이터에 반응하는 배치).
 *
 * @param cardId 카드 id(sales, orders, forecast, live)
 * @param score 상황 점수
 */
public record CardPriority(String cardId, int score) {
  /** 매출 카드 id입니다. */
  public static final String SALES = "sales";

  /** 주문 수 카드 id입니다. */
  public static final String ORDERS = "orders";

  /** 재고 예측 카드 id입니다. */
  public static final String FORECAST = "forecast";

  /** 실시간 주문 카드 id입니다. */
  public static final String LIVE = "live";

  /** 동률일 때 쓰는 기본 순서입니다. */
  private static final List<String> DEFAULT_ORDER = List.of(SALES, ORDERS, FORECAST, LIVE);

  /** CRITICAL 예측이 있을 때 재고 예측 카드 점수입니다. 이때 화면은 이 카드를 크게 보여 줍니다. */
  public static final int CRITICAL_FORECAST_SCORE = 100;

  /** 시뮬레이터가 돌 때 실시간 주문 카드 점수입니다. */
  public static final int LIVE_RUNNING_SCORE = 90;

  private static final int SALES_SCORE = 50;
  private static final int ORDERS_SCORE = 40;
  private static final int FORECAST_IDLE_SCORE = 30;
  private static final int LIVE_IDLE_SCORE = 20;

  /**
   * 카드마다 점수를 매기고 점수 내림차순으로 돌려줍니다. 동률이면 기본 순서(sales, orders, forecast, live)를 따릅니다.
   *
   * @param k 대시보드 지표(지금 규칙에서는 점수에 쓰지 않음)
   * @param f 재고 예측 목록
   * @param simulatorRunning 시뮬레이터가 도는지
   * @return 점수순 카드 목록
   */
  public static List<CardPriority> scores(
      DashboardKpi k, List<StockForecast> f, boolean simulatorRunning) {
    boolean critical = f.stream().anyMatch(x -> x.risk() == Risk.CRITICAL);
    List<CardPriority> out = new ArrayList<>(DEFAULT_ORDER.size());
    out.add(new CardPriority(SALES, SALES_SCORE));
    out.add(new CardPriority(ORDERS, ORDERS_SCORE));
    out.add(new CardPriority(FORECAST, critical ? CRITICAL_FORECAST_SCORE : FORECAST_IDLE_SCORE));
    out.add(new CardPriority(LIVE, simulatorRunning ? LIVE_RUNNING_SCORE : LIVE_IDLE_SCORE));
    out.sort(
        Comparator.comparingInt(CardPriority::score)
            .reversed()
            .thenComparingInt(p -> DEFAULT_ORDER.indexOf(p.cardId())));
    return out;
  }

  /**
   * 카드 id를 표시 순서대로 돌려줍니다.
   *
   * @param k 대시보드 지표
   * @param f 재고 예측 목록
   * @param simulatorRunning 시뮬레이터가 도는지
   * @return 위에서부터 보여 줄 카드 id
   */
  public static List<String> order(
      DashboardKpi k, List<StockForecast> f, boolean simulatorRunning) {
    return scores(k, f, simulatorRunning).stream().map(CardPriority::cardId).toList();
  }
}
