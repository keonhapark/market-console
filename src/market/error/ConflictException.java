package market.error;

/** 다른 데이터와 충돌해 처리할 수 없을 때 던집니다(예: 주문에 쓰인 상품 삭제, 중복 이름). */
public class ConflictException extends AppException {
  private static final long serialVersionUID = 1L;

  /**
   * 충돌 예외를 만듭니다.
   *
   * @param message 사용자에게 보여 줄 이유
   */
  public ConflictException(String message) {
    super(message);
  }
}
