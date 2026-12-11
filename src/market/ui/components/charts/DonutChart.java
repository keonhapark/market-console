package market.ui.components.charts;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.util.List;
import java.util.Locale;
import javax.swing.JComponent;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/**
 * 항목별 비중을 고리 모양으로 보여 주는 도넛 차트입니다. 가운데에 합계를 쓰고, 마우스를 올린 조각을 두껍게 그리며 툴팁(이름, 금액, 비율)을 보여 줍니다. 범례는 화면에서
 * {@link #colorAt(int)}로 같은 색을 받아 따로 만듭니다.
 */
public final class DonutChart extends JComponent {

  private static final long serialVersionUID = 1L;

  /** 고리 두께(지름 대비)입니다. */
  private static final double THICKNESS = 0.22;

  /** 조각 사이 틈(px)입니다. */
  private static final double GAP_PX = 2.5;

  /** 마우스를 올린 조각이 바깥으로 커지는 정도(px)입니다. */
  private static final double HOVER_GROW = 5;

  private static final int PALETTE_SIZE = 8;

  private String[] labels = new String[0];
  private double[] values = new double[0];
  private int hover = -1;
  private double progress = 1;
  private transient Animation animation;

  /** 빈 차트를 만듭니다. */
  public DonutChart() {
    setOpaque(false);
    setToolTipText("");
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            setHover(indexAt(e.getX(), e.getY()));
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
   * 조각을 바꿉니다. 두 목록의 길이는 같아야 합니다. 음수, null, 유한하지 않은 값은 0으로 봅니다.
   *
   * @param labels 조각 이름
   * @param values 금액(원)
   * @throws IllegalArgumentException 목록이 null이거나 길이가 다를 때
   */
  public void setSlices(List<String> labels, List<Double> values) {
    ChartSupport.requireSameSize(labels, values, "이름과 값");
    this.labels = labels.toArray(new String[0]);
    double[] v = ChartSupport.toArray(values);
    for (int i = 0; i < v.length; i++) {
      v[i] = Math.max(0, v[i]);
    }
    this.values = v;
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

  /**
   * index번째 조각의 색입니다. 현재 테마 토큰에서 만들며, 색이 모자라면 처음부터 다시 씁니다. 화면에서 범례를 그릴 때 씁니다.
   *
   * @param index 조각 번호(0부터)
   * @return 조각 색
   */
  public static Color colorAt(int index) {
    Tokens t = Theme.tokens();
    int i = Math.floorMod(index, PALETTE_SIZE);
    return switch (i) {
      case 0 -> t.accent();
      case 1 -> t.success();
      case 2 -> t.warning();
      case 3 -> t.danger();
      case 4 -> ChartSupport.mix(t.accent(), t.surface(), 0.5);
      case 5 -> t.textMuted();
      case 6 -> ChartSupport.mix(t.success(), t.surface(), 0.5);
      default -> ChartSupport.mix(t.warning(), t.surface(), 0.5);
    };
  }

  @Override
  public Dimension getPreferredSize() {
    return isPreferredSizeSet() ? super.getPreferredSize() : new Dimension(200, 200);
  }

  @Override
  public String getToolTipText(MouseEvent e) {
    int i = indexAt(e.getX(), e.getY());
    if (i < 0) {
      return null;
    }
    double pct = values[i] / total() * 100;
    return "<html><b>"
        + ChartSupport.html(labels[i])
        + "</b><br>"
        + ChartSupport.money(values[i])
        + " · "
        + String.format(Locale.ROOT, "%.1f%%", pct)
        + "</html>";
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
    double d = diameter();
    if (d <= 4) {
      return;
    }
    double cx = centerX();
    double cy = centerY();
    double thick = d * THICKNESS;
    double mid = (d - thick) / 2;
    double sum = total();
    if (sum <= 0) {
      g.setColor(t.surfaceAlt());
      g.setStroke(new BasicStroke((float) thick));
      g.draw(new Ellipse2D.Double(cx - mid, cy - mid, mid * 2, mid * 2));
      paintCenter(g, t, cx, cy, d - thick * 2, 0);
      return;
    }
    double gapDeg = Math.toDegrees(GAP_PX / mid);
    boolean single = countPositive() == 1;
    double start = 90;
    for (int i = 0; i < values.length; i++) {
      double extent = values[i] / sum * 360 * progress;
      if (extent <= 0) {
        continue;
      }
      double visible = single ? extent : Math.max(0.0, extent - gapDeg);
      if (visible > 0) {
        double w = i == hover ? thick + HOVER_GROW : thick;
        double r = i == hover ? mid + HOVER_GROW / 2 : mid;
        g.setColor(colorAt(i));
        g.setStroke(new BasicStroke((float) w, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        double off = single ? 0 : gapDeg / 2;
        g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, start - off, -visible, Arc2D.OPEN));
      }
      start -= extent;
    }
    paintCenter(g, t, cx, cy, d - thick * 2, sum);
  }

  /** 가운데에 "합계"와 금액을 씁니다. 안쪽 원이 너무 작으면 생략합니다. */
  private void paintCenter(Graphics2D g, Tokens t, double cx, double cy, double inner, double sum) {
    if (inner < 56) {
      return;
    }
    float size = (float) Math.max(13, Math.min(22, inner * 0.16));
    FontMetrics big = getFontMetrics(Fonts.semibold(size));
    FontMetrics small = getFontMetrics(Fonts.regular(ChartSupport.AXIS_FONT_SIZE));
    String value = "₩" + ChartSupport.compact(sum);
    String caption = "합계";
    int gap = 2;
    int block = small.getAscent() + gap + big.getAscent();
    double top = cy - block / 2.0;
    g.setFont(small.getFont());
    g.setColor(t.textMuted());
    g.drawString(
        caption, (float) (cx - small.stringWidth(caption) / 2.0), (float) top + small.getAscent());
    g.setFont(big.getFont());
    g.setColor(t.text());
    float baseline = (float) (top + small.getAscent() + gap + big.getAscent());
    g.drawString(value, (float) (cx - big.stringWidth(value) / 2.0), baseline);
  }

  /** 마우스 위치에 있는 조각 번호입니다. 고리 밖이거나 데이터가 없으면 -1입니다. */
  private int indexAt(int mx, int my) {
    double sum = total();
    double d = diameter();
    if (sum <= 0 || d <= 4) {
      return -1;
    }
    double dx = mx - centerX();
    double dy = my - centerY();
    double dist = Math.hypot(dx, dy);
    double outer = d / 2 + HOVER_GROW;
    double inner = d / 2 - d * THICKNESS - 2;
    if (dist < inner || dist > outer) {
      return -1;
    }
    // 위쪽(12시)에서 시계 방향으로 잰 각도(0~360)입니다.
    double angle = Math.toDegrees(Math.atan2(dx, -dy));
    double target = angle < 0 ? angle + 360 : angle;
    double acc = 0;
    for (int i = 0; i < values.length; i++) {
      acc += values[i] / sum * 360;
      if (values[i] > 0 && target < acc) {
        return i;
      }
    }
    return -1;
  }

  private double diameter() {
    Insets in = getInsets();
    double w = getWidth() - in.left - in.right;
    double h = getHeight() - in.top - in.bottom;
    return Math.min(w, h) - HOVER_GROW * 2;
  }

  private double centerX() {
    Insets in = getInsets();
    return in.left + (getWidth() - in.left - in.right) / 2.0;
  }

  private double centerY() {
    Insets in = getInsets();
    return in.top + (getHeight() - in.top - in.bottom) / 2.0;
  }

  private double total() {
    double s = 0;
    for (double v : values) {
      s += v;
    }
    return s;
  }

  private int countPositive() {
    int c = 0;
    for (double v : values) {
      if (v > 0) {
        c++;
      }
    }
    return c;
  }

  private void setHover(int i) {
    if (i != hover) {
      hover = i;
      repaint();
    }
  }
}
