package market.ui.components;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Color;
import java.awt.Cursor;
import javax.swing.JButton;
import market.ui.theme.ColorMath;
import market.ui.theme.Fonts;
import market.ui.theme.Icons;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/** 시안의 버튼입니다. 색은 테마 토큰에서 오고 테마가 바뀌면 다시 칠합니다. */
public class Button extends JButton {

  private static final long serialVersionUID = 1L;
  private static final int ICON_SIZE = 16;

  private final ButtonKind kind;
  private String iconName;

  /**
   * 글자만 있는 버튼을 만듭니다.
   *
   * @param text 글자
   * @param kind 종류
   */
  public Button(String text, ButtonKind kind) {
    this(text, null, kind);
  }

  /**
   * 아이콘이 있는 버튼을 만듭니다.
   *
   * @param text 글자
   * @param iconName Lucide 아이콘 이름(null이면 없음)
   * @param kind 종류
   */
  @SuppressWarnings("this-escape") // 생성 중 스타일만 적용하고 하위 클래스 상태는 읽지 않습니다
  public Button(String text, String iconName, ButtonKind kind) {
    super(text);
    this.kind = kind;
    this.iconName = iconName;
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    setFocusPainted(false);
    restyle();
  }

  /**
   * 아이콘을 바꿉니다(예: 재생 ↔ 일시정지).
   *
   * @param name Lucide 아이콘 이름(null이면 없음)
   */
  public void setIconName(String name) {
    iconName = name;
    if (name == null) {
      setIcon(null);
    }
    restyle();
  }

  /** 종류입니다. */
  public ButtonKind kind() {
    return kind;
  }

  @Override
  public void updateUI() {
    super.updateUI();
    // updateUI는 상위 생성자에서도 불리므로 kind가 아직 없을 수 있습니다.
    if (kind != null) {
      restyle();
    }
  }

  private void restyle() {
    Tokens t = Theme.tokens();
    Color bg;
    Color fg;
    Color border;
    switch (kind) {
      case PRIMARY -> {
        bg = t.accent();
        fg = t.onAccent();
        border = t.accent();
      }
      case DANGER -> {
        bg = t.danger();
        fg = Theme.isDark() ? t.bg() : Color.WHITE;
        border = t.danger();
      }
      case GHOST -> {
        bg = null;
        fg = t.text();
        border = null;
      }
      default -> {
        bg = t.surface();
        fg = t.text();
        border = t.border();
      }
    }
    StringBuilder style = new StringBuilder("arc:10; margin:7,14,7,14; focusWidth:0;");
    if (bg == null) {
      putClientProperty(
          FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
      style.append("hoverBackground:").append(ColorMath.hex(t.surfaceAlt())).append(';');
    } else {
      putClientProperty(FlatClientProperties.BUTTON_TYPE, null);
      style.append("background:").append(ColorMath.hex(bg)).append(';');
      style.append("borderColor:").append(ColorMath.hex(border)).append(';');
      style.append("hoverBorderColor:").append(ColorMath.hex(border)).append(';');
      style.append("hoverBackground:").append(ColorMath.hex(shade(bg))).append(';');
      style.append("pressedBackground:").append(ColorMath.hex(shade(shade(bg)))).append(';');
    }
    style.append("foreground:").append(ColorMath.hex(fg)).append(';');
    putClientProperty(FlatClientProperties.STYLE, style.toString());
    setFont(Fonts.semibold(13));
    if (iconName != null) {
      setIcon(Icons.get(iconName, ICON_SIZE, fg));
      setIconTextGap(6);
    }
  }

  /** 눌림·올림 상태용으로 조금 어둡게(다크에서는 밝게) 합니다. */
  private static Color shade(Color c) {
    float k = Theme.isDark() ? 1.08f : 0.94f;
    return new Color(
        Math.min(255, Math.round(c.getRed() * k)),
        Math.min(255, Math.round(c.getGreen() * k)),
        Math.min(255, Math.round(c.getBlue() * k)));
  }
}
