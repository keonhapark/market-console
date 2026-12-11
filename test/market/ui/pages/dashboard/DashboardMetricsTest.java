package market.ui.pages.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import market.domain.DailySales;
import market.ui.components.Tone;
import org.junit.jupiter.api.Test;

class DashboardMetricsTest {
  private static BigDecimal b(String v) {
    return new BigDecimal(v);
  }

  private static List<DailySales> days(int n, int salesFromIndex) {
    List<DailySales> out = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      boolean sold = i >= salesFromIndex;
      out.add(
          new DailySales(
              LocalDate.of(2026, 11, 1).plusDays(i),
              sold ? b("1000.00") : b("0.00"),
              sold ? 1 : 0));
    }
    return out;
  }

  @Test
  void deltaUpDownFlatAndNoYesterday() {
    assertEquals("▲ 100.0% 어제 대비", DashboardMetrics.delta(b("40000"), b("20000")).text());
    assertEquals(Tone.SUCCESS, DashboardMetrics.delta(b("40000"), b("20000")).tone());
    assertEquals("▼ 50.0% 어제 대비", DashboardMetrics.delta(b("10000"), b("20000")).text());
    assertEquals(Tone.DANGER, DashboardMetrics.delta(b("10000"), b("20000")).tone());
    assertEquals("변동 없음 어제 대비", DashboardMetrics.delta(b("5"), b("5")).text());
    assertEquals("어제 기록 없음", DashboardMetrics.delta(b("5"), b("0")).text());
    assertEquals(Tone.NEUTRAL, DashboardMetrics.delta(b("0"), b("0.00")).tone());
  }

  @Test
  void averageDoesNotDivideByZero() {
    assertEquals(BigDecimal.ZERO, DashboardMetrics.average(b("100"), 0));
    assertEquals(b("33.33"), DashboardMetrics.average(b("100"), 3));
  }

  @Test
  void trendSplitsCurrentAndPreviousPeriod() {
    DashboardMetrics.Trend t = DashboardMetrics.trend(days(28, 14), 14);
    assertEquals(14, t.current().size());
    assertEquals(14, t.previous().size());
    assertEquals(0.0, t.previous().get(13));
    assertEquals(1000.0, t.current().get(0));
    assertEquals(LocalDate.of(2026, 11, 15), t.dates().get(0));
  }

  @Test
  void trendOmitsCompareWhenShort() {
    assertNull(DashboardMetrics.trend(days(20, 0), 14).previous());
  }

  @Test
  void trendEmptyWhenNoOrders() {
    assertTrue(DashboardMetrics.trend(days(28, 28), 14).empty());
    assertTrue(DashboardMetrics.trend(List.of(), 14).empty());
  }

  @Test
  void wideBoardGivesFirstCardTwoThirds() {
    List<Rectangle> s = BoardLayout.slots(1000, List.of(300, 200, 250, 100));
    assertEquals(new Rectangle(0, 0, 653, 300), s.get(0));
    assertEquals(new Rectangle(673, 0, 327, 300), s.get(1));
    assertEquals(320, s.get(2).y);
    assertEquals(250, s.get(3).height);
    assertEquals(570, BoardLayout.height(s));
  }

  @Test
  void narrowBoardStacks() {
    List<Rectangle> s = BoardLayout.slots(700, List.of(300, 200));
    assertEquals(new Rectangle(0, 0, 700, 300), s.get(0));
    assertEquals(new Rectangle(0, 320, 700, 200), s.get(1));
    assertEquals(0, BoardLayout.height(BoardLayout.slots(700, List.of())));
  }
}
