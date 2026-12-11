package market.error;

/** 로그인 실패. 잠금 중이면 lockedSeconds가 남은 초이고, 아니면 0입니다. */
public class AuthException extends AppException {
  private static final long serialVersionUID = 1L;
  private final long lockedSeconds;

  /**
   * 인증 예외를 만듭니다.
   *
   * @param message 사용자에게 보여 줄 이유
   * @param lockedSeconds 잠금 남은 초(잠금이 아니면 0)
   */
  public AuthException(String message, long lockedSeconds) {
    super(message);
    this.lockedSeconds = lockedSeconds;
  }

  /**
   * 잠금 남은 초를 돌려줍니다.
   *
   * @return 남은 초
   */
  public long lockedSeconds() {
    return lockedSeconds;
  }
}
