package market.error;

/** 앱의 모든 업무 예외의 부모입니다. getMessage()는 사용자에게 그대로 보여 줄 한국어 문장입니다. */
public class AppException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  /**
   * 메시지만 있는 예외를 만듭니다.
   *
   * @param message 사용자에게 보여 줄 한국어 메시지
   */
  public AppException(String message) {
    super(message);
  }

  /**
   * 원인 예외가 있는 예외를 만듭니다.
   *
   * @param message 사용자에게 보여 줄 한국어 메시지
   * @param cause 원인
   */
  public AppException(String message, Throwable cause) {
    super(message, cause);
  }
}
