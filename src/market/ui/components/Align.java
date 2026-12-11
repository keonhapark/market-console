package market.ui.components;

import javax.swing.SwingConstants;

/** 표 열의 가로 정렬입니다. */
public enum Align {
  /** 왼쪽(글자). */
  LEFT(SwingConstants.LEADING),
  /** 가운데(배지, 상태). */
  CENTER(SwingConstants.CENTER),
  /** 오른쪽(숫자, 금액). */
  RIGHT(SwingConstants.TRAILING);

  private final int swing;

  Align(int swing) {
    this.swing = swing;
  }

  /** Swing 정렬 상수입니다. */
  public int swing() {
    return swing;
  }
}
