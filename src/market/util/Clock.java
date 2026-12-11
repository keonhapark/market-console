package market.util;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 현재 시각 공급자. 테스트에서 시간을 고정할 때 바꿔 끼웁니다. */
@FunctionalInterface
public interface Clock {
  /**
   * 현재 시각을 돌려줍니다.
   *
   * @return 현재 시각
   */
  LocalDateTime now();

  /**
   * 오늘 날짜를 돌려줍니다.
   *
   * @return 오늘
   */
  default LocalDate today() {
    return now().toLocalDate();
  }

  /**
   * 시스템 시계를 돌려줍니다.
   *
   * @return 시스템 시계
   */
  static Clock system() {
    return LocalDateTime::now;
  }
}
