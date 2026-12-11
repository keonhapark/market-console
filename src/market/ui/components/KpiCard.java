package market.ui.components;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JComponent;
import javax.swing.JLabel;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;

/**
 * 대시보드의 지표 카드입니다(이름표, 큰 숫자, 증감). 숫자가 바뀌면 이전 값에서 새 값까지 스프링으로 올라가거나 내려갑니다. 숫자 부분은 고정폭 숫자 글꼴로 그려서 바뀌는
 * 동안 폭이 흔들리지 않습니다.
 */
public final class KpiCard extends Card {

  private static final long serialVersionUID = 1L;

  /** "₩12,840,000", "312건", "41.5%"에서 숫자 부분을 찾습니다. */
  private static final Pattern NUMBER = Pattern.compile("-?[0-9][0-9,]*(\\.[0-9]+)?");

  private final JLabel label = new JLabel();
  private final ValueText value = new ValueText();
  private final JLabel delta = new JLabel(" ");
  private double shown;
  private transient Animation anim;
  private Tone deltaTone = Tone.NEUTRAL;
  private String animShape;

  /**
   * 지표 카드를 만듭니다.
   *
   * @param label 지표 이름(예: "오늘 매출")
   */
  public KpiCard(String label) {
    this.label.setText(label);
    this.label.setFont(Fonts.regular(13));
    delta.setFont(Fonts.semibold(12));
    add(this.label, BorderLayout.NORTH);
    add(value, BorderLayout.CENTER);
    add(delta, BorderLayout.SOUTH);
    recolor();
    getAccessibleContext().setAccessibleName(label);
  }

  @Override
  public void updateUI() {
    super.updateUI();
    // 상위 생성자에서도 불리므로 필드가 아직 없을 수 있습니다.
    if (delta != null) {
      recolor();
    }
  }

  /** 테마가 바뀌면 글자색을 다시 칠합니다. */
  private void recolor() {
    label.setForeground(Theme.tokens().textMuted());
    delta.setForeground(deltaTone.fg(Theme.tokens()));
  }

  /**
   * 값을 바꿉니다.
   *
   * @param formatted 형식을 갖춘 값(예: "₩12,840,000", "312건"). 숫자가 없으면 그대로 보여 줍니다
   * @param deltaText 증감 문구(예: "▲ 8.2% 어제 대비"). null이면 비웁니다
   * @param tone 증감 문구 색
   */
  public void setValue(String formatted, String deltaText, Tone tone) {
    delta.setText(deltaText == null ? " " : deltaText);
    deltaTone = tone;
    recolor();
    getAccessibleContext()
        .setAccessibleName(
            label.getText() + " " + formatted + (deltaText == null ? "" : ", " + deltaText));
    Matcher m = NUMBER.matcher(formatted);
    if (!m.find()) {
      cancelAnimation();
      // "—"처럼 숫자가 없으면 그대로 보여 주고, 다음 숫자는 0부터 올라가게 합니다.
      shown = 0;
      value.set(formatted, "", "");
      return;
    }
    String num = m.group();
    double target = Double.parseDouble(num.replace(",", ""));
    int decimals = m.group(1) == null ? 0 : m.group(1).length() - 1;
    // 원래 글자에 쉼표가 있을 때만 묶음 표시를 합니다("2026년"이 "2,026년"이 되지 않게).
    boolean grouping = num.contains(",");
    String prefix = formatted.substring(0, m.start());
    String suffix = formatted.substring(m.end());
    String shape = prefix + '\u0000' + suffix + '\u0000' + decimals + grouping;
    if (anim != null && anim.isRunning() && shape.equals(animShape)) {
      // 같은 모양의 값이 연달아 오면 속도를 이어받아 새 목표로 방향만 틉니다.
      anim.retarget(target);
      return;
    }
    cancelAnimation();
    animShape = shape;
    double from = shown;
    anim =
        Animator.animate(
            from,
            target,
            SpringSpec.GENTLE,
            v -> {
              shown = v;
              value.set(prefix, format(v, decimals, grouping), suffix);
            },
            null);
  }

  private void cancelAnimation() {
    if (anim != null) {
      anim.cancel();
      anim = null;
    }
  }

  /** 지금 보이는 값 글자입니다(애니메이션 중이면 중간값). */
  public String valueText() {
    return value.prefix + value.number + value.suffix;
  }

  private static String format(double v, int decimals, boolean grouping) {
    String pattern = "%" + (grouping ? "," : "") + "." + decimals + "f";
    String s = String.format(Locale.KOREA, pattern, v);
    // 부호가 바뀌는 중간에 "-0"이 잠깐 보이지 않게 합니다.
    return s.matches("-0([.,]0*)?") ? s.substring(1) : s;
  }

  /** 앞뒤 글자는 본문 굵은 글꼴, 숫자는 고정폭 숫자 글꼴로 그립니다. */
  private static final class ValueText extends JComponent {
    private static final long serialVersionUID = 1L;
    private static final float SIZE = 28f;
    private final Font textFont = Fonts.bold(SIZE);
    private final Font numberFont = Fonts.numeric(SIZE);
    private String prefix = "";
    private String number = "—";
    private String suffix = "";

    void set(String p, String n, String s) {
      prefix = p;
      number = n;
      suffix = s;
      repaint();
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(120, getFontMetrics(textFont).getHeight() + 4);
    }

    @Override
    public Dimension getMinimumSize() {
      return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Theme.tokens().text());
        FontMetrics fm = g.getFontMetrics(textFont);
        int y = fm.getAscent();
        int x = 0;
        g.setFont(textFont);
        g.drawString(prefix, x, y);
        x += fm.stringWidth(prefix);
        g.setFont(numberFont);
        g.drawString(number, x, y);
        x += g.getFontMetrics(numberFont).stringWidth(number);
        g.setFont(textFont);
        g.drawString(suffix, x, y);
      } finally {
        g.dispose();
      }
    }
  }
}
