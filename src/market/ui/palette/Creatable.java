package market.ui.palette;

/** 새 항목 입력 창을 열 수 있는 화면입니다. 상품·주문 화면이 구현하면 팔레트에 "새 상품", "새 주문" 명령이 생깁니다. */
public interface Creatable {
  /** 새 항목 입력 창을 엽니다(EDT). 화면으로 이동한 뒤에 불립니다. */
  void openCreate();
}
