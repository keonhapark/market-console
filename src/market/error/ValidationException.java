package market.error;

/** 입력값이 규칙에 맞지 않을 때 던집니다. field는 문제가 된 입력 항목의 이름입니다. */
public class ValidationException extends AppException {
  private static final long serialVersionUID = 1L;
  private final String field;

  /**
   * 검증 예외를 만듭니다.
   *
   * @param field 문제가 된 입력 항목 이름(예: "가격")
   * @param message 사용자에게 보여 줄 이유
   */
  public ValidationException(String field, String message) {
    super(message);
    this.field = field;
  }

  /**
   * 원인이 있는 검증 예외를 만듭니다.
   *
   * @param field 문제가 된 입력 항목 이름
   * @param message 사용자에게 보여 줄 이유
   * @param cause 원인
   */
  public ValidationException(String field, String message, Throwable cause) {
    super(message, cause);
    this.field = field;
  }

  /**
   * 문제가 된 입력 항목 이름을 돌려줍니다.
   *
   * @return 입력 항목 이름
   */
  public String field() {
    return field;
  }
}
