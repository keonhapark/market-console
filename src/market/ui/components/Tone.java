package market.ui.components;

import java.awt.Color;
import market.ui.theme.ColorMath;
import market.ui.theme.Tokens;

/** 배지·증감 표시 등의 의미 색입니다. */
public enum Tone {
  /** 중립(회색). */
  NEUTRAL,
  /** 강조(포인트 색). */
  ACCENT,
  /** 성공·증가. */
  SUCCESS,
  /** 주의. */
  WARNING,
  /** 위험·감소. */
  DANGER;

  /** 이 톤의 글자색입니다. */
  public Color fg(Tokens t) {
    // 어떤 seed 색에서도 배지 글자가 배지 바탕 위에서 AA(4.5:1)를 넘게 맞춥니다.
    return readable(rawFg(t), bg(t));
  }

  private Color rawFg(Tokens t) {
    return switch (this) {
      case NEUTRAL -> t.textMuted();
      case ACCENT -> t.accent();
      case SUCCESS -> t.success();
      case WARNING -> t.warning();
      case DANGER -> t.danger();
    };
  }

  /** 이 톤의 옅은 배경색입니다. */
  public Color bg(Tokens t) {
    return switch (this) {
      case NEUTRAL -> t.surfaceAlt();
      case ACCENT -> t.accentSoft();
      case SUCCESS -> t.successSoft();
      case WARNING -> t.warningSoft();
      case DANGER -> t.dangerSoft();
    };
  }

  /** AA 대비입니다. */
  static final double MIN_CONTRAST = 4.5;

  /** 대비가 모자라면 바탕이 밝을 때는 검정 쪽으로, 어두울 때는 흰색 쪽으로 조금씩 옮겨 대비를 맞춥니다. */
  static Color readable(Color fg, Color bg) {
    if (ColorMath.contrast(fg, bg) >= MIN_CONTRAST) {
      return fg;
    }
    int target = ColorMath.luminance(bg) > 0.18 ? 0 : 255;
    for (int step = 1; step <= 20; step++) {
      double k = step / 20.0;
      Color c =
          new Color(
              mix(fg.getRed(), target, k),
              mix(fg.getGreen(), target, k),
              mix(fg.getBlue(), target, k));
      if (ColorMath.contrast(c, bg) >= MIN_CONTRAST) {
        return c;
      }
    }
    return target == 0 ? Color.BLACK : Color.WHITE;
  }

  private static int mix(int a, int b, double k) {
    return (int) Math.round(a + (b - a) * k);
  }
}
