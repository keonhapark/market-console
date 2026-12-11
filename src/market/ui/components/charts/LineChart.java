package market.ui.components.charts;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import javax.swing.JComponent;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/** 날짜별 금액 추이를 보여 주는 선·영역 차트입니다. 직전 기간 비교선을 점선으로 겹쳐 그릴 수 있고, 마우스를 올리면 세로 안내선, 점, 툴팁을 보여 줍니다. */
public final class LineChart extends JComponent {

  private static final long serialVersionUID = 1L;

  private static final DateTimeFormatter AXIS_DATE = DateTimeFormatter.ofPattern("M/d");
  private static final DateTimeFormatter TIP_DATE =
      DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN);

  private LocalDate[] dates = new LocalDate[0];
  private double[] values = new double[0];
  private double[] compare;
  private int hover = -1;
  private double progress = 1;
  private transient Animation animation;

  /** 빈 차트를 만듭니다. */
  public LineChart() {
    setOpaque(false);
    setToolTipText("");
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            setHover(indexAt(e.getX()));
          }

          @Override
          public void mouseExited(MouseEvent e) {
            setHover(-1);
          }
        };
    addMouseListener(mouse);
    addMouseMotionListener(mouse);
  }

  /**
   * 시리즈를 바꿉니다. 세 목록의 길이는 같아야 합니다. null이나 유한하지 않은 값은 0으로 그립니다.
   *
   * @param x 날짜(왼쪽부터 오래된 순)
   * @param y 금액(원)
   * @param compareOrNull 직전 기간 금액. 없으면 null
   * @throws IllegalArgumentException 목록이 null이거나 길이가 다를 때
   */
  public void setSeries(List<LocalDate> x, List<Double> y, List<Double> compareOrNull) {
    ChartSupport.requireSameSize(x, y, "날짜와 값");
    if (compareOrNull != null) {
      ChartSupport.requireSameSize(x, compareOrNull, "날짜와 비교 값");
    }
    dates = x.toArray(new LocalDate[0]);
    values = ChartSupport.toArray(y);
    compare = compareOrNull == null ? null : ChartSupport.toArray(compareOrNull);
    hover = -1;
    if (animation != null) {
      animation.cancel();
    }
    animation =
        Animator.animate(
            0,
            1,
            SpringSpec.GENTLE,
            t -> {
              progress = t;
              repaint();
            },
            null);
    repaint();
  }

  @Override
  public Dimension getPreferredSize() {
    return isPreferredSizeSet() ? super.getPreferredSize() : new Dimension(480, 220);
  }

  @Override
  public String getToolTipText(MouseEvent e) {
    int i = indexAt(e.getX());
    if (i < 0) {
      return null;
    }
    StringBuilder sb = new StringBuilder("<html><b>");
    sb.append(ChartSupport.html(dates[i] == null ? "" : TIP_DATE.format(dates[i])))
        .append("</b><br>")
        .append(ChartSupport.money(values[i]));
    if (compare != null) {
      sb.append("<br>직전 기간 ").append(ChartSupport.money(compare[i]));
    }
    return sb.append("</html>").toString();
  }

  @Override
  protected void paintComponent(Graphics g) {
    Graphics2D g2 = ChartSupport.prepare(g);
    try {
      paintChart(g2, Theme.tokens());
    } finally {
      g2.dispose();
    }
  }

  private void paintChart(Graphics2D g, Tokens t) {
    if (values.length == 0) {
      ChartSupport.drawEmptyBaseline(g, t, this);
      return;
    }
    FontMetrics fm = getFontMetrics(Fonts.regular(ChartSupport.AXIS_FONT_SIZE));
    double step = ChartSupport.niceStep(maxValue());
    Rectangle plot = ChartSupport.plotArea(this, fm, step);
    if (plot.width <= 0 || plot.height <= 0) {
      return;
    }
    ChartSupport.drawGrid(g, t, fm, plot, step);
    paintXLabels(g, t, fm, plot);
    double top = step * ChartSupport.GRID_STEPS;
    if (compare != null) {
      g.setColor(ChartSupport.alpha(t.textMuted(), 0.75));
      g.setStroke(
          new BasicStroke(
              1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {4f, 4f}, 0f));
      g.draw(linePath(compare, plot, top));
    }
    Path2D line = linePath(values, plot, top);
    Path2D area = new Path2D.Double(line);
    area.lineTo(xAt(values.length - 1, plot), plot.getMaxY());
    area.lineTo(xAt(0, plot), plot.getMaxY());
    area.closePath();
    g.setPaint(
        new GradientPaint(
            0,
            plot.y,
            ChartSupport.alpha(t.accent(), 0.18),
            0,
            (float) plot.getMaxY(),
            ChartSupport.alpha(t.accent(), 0)));
    g.fill(area);
    g.setColor(t.accent());
    g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(line);
    if (hover >= 0 && hover < values.length) {
      paintHover(g, t, plot, top);
    }
  }

  private void paintHover(Graphics2D g, Tokens t, Rectangle plot, double top) {
    double x = xAt(hover, plot);
    g.setStroke(new BasicStroke(1f));
    g.setColor(ChartSupport.alpha(t.textMuted(), 0.45));
    g.draw(new Line2D.Double(x, plot.y, x, plot.getMaxY()));
    if (compare != null) {
      double cy = yAt(compare[hover], plot, top);
      g.setColor(t.textMuted());
      g.fill(new Ellipse2D.Double(x - 3, cy - 3, 6, 6));
    }
    double y = yAt(values[hover], plot, top);
    g.setColor(t.surface());
    g.fill(new Ellipse2D.Double(x - 5, y - 5, 10, 10));
    g.setColor(t.accent());
    g.setStroke(new BasicStroke(2.5f));
    g.draw(new Ellipse2D.Double(x - 4.5, y - 4.5, 9, 9));
  }

  /** 최근 날짜를 기준으로 겹치지 않을 만큼만 날짜 글자를 그립니다. */
  private void paintXLabels(Graphics2D g, Tokens t, FontMetrics fm, Rectangle plot) {
    g.setFont(fm.getFont());
    g.setColor(t.textMuted());
    int n = dates.length;
    int labelW = fm.stringWidth("12/31");
    int maxLabels = Math.max(1, plot.width / (labelW + 28));
    int step = Math.max(1, (n + maxLabels - 1) / maxLabels);
    float baseline = (float) (plot.getMaxY() + 8 + fm.getAscent());
    int minX = getInsets().left;
    int maxX = getWidth() - getInsets().right;
    for (int i = n - 1; i >= 0; i -= step) {
      if (dates[i] != null) {
        String s = AXIS_DATE.format(dates[i]);
        ChartSupport.drawClamped(g, fm, s, xAt(i, plot), baseline, minX, maxX);
      }
    }
  }

  private Path2D linePath(double[] ys, Rectangle plot, double top) {
    Path2D p = new Path2D.Double();
    for (int i = 0; i < ys.length; i++) {
      double x = xAt(i, plot);
      double y = yAt(ys[i], plot, top);
      if (i == 0) {
        p.moveTo(x, y);
      } else {
        p.lineTo(x, y);
      }
    }
    if (ys.length == 1) {
      // 점이 하나뿐이면 짧은 수평선으로 보여 줍니다.
      p.lineTo(xAt(0, plot) + 0.01, yAt(ys[0], plot, top));
    }
    return p;
  }

  private double xAt(int i, Rectangle plot) {
    int n = values.length;
    return n <= 1 ? plot.getCenterX() : plot.x + (double) plot.width * i / (n - 1);
  }

  private double yAt(double v, Rectangle plot, double top) {
    double ratio = Math.max(0, v) / top * progress;
    return plot.getMaxY() - plot.height * Math.min(1, ratio);
  }

  private double maxValue() {
    double m = ChartSupport.max(values);
    return compare == null ? m : Math.max(m, ChartSupport.max(compare));
  }

  /** 마우스 x 위치에서 가장 가까운 점의 번호입니다. 데이터가 없으면 -1입니다. */
  private int indexAt(int mouseX) {
    int n = values.length;
    if (n == 0) {
      return -1;
    }
    FontMetrics fm = getFontMetrics(Fonts.regular(ChartSupport.AXIS_FONT_SIZE));
    Rectangle plot = ChartSupport.plotArea(this, fm, ChartSupport.niceStep(maxValue()));
    if (n == 1 || plot.width <= 0) {
      return 0;
    }
    long i = Math.round((mouseX - plot.x) * (n - 1) / (double) plot.width);
    return (int) Math.max(0, Math.min(n - 1, i));
  }

  private void setHover(int i) {
    if (i != hover) {
      hover = i;
      repaint();
    }
  }
}
