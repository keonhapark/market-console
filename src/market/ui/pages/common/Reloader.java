package market.ui.pages.common;

import java.util.function.Consumer;
import java.util.function.Supplier;
import market.ui.components.Ui;

/**
 * 화면 새로 고침을 한 번에 하나씩 돌립니다. 불러오는 중에 다시 요청하면 끝난 뒤 한 번만 더 부르므로, 이벤트가 몰려도 DB 호출이 쌓이지 않고 늦게 온 예전 결과가 새
 * 결과를 덮지 않습니다. 모든 메서드는 EDT에서 부릅니다.
 *
 * @param <T> 불러오는 결과 타입
 */
public final class Reloader<T> {
  private final Supplier<Supplier<T>> prepare;
  private final Consumer<T> onSuccess;
  private final Consumer<Throwable> onFailure;
  private boolean busy;
  private boolean again;

  /**
   * 만듭니다.
   *
   * @param prepare EDT에서 화면 상태(검색 조건 등)를 읽어 백그라운드 작업을 만듭니다
   * @param onSuccess 성공 콜백(EDT)
   * @param onFailure 실패 콜백(EDT)
   */
  public Reloader(
      Supplier<Supplier<T>> prepare, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
    this.prepare = prepare;
    this.onSuccess = onSuccess;
    this.onFailure = onFailure;
  }

  /** 새로 고침을 요청합니다. */
  public void reload() {
    if (busy) {
      again = true;
      return;
    }
    busy = true;
    Ui.async(
        prepare.get(),
        result -> finish(() -> onSuccess.accept(result)),
        error -> finish(() -> onFailure.accept(error)));
  }

  private void finish(Runnable apply) {
    busy = false;
    if (again) {
      // 그사이 조건이 바뀌었으므로 이번 결과는 버리지 않되 바로 다시 불러옵니다.
      again = false;
      apply.run();
      reload();
    } else {
      apply.run();
    }
  }
}
