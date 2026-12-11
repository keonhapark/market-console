package market.ui.shell;

/** 사이드바 메뉴 묶음입니다. 선언 순서대로 위에서 아래로 놓입니다. */
public enum NavGroup {
  /** 매일 쓰는 업무 화면(대시보드, 상품, 주문 등). */
  OPERATIONS("운영"),
  /** 분석 화면(예측, 세그먼트 등). */
  INSIGHTS("인사이트"),
  /** 설정과 도구. */
  SYSTEM("시스템");

  private final String label;

  NavGroup(String label) {
    this.label = label;
  }

  /** 사이드바에 보이는 묶음 이름입니다. */
  public String label() {
    return label;
  }
}
