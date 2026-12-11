package market.testsupport;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;
import market.util.Clock;

/** 테스트에서 시각을 고정하고 옮길 수 있는 시계입니다. */
public final class MutableClock implements Clock {
  private final AtomicReference<LocalDateTime> now;

  /**
   * 시작 시각으로 만듭니다.
   *
   * @param start 시작 시각
   */
  public MutableClock(LocalDateTime start) {
    this.now = new AtomicReference<>(start);
  }

  @Override
  public LocalDateTime now() {
    return now.get();
  }

  /**
   * 시각을 바꿉니다.
   *
   * @param t 새 시각
   */
  public void set(LocalDateTime t) {
    now.set(t);
  }

  /**
   * 시각을 앞으로 옮깁니다.
   *
   * @param d 옮길 길이
   */
  public void advance(Duration d) {
    now.updateAndGet(t -> t.plus(d));
  }
}
