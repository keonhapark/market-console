package market.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import market.domain.Risk;
import market.ui.components.charts.BarChart;
import market.ui.components.charts.DonutChart;
import market.ui.components.charts.LineChart;
import market.ui.components.charts.RunwayBar;
import market.ui.theme.Theme;
import market.ui.theme.ThemeMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 차트가 빈 데이터·일반 데이터·라이트/다크에서 예외 없이 그려지고, 툴팁과 입력 검증이 맞는지 확인합니다. */
class ChartsTest {

  @AfterEach
  void restoreTheme() throws Exception {
    SwingUtilities.invokeAndWait(() -> Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED));
  }

  @Test
  void renderWithoutData() throws Exception {
    for (ThemeMode mode : List.of(ThemeMode.LIGHT, ThemeMode.DARK)) {
      SwingUtilities.invokeAndWait(() -> {
        Theme.install(mode, Theme.DEFAULT_SEED);
        for (JComponent c : emptyCharts()) {
          paint(c, 400, 200);
          paint(c, 3, 3);
        }
        for (JComponent c : filledCharts()) {
          paint(c, 400, 200);
          paint(c, 0, 0);
        }
      });
    }
  }

  @Test
  void lineTooltipShowsValueAndCompare() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      LineChart chart = new LineChart();
      chart.setSeries(
          List.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2)),
          List.of(12_840_000.0, 3_000.0),
          List.of(10_000_000.0, 2_000.0));
      chart.setSize(400, 200);
      String tip = chart.getToolTipText(move(chart, 0));
      assertTrue(tip.contains("₩12,840,000"), tip);
      assertTrue(tip.contains("직전 기간 ₩10,000,000"), tip);
      assertTrue(tip.contains("12월 1일"), tip);
      assertTrue(chart.getToolTipText(move(chart, 399)).contains("₩3,000"));
    });
  }

  @Test
  void emptyChartsHaveNoTooltip() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      LineChart line = new LineChart();
      line.setSeries(List.of(), List.of(), null);
      BarChart bar = new BarChart();
      bar.setBars(List.of(), List.of(), -1);
      DonutChart donut = new DonutChart();
      donut.setSlices(List.of("a"), List.of(0.0));
      for (JComponent c : List.of(line, bar, donut)) {
        c.setSize(400, 200);
        assertNull(c.getToolTipText(move(c, 200)), c.getClass().getSimpleName());
      }
    });
  }

  @Test
  void runwayTooltip() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      RunwayBar bar = new RunwayBar();
      bar.setSize(120, 8);
      bar.set(12, 30, Risk.WARNING);
      assertEquals("남은 일수 12일", bar.getToolTipText(move(bar, 10)));
      bar.set(Double.NaN, 30, Risk.NO_SALES);
      assertEquals("판매 없음", bar.getToolTipText(move(bar, 10)));
    });
  }

  @Test
  void donutTooltipShowsPercent() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      DonutChart donut = new DonutChart();
      donut.setSlices(List.of("식품", "생활"), List.of(300.0, 100.0));
      donut.setSize(200, 200);
      // 12시 방향 고리 위는 첫 조각(75%)입니다.
      MouseEvent e = new MouseEvent(donut, MouseEvent.MOUSE_MOVED, 0, 0, 100, 20, 0, false);
      String tip = donut.getToolTipText(e);
      assertTrue(tip.contains("식품") && tip.contains("75.0%"), tip);
    });
  }

  @Test
  void sizeMismatchThrows() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new LineChart().setSeries(List.of(LocalDate.now()), List.of(), null));
    assertThrows(
        IllegalArgumentException.class,
        () -> new LineChart().setSeries(List.of(), List.of(), List.of(1.0)));
    assertThrows(
        IllegalArgumentException.class, () -> new BarChart().setBars(List.of("a"), List.of(), 0));
    assertThrows(
        IllegalArgumentException.class, () -> new DonutChart().setSlices(List.of(), List.of(1.0)));
  }

  private static List<JComponent> emptyCharts() {
    LineChart line = new LineChart();
    line.setSeries(List.of(), List.of(), null);
    LineChart zeros = new LineChart();
    zeros.setSeries(
        List.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2)),
        List.of(0.0, 0.0),
        Arrays.asList(null, Double.NaN));
    BarChart bar = new BarChart();
    bar.setBars(List.of(), List.of(), 0);
    DonutChart donut = new DonutChart();
    donut.setSlices(List.of(), List.of());
    DonutChart zeroDonut = new DonutChart();
    zeroDonut.setSlices(List.of("a", "b"), List.of(0.0, 0.0));
    RunwayBar runway = new RunwayBar();
    runway.set(Double.NaN, 0, Risk.NO_SALES);
    RunwayBar noMax = new RunwayBar();
    noMax.set(5, 0, Risk.CRITICAL);
    return List.of(line, zeros, bar, donut, zeroDonut, runway, noMax);
  }

  private static List<JComponent> filledCharts() {
    List<LocalDate> days = new ArrayList<>();
    List<Double> sales = new ArrayList<>();
    List<Double> prev = new ArrayList<>();
    for (int i = 0; i < 30; i++) {
      days.add(LocalDate.of(2026, 11, 12).plusDays(i));
      sales.add(1_000_000.0 + i * 50_000);
      prev.add(900_000.0 + i * 30_000);
    }
    LineChart line = new LineChart();
    line.setSeries(days, sales, prev);
    LineChart single = new LineChart();
    single.setSeries(List.of(LocalDate.of(2026, 12, 1)), List.of(5_000.0), null);
    BarChart bar = new BarChart();
    bar.setBars(List.of("월", "화", "수"), List.of(120_000.0, 0.0, 80_000.0), 0);
    DonutChart donut = new DonutChart();
    donut.setSlices(List.of("식품", "생활", "의류"), List.of(5e7, 3e7, 1e7));
    RunwayBar runway = new RunwayBar();
    runway.set(45, 30, Risk.OK);
    return List.of(line, single, bar, donut, runway);
  }

  private static void paint(JComponent c, int w, int h) {
    c.setSize(w, h);
    BufferedImage img = new BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = img.createGraphics();
    try {
      c.paint(g);
    } finally {
      g.dispose();
    }
  }

  private static MouseEvent move(JComponent c, int x) {
    return new MouseEvent(c, MouseEvent.MOUSE_MOVED, 0, 0, x, c.getHeight() / 2, 0, false);
  }
}
