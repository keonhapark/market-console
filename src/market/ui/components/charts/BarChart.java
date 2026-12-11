package market.ui.components.charts;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import javax.swing.JComponent;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/** 항목별 금액을 위쪽이 둥근 막대로 보여 주는 차트입니다. 강조할 막대 하나를 진하게 칠하고, 마우스를 올리면 툴팁을 보여 줍니다. */
public final class BarChart extends JComponent {

  private static final long serialVersionUID = 1L;

  /** 막대 폭의 최댓값(px)입니다. */
  private static final double MAX_BAR_WIDTH = 36;

  private String[] labels = new String[0];
  private double[] values = new double[0];
  private int highlight = -1;
  private int hover = -1;
  private double progress = 1;
  private transient Animation animation;

  /** 빈 차트를 만듭니다. */
  public BarChart() {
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
   * 막대를 바꿉니다. 두 목록의 길이는 같아야 합니다. null이나 유한하지 않은 값은 0으로 그립니다.
   *
   * @param labels 막대 아래 글자
   * @param values 금액(원)
   * @param highlightIndex 강조할 막대 번호. 범위를 벗어나면(예: -1) 강조하지 않습니다
   * @throws IllegalArgumentException 목록이 null이거나 길이가 다를 때
   */
  public void setBars(List<String> labels, List<Double> values, int highlightIndex) {
    ChartSupport.requireSameSize(labels, values, "이름과 값");
    this.labels = labels.toArray(new String[0]);
    this.values = ChartSupport.toArray(values);
    highlight = highlightIndex;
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
    return "<html><b>"
        + ChartSupport.html(labels[i])
        + "</b><br>"
        + ChartSupport.money(values[i])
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
    if (values.length == 0) {
      ChartSupport.drawEmptyBaseline(g, t, this);
      return;
    }
    FontMetrics fm = getFontMetrics(Fonts.regular(ChartSupport.AXIS_FONT_SIZE));
    double step = ChartSupport.niceStep(ChartSupport.max(values));
    Rectangle plot = ChartSupport.plotArea(this, fm, step);
    if (plot.width <= 0 || plot.height <= 0) {
      return;
    }
    double slot = (double) plot.width / values.length;
    if (hover >= 0 && hover < values.length) {
      g.setColor(ChartSupport.alpha(t.surfaceAlt(), 0.9));
      double inset = Math.min(4, slot * 0.08);
      g.fill(
          new RoundRectangle2D.Double(
              plot.x + slot * hover + inset,
              plot.y,
              slot - inset * 2,
              plot.height,
              t.radiusSm() * 2.0,
              t.radiusSm() * 2.0));
    }
    ChartSupport.drawGrid(g, t, fm, plot, step);
    double top = step * ChartSupport.GRID_STEPS;
    double barW = Math.max(1, Math.min(MAX_BAR_WIDTH, slot * 0.58));
    for (int i = 0; i < values.length; i++) {
      double h = plot.height * Math.min(1, Math.max(0, values[i]) / top) * progress;
      if (values[i] > 0 && h < 2) {
        h = 2;
      }
      if (h <= 0) {
        continue;
      }
      double x = plot.x + slot * i + (slot - barW) / 2;
      g.setColor(barColor(t, i));
      g.fill(roundTop(x, plot.getMaxY() - h, barW, h));
    }
    paintLabels(g, t, fm, plot, slot);
  }

  private Color barColor(Tokens t, int i) {
    if (i == highlight) {
      return t.accent();
    }
    return ChartSupport.alpha(t.accent(), i == hover ? 0.6 : 0.35);
  }

  /** 막대 아래 글자를 그립니다. 칸이 좁으면 마지막 막대부터 건너뛰며 그립니다. */
  private void paintLabels(Graphics2D g, Tokens t, FontMetrics fm, Rectangle plot, double slot) {
    g.setFont(fm.getFont());
    int widest = 0;
    for (String s : labels) {
      widest = Math.max(widest, s == null ? 0 : fm.stringWidth(s));
    }
    int need = Math.min(widest, fm.stringWidth("가나다라마바")) + 12;
    int every = Math.max(1, (int) Math.ceil(need / slot));
    int maxW = (int) Math.max(slot * every - 8, 0);
    float baseline = (float) (plot.getMaxY() + 8 + fm.getAscent());
    int minX = getInsets().left;
    int maxX = getWidth() - getInsets().right;
    for (int i = labels.length - 1; i >= 0; i -= every) {
      if (labels[i] == null) {
        continue;
      }
      g.setColor(i == highlight ? t.text() : t.textMuted());
      String s = ChartSupport.ellipsize(labels[i], fm, maxW);
      double cx = plot.x + slot * (i + 0.5);
      ChartSupport.drawClamped(g, fm, s, cx, baseline, minX, maxX);
    }
  }

  private static Path2D roundTop(double x, double y, double w, double h) {
    double r = Math.min(Math.min(6, w / 2), h);
    Path2D p = new Path2D.Double();
    p.moveTo(x, y + h);
    p.lineTo(x, y + r);
    p.quadTo(x, y, x + r, y);
    p.lineTo(x + w - r, y);
    p.quadTo(x + w, y, x + w, y + r);
    p.lineTo(x + w, y + h);
    p.closePath();
    return p;
  }

  /** 마우스 x 위치에 있는 막대 번호입니다. 없으면 -1입니다. */
  private int indexAt(int mouseX) {
    int n = values.length;
    if (n == 0) {
      return -1;
    }
    FontMetrics fm = getFontMetrics(Fonts.regular(ChartSupport.AXIS_FONT_SIZE));
    double step = ChartSupport.niceStep(ChartSupport.max(values));
    Rectangle plot = ChartSupport.plotArea(this, fm, step);
    if (plot.width <= 0 || mouseX < plot.x || mouseX >= plot.x + plot.width) {
      return -1;
    }
    int i = (int) ((mouseX - plot.x) * (long) n / plot.width);
    return Math.min(n - 1, i);
  }

  private void setHover(int i) {
    if (i != hover) {
      hover = i;
      repaint();
    }
  }
}
