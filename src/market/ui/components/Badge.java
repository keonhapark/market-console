package market.ui.components;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/** 상태를 나타내는 알약 모양 표시입니다(예: 품절, 결제 완료). 색은 그릴 때마다 테마에서 읽습니다. */
public final class Badge extends JComponent {

  private static final long serialVersionUID = 1L;
  private static final int PAD_X = 9;
  private static final int HEIGHT = 22;

  private String text;
  private Tone tone;

  /**
   * 배지를 만듭니다.
   *
   * @param text 글자
   * @param tone 색
   */
  public Badge(String text, Tone tone) {
    this.text = text;
    this.tone = tone;
    setFont(Fonts.semibold(12));
    setOpaque(false);
  }

  /** 글자와 색을 바꿉니다. */
  public void set(String newText, Tone newTone) {
    this.text = newText;
    this.tone = newTone;
    revalidate();
    repaint();
  }

  @Override
  public AccessibleContext getAccessibleContext() {
    if (accessibleContext == null) {
      accessibleContext = new AccessibleBadge();
    }
    return accessibleContext;
  }

  /** 화면 읽기 프로그램에 배지 글자를 알려 줍니다. */
  private final class AccessibleBadge extends AccessibleJComponent {
    private static final long serialVersionUID = 1L;

    @Override
    public AccessibleRole getAccessibleRole() {
      return AccessibleRole.LABEL;
    }

    @Override
    public String getAccessibleName() {
      String own = super.getAccessibleName();
      return own != null ? own : text;
    }
  }

  /** 현재 글자입니다. */
  public String text() {
    return text;
  }

  /** 현재 색입니다. */
  public Tone tone() {
    return tone;
  }

  @Override
  public Dimension getPreferredSize() {
    int w = getFontMetrics(getFont()).stringWidth(text) + PAD_X * 2;
    return new Dimension(w, HEIGHT);
  }

  @Override
  public Dimension getMinimumSize() {
    return getPreferredSize();
  }

  @Override
  public Dimension getMaximumSize() {
    return getPreferredSize();
  }

  @Override
  protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      Tokens t = Theme.tokens();
      Dimension d = getPreferredSize();
      int x = Math.max(0, (getWidth() - d.width) / 2);
      int y = Math.max(0, (getHeight() - d.height) / 2);
      g.setColor(tone.bg(t));
      g.fillRoundRect(x, y, d.width, d.height, d.height, d.height);
      g.setColor(tone.fg(t));
      g.setFont(getFont());
      var fm = g.getFontMetrics();
      g.drawString(text, x + PAD_X, y + (d.height + fm.getAscent() - fm.getDescent()) / 2);
    } finally {
      g.dispose();
    }
  }
}
