package market.ui.components;

import java.awt.Color;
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
}
