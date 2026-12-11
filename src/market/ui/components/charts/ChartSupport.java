package market.ui.components.charts;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.util.List;
import java.util.Locale;
import javax.swing.JComponent;
import market.ui.theme.Tokens;

/** 차트들이 함께 쓰는 그리기·숫자 형식 도우미입니다. */
final class ChartSupport {

  /** 세로축 눈금 간격 수입니다. 가로 격자선은 0을 포함해 이 값 + 1개입니다. */
  static final int GRID_STEPS = 4;

  /** 축 글자 크기(px)입니다. */
  static final float AXIS_FONT_SIZE = 11f;

  /** 눈금 간격 후보(10^k 배수)입니다. 오름차순입니다. */
  private static final double[] NICE = {1, 2, 2.5, 3, 4, 5, 6, 8, 10};

  private static final double MAN = 1e4;
  private static final double EOK = 1e8;

  private ChartSupport() {}

  /** 안티에일리어싱을 켠 그래픽 복사본을 만듭니다. 다 쓰면 dispose합니다. */
  static Graphics2D prepare(Graphics g) {
    Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    g2.setRenderingHint(
        RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    return g2;
  }

  /** 색에 투명도(0~1)를 입힙니다. */
  static Color alpha(Color c, double a) {
    int value = (int) Math.round(Math.max(0, Math.min(1, a)) * c.getAlpha());
    return new Color(c.getRed(), c.getGreen(), c.getBlue(), value);
  }

  /** a에서 b 쪽으로 t(0~1)만큼 섞은 색입니다. */
  static Color mix(Color a, Color b, double t) {
    double u = 1 - t;
    return new Color(
        (int) Math.round(a.getRed() * u + b.getRed() * t),
        (int) Math.round(a.getGreen() * u + b.getGreen() * t),
        (int) Math.round(a.getBlue() * u + b.getBlue() * t));
  }

  /** 원 단위 금액 전체 표기입니다. 예: ₩12,840,000 */
  static String money(double v) {
    long won = Math.round(finite(v));
    return won < 0 ? String.format(Locale.KOREA, "-₩%,d", -won) : "₩" + grouped(won);
  }

  /** 축과 요약에 쓰는 짧은 금액 표기입니다. 예: 8,400 / 1.2만 / 340만 / 1.2억 */
  static String compact(double v) {
    double value = finite(v);
    String sign = value < 0 ? "-" : "";
    double abs = Math.abs(value);
    if (abs < MAN) {
      return sign + grouped(Math.round(abs));
    }
    if (Math.round(abs / MAN) < MAN) {
      return sign + unit(abs / MAN, "만");
    }
    return sign + unit(abs / EOK, "억");
  }

  private static String unit(double x, String suffix) {
    if (x < 10) {
      String s = String.format(Locale.ROOT, "%.1f", x);
      return (s.endsWith(".0") ? s.substring(0, s.length() - 2) : s) + suffix;
    }
    return grouped(Math.round(x)) + suffix;
  }

  private static String grouped(long v) {
    return String.format(Locale.KOREA, "%,d", v);
  }

  /** 유한하지 않은 값(NaN, 무한대)은 0으로 봅니다. */
  static double finite(double v) {
    return Double.isFinite(v) ? v : 0;
  }

  /** 목록을 배열로 복사합니다. null과 유한하지 않은 값은 0이 됩니다. */
  static double[] toArray(List<Double> values) {
    double[] out = new double[values.size()];
    for (int i = 0; i < out.length; i++) {
      Double v = values.get(i);
      out[i] = v == null ? 0 : finite(v);
    }
    return out;
  }

  /** 두 목록의 길이가 다르면 IllegalArgumentException을 던집니다. */
  static void requireSameSize(List<?> a, List<?> b, String what) {
    if (a == null || b == null) {
      throw new IllegalArgumentException(what + " 목록이 없습니다");
    }
    if (a.size() != b.size()) {
      throw new IllegalArgumentException(what + " 개수가 다릅니다: " + a.size() + " / " + b.size());
    }
  }

  /** 최댓값을 덮는 보기 좋은 눈금 간격(1, 2, 2.5, 3, 4, 5, 6, 8 × 10^k)입니다. 값이 없으면 1만입니다. */
  static double niceStep(double max) {
    if (!Double.isFinite(max) || max <= 0) {
      return MAN;
    }
    double raw = Math.max(1, max / GRID_STEPS);
    double exp = Math.pow(10, Math.floor(Math.log10(raw)));
    double f = raw / exp;
    for (double nice : NICE) {
      if (f <= nice) {
        return nice * exp;
      }
    }
    return 10 * exp;
  }

  /** 배열의 최댓값입니다(빈 배열이면 0). */
  static double max(double[] values) {
    double m = 0;
    for (double v : values) {
      m = Math.max(m, v);
    }
    return m;
  }

  /**
   * 세로축 글자와 아래쪽 글자 띠를 뺀 그림 영역을 계산합니다. 공간이 모자라면 폭이나 높이가 0 이하일 수 있습니다.
   *
   * @param c 대상 컴포넌트(insets를 반영)
   * @param fm 축 글꼴 정보
   * @param step 세로축 눈금 간격
   */
  static Rectangle plotArea(JComponent c, FontMetrics fm, double step) {
    Insets in = c.getInsets();
    int labelW = 0;
    for (int i = 0; i <= GRID_STEPS; i++) {
      labelW = Math.max(labelW, fm.stringWidth(compact(step * i)));
    }
    int left = in.left + labelW + 10;
    int top = in.top + fm.getAscent() / 2 + 2;
    int right = c.getWidth() - in.right - 6;
    int bottom = c.getHeight() - in.bottom - fm.getHeight() - 8;
    return new Rectangle(left, top, right - left, bottom - top);
  }

  /** 가로 격자선과 세로축 금액 글자를 그립니다. 맨 아래(0) 선은 조금 더 진합니다. */
  static void drawGrid(Graphics2D g, Tokens t, FontMetrics fm, Rectangle plot, double step) {
    g.setFont(fm.getFont());
    // 줄 간격이 글자 높이보다 좁으면 글자를 건너뛰어 겹치지 않게 합니다(선은 모두 그립니다).
    double gap = (double) plot.height / GRID_STEPS;
    int every = gap <= 0 ? GRID_STEPS : (int) Math.ceil((fm.getHeight() + 2) / gap);
    for (int i = 0; i <= GRID_STEPS; i++) {
      double y = plot.y + plot.height - (double) plot.height * i / GRID_STEPS;
      g.setColor(i == 0 ? t.border() : alpha(t.border(), 0.55));
      g.draw(new Line2D.Double(plot.x, y, plot.x + plot.width, y));
      if (i % every != 0) {
        continue;
      }
      String label = compact(step * i);
      g.setColor(t.textMuted());
      int textX = plot.x - 10 - fm.stringWidth(label);
      g.drawString(label, textX, (float) (y + (fm.getAscent() - fm.getDescent()) / 2.0));
    }
  }

  /** 값이 없을 때 그리는 옅은 바닥선입니다. */
  static void drawEmptyBaseline(Graphics2D g, Tokens t, JComponent c) {
    Insets in = c.getInsets();
    int y = c.getHeight() - in.bottom - 1;
    g.setColor(alpha(t.border(), 0.8));
    g.draw(new Line2D.Double(in.left, y, c.getWidth() - in.right, y));
  }

  /** 가운데를 cx에 맞추되 [minX, maxX] 안에 들어가게 글자를 그립니다. */
  static void drawClamped(
      Graphics2D g, FontMetrics fm, String s, double cx, float baseline, int minX, int maxX) {
    int w = fm.stringWidth(s);
    double x = Math.max(minX, Math.min(maxX - w, cx - w / 2.0));
    g.drawString(s, (float) x, baseline);
  }

  /** 주어진 폭에 맞게 글자를 줄이고 말줄임표를 붙입니다. 한 글자도 안 들어가면 빈 문자열입니다. */
  static String ellipsize(String s, FontMetrics fm, int maxW) {
    if (fm.stringWidth(s) <= maxW) {
      return s;
    }
    String dots = "…";
    for (int end = s.length() - 1; end > 0; end--) {
      String cut = s.substring(0, end) + dots;
      if (fm.stringWidth(cut) <= maxW) {
        return cut;
      }
    }
    return "";
  }

  /** 툴팁 HTML에 넣을 글자를 이스케이프합니다. */
  static String html(String s) {
    if (s == null) {
      return "";
    }
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
