package market.domain;

/** 주문 상태. */
public enum OrderStatus {
  PAID("결제 완료"),
  SHIPPED("배송 중"),
  DELIVERED("배송 완료"),
  CANCELLED("취소");

  private final String label;

  OrderStatus(String label) {
    this.label = label;
  }

  /**
   * 화면에 보여 줄 한국어 이름을 돌려줍니다.
   *
   * @return 한국어 이름
   */
  public String label() {
    return label;
  }
}
