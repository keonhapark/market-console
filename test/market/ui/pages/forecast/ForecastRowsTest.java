package market.ui.pages.forecast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import market.domain.Risk;
import market.domain.StockForecast;
import org.junit.jupiter.api.Test;

class ForecastRowsTest {
  private static StockForecast row(int id, Risk risk, int qty) {
    Double days = risk == Risk.NO_SALES ? null : 2.0;
    return new StockForecast(id, "상품" + id, 4, 2.0, days, 0, qty, risk);
  }

  private static final List<StockForecast> ALL =
      List.of(
          row(1, Risk.CRITICAL, 40),
          row(2, Risk.WARNING, 0),
          row(3, Risk.OK, 5),
          row(4, Risk.NO_SALES, 6));

  @Test
  void filterByRisk() {
    assertEquals(ALL, ForecastRows.filter(ALL, 0));
    assertEquals(List.of(ALL.get(0)), ForecastRows.filter(ALL, 1));
    assertEquals(List.of(ALL.get(3)), ForecastRows.filter(ALL, 4));
    assertEquals(ALL, ForecastRows.filter(ALL, 9));
    assertTrue(ForecastRows.filter(List.of(), 2).isEmpty());
  }

  @Test
  void labelsFollowRiskOrder() {
    assertEquals("긴급", ForecastRows.label(Risk.CRITICAL));
    assertEquals("주의", ForecastRows.label(Risk.WARNING));
    assertEquals("여유", ForecastRows.label(Risk.OK));
    assertEquals("판매 없음", ForecastRows.label(Risk.NO_SALES));
  }

  @Test
  void orderableSkipsZeroQty() {
    assertEquals(
        List.of(1, 3, 4),
        ForecastRows.orderable(ALL).stream().map(StockForecast::productId).toList());
  }

  @Test
  void previewSkipsNoSales() {
    assertEquals(
        List.of(1, 2, 3),
        ForecastRows.preview(ALL, 3).stream().map(StockForecast::productId).toList());
    assertTrue(ForecastRows.preview(List.of(ALL.get(3)), 3).isEmpty());
  }

  @Test
  void daysTextRoundsDownSoBoundariesDoNotLookExceeded() {
    assertEquals("—", ForecastRows.daysText(null));
    assertEquals("7.0일", ForecastRows.daysText(7.000000000000001));
    assertEquals("3.0일", ForecastRows.daysText(3.09999));
    assertEquals("0.0일", ForecastRows.daysText(0.0));
    assertEquals("2.3일", ForecastRows.daysText(2.3));
  }

  @Test
  void csvColumnsCoverEveryValue() {
    List<String> values =
        ForecastRows.csvColumns().stream().map(c -> c.value().apply(ALL.get(0))).toList();
    assertEquals(List.of("상품1", "4", "2.0", "2.0일", "긴급", "0", "40"), values);
    assertEquals("", ForecastRows.csvColumns().get(3).value().apply(ALL.get(3)));
  }
}
