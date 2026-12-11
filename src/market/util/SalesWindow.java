package market.util;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 재고 예측의 판매 집계 창입니다. 어제까지 windowDays일에 오늘 0시부터 지금까지를 더합니다. DAO(집계)와 서비스(정수 경계 판정)가 같은 창 길이를 쓰도록 한곳에
 * 둡니다.
 */
public final class SalesWindow {
  /** 하루의 초입니다. */
  public static final long DAY_SECONDS = 86_400;

  private SalesWindow() {}

  /**
   * 창의 시작 시각(windowDays일 전 0시)을 돌려줍니다.
   *
   * @param now 지금(Clock 값)
   * @param windowDays 오늘을 뺀 일수
   * @return 시작 시각
   */
  public static LocalDateTime start(LocalDateTime now, int windowDays) {
    return now.toLocalDate().minusDays(windowDays).atStartOfDay();
  }

  /**
   * 창 길이를 초로 돌려줍니다. windowDays × 86400 + 오늘 0시부터 지금까지의 초이므로 자정에도 windowDays일보다 짧아지지 않습니다.
   *
   * @param now 지금(Clock 값)
   * @param windowDays 오늘을 뺀 일수
   * @return 창 길이(초)
   */
  public static long seconds(LocalDateTime now, int windowDays) {
    long today = Duration.between(now.toLocalDate().atStartOfDay(), now).getSeconds();
    return windowDays * DAY_SECONDS + today;
  }
}
