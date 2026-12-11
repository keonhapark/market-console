package market.ui.components.charts;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Shape;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Locale;
import java.util.Objects;
import javax.swing.JComponent;
import market.domain.Risk;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/**
 * 재고가 바닥나기까지 남은 일수를 가는 막대로 보여 줍니다. 채운 길이는 남은 일수 / 최대 일수이고, 색은 위험도를 따릅니다. 판매가 없으면 빗금 친 빈 막대를 그립니다. 표
 * 셀 렌더러로도 쓰므로 애니메이션 없이 바로 그립니다.
 */
public final class RunwayBar extends JComponent {

  private static final long serialVersionUID = 1L;

  /** 막대 두께(px)입니다. */
  private static final int BAR_HEIGHT = 6;

  private double daysLeft = Double.NaN;
  private double maxDays;
  private Risk risk = Risk.NO_SALES;

  /** 빈 막대(판매 없음)를 만듭니다. */
  public RunwayBar() {
    setOpaque(false);
    setToolTipText("");
  }

  /**
   * 값을 바꿉니다.
   *
   * @param daysLeft 남은 일수. NaN이나 무한대면 판매 없음처럼 비워 둡니다
   * @param maxDays 막대 끝에 해당하는 일수. 0 이하이면 채우지 않습니다
   * @param risk 위험도(색을 정합니다)
   * @throws NullPointerException risk가 null일 때
   */
  public void set(double daysLeft, double maxDays, Risk risk) {
    this.daysLeft = daysLeft;
    this.maxDays = maxDays;
    this.risk = Objects.requireNonNull(risk, "위험도가 없습니다");
    repaint();
  }

  @Override
  public Dimension getPreferredSize() {
    if (isPreferredSizeSet()) {
      return super.getPreferredSize();
    }
    Insets in = getInsets();
    return new Dimension(120 + in.left + in.right, BAR_HEIGHT + 2 + in.top + in.bottom);
  }

  @Override
  public String getToolTipText(MouseEvent e) {
    if (risk == Risk.NO_SALES || !Double.isFinite(daysLeft)) {
      return "판매 없음";
    }
    double d = Math.max(0, daysLeft);
    String days;
    if (d < 10) {
      String s = String.format(Locale.ROOT, "%.1f", d);
      days = s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    } else {
      days = String.format(Locale.KOREA, "%,d", Math.round(d));
    }
    return "남은 일수 " + days + "일";
  }

  /** 채울 비율(0~1)입니다. 값이 없거나 최대 일수가 0 이하이면 0입니다. */
  double fraction() {
    if (risk == Risk.NO_SALES
        || !Double.isFinite(daysLeft)
        || !Double.isFinite(maxDays)
        || maxDays <= 0) {
      return 0;
    }
    return Math.max(0, Math.min(1, daysLeft / maxDays));
  }

  @Override
  protected void paintComponent(Graphics g) {
    Insets in = getInsets();
    int w = getWidth() - in.left - in.right;
    int availH = getHeight() - in.top - in.bottom;
    int h = Math.min(BAR_HEIGHT, availH);
    if (w <= 0 || h <= 0) {
      return;
    }
    double y = in.top + (availH - h) / 2.0;
    Graphics2D g2 = ChartSupport.prepare(g);
    try {
      Tokens t = Theme.tokens();
      Shape track = new RoundRectangle2D.Double(in.left, y, w, h, h, h);
      g2.setColor(t.surfaceAlt());
      g2.fill(track);
      if (risk == Risk.NO_SALES || !Double.isFinite(daysLeft)) {
        paintStripes(g2, t, track, in.left, y, w, h);
        return;
      }
      double fill = w * fraction();
      if (fill <= 0) {
        return;
      }
      fill = Math.max(fill, h);
      g2.setColor(colorFor(t));
      g2.fill(new RoundRectangle2D.Double(in.left, y, fill, h, h, h));
    } finally {
      g2.dispose();
    }
  }

  private Color colorFor(Tokens t) {
    return switch (risk) {
      case CRITICAL -> t.danger();
      case WARNING -> t.warning();
      case OK -> t.accent();
      case NO_SALES -> t.textMuted();
    };
  }

  private static void paintStripes(
      Graphics2D g, Tokens t, Shape track, double x, double y, double w, double h) {
    g.clip(track);
    g.setColor(ChartSupport.alpha(t.textMuted(), 0.35));
    g.setStroke(new BasicStroke(1.2f));
    for (double sx = x - h; sx < x + w + h; sx += 5) {
      g.draw(new Line2D.Double(sx, y + h, sx + h, y));
    }
  }
}
