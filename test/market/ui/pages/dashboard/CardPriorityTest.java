package market.ui.pages.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import market.domain.DashboardKpi;
import market.domain.Risk;
import market.domain.StockForecast;
import org.junit.jupiter.api.Test;

class CardPriorityTest {
  private static final DashboardKpi KPI =
      new DashboardKpi(BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, 0);

  private static StockForecast forecast(Risk risk) {
    return new StockForecast(1, "펜", 1, 1.0, 1.0, 0, 10, risk);
  }

  // ---- 계획 입력 사례 ----

  @Test
  void criticalForecastFirst() {
    List<String> order = CardPriority.order(KPI, List.of(forecast(Risk.CRITICAL)), false);
    assertEquals("forecast", order.get(0));
  }

  @Test
  void simulatorRaisesLive() {
    List<String> order = CardPriority.order(KPI, List.of(forecast(Risk.WARNING)), true);
    assertEquals("live", order.get(0));
  }

  // ---- 표 밖 경계 사례 ----

  @Test
  void defaultOrderWhenNothingSpecial() {
    assertEquals(
        List.of("sales", "orders", "forecast", "live"), CardPriority.order(KPI, List.of(), false));
  }

  @Test
  void criticalBeatsSimulator() {
    assertEquals(
        List.of("forecast", "live", "sales", "orders"),
        CardPriority.order(KPI, List.of(forecast(Risk.OK), forecast(Risk.CRITICAL)), true));
  }

  @Test
  void scoresAreExposed() {
    List<CardPriority> scored = CardPriority.scores(KPI, List.of(forecast(Risk.CRITICAL)), true);
    assertEquals(new CardPriority("forecast", 100), scored.get(0));
    assertEquals(new CardPriority("live", 90), scored.get(1));
  }
}
