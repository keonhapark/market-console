package market.ui.components;

/** 버튼 종류입니다. 한 화면에 PRIMARY는 하나만 둡니다. */
public enum ButtonKind {
  /** 주 동작(강조색 채움). */
  PRIMARY,
  /** 보조 동작(흰 바탕과 테두리). */
  SECONDARY,
  /** 덜 중요한 동작(테두리 없음). */
  GHOST,
  /** 되돌릴 수 없는 동작(위험색 채움). */
  DANGER
}
