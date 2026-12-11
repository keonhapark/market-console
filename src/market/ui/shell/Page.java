package market.ui.shell;

import javax.swing.JComponent;

/** 셸에 들어가는 화면 하나입니다. 기능 워커가 구현해 {@link market.ui.pages.Pages#registerAll}에 등록합니다. */
public interface Page {

  /** 화면 식별자입니다(예: "products"). 등록부 안에서 겹치지 않아야 합니다. */
  String id();

  /** 사이드바와 상단바에 보이는 이름입니다. */
  String title();

  /** 사이드바 아이콘(Lucide 이름)입니다. */
  String icon();

  /** 사이드바 묶음입니다. */
  NavGroup group();

  /** 화면 본문입니다. 같은 인스턴스를 계속 돌려줘야 합니다. */
  JComponent view();

  /** 화면이 보이기 직전에 EDT에서 불립니다. 데이터 불러오기와 이벤트 구독을 여기서 합니다. */
  default void onShow() {}

  /** 다른 화면으로 넘어갈 때 EDT에서 불립니다. 이벤트 구독 해제를 여기서 합니다. */
  default void onHide() {}

  /**
   * 다른 화면이 {@link Navigator#navigate(String, Object)}로 넘긴 값을 받습니다. EDT에서 {@code onShow}보다 먼저 불립니다.
   * 이미 이 화면이 보이는 중이면 {@code onShow} 없이 이것만 불리므로, 필요하면 여기서 다시 불러옵니다.
   *
   * @param arg 넘겨받은 값(null이 아님)
   */
  default void onArgument(Object arg) {}
}
