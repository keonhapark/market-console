package market.ui.components;

import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import market.error.AppException;

/** EDT 유틸입니다. 화면에서 DB를 부를 때는 항상 {@link #async}를 씁니다. */
public final class Ui {

  /** AppException이 아닌 예외에 보여 줄 문구입니다. */
  public static final String UNKNOWN_ERROR = "알 수 없는 오류가 발생했습니다";

  private Ui() {}

  /**
   * 작업을 EDT 밖에서 실행하고 결과를 EDT에서 넘깁니다. 실패하면 {@link AppException}은 그 메시지로, 그 밖의 예외는 "알 수 없는 오류가
   * 발생했습니다"로 오류 토스트를 띄웁니다.
   *
   * @param work 백그라운드 작업(DB 호출 등)
   * @param onSuccess 성공 시 EDT에서 받을 콜백
   * @param <T> 결과 타입
   */
  public static <T> void async(Supplier<T> work, Consumer<T> onSuccess) {
    async(work, onSuccess, e -> {});
  }

  /**
   * {@link #async(Supplier, Consumer)}와 같고, 실패하면 오류 토스트를 띄운 뒤 onFailure도 EDT에서 부릅니다. 불러오는 중 표시를 끄는
   * 등 실패 뒤 정리가 필요할 때 씁니다.
   *
   * @param work 백그라운드 작업
   * @param onSuccess 성공 콜백(EDT)
   * @param onFailure 실패 콜백(EDT). 원인 예외를 받습니다
   * @param <T> 결과 타입
   */
  public static <T> void async(
      Supplier<T> work, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
    new SwingWorker<T, Void>() {
      @Override
      protected T doInBackground() {
        return work.get();
      }

      @Override
      protected void done() {
        T result;
        try {
          result = get();
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          return;
        } catch (ExecutionException e) {
          Toast.error(null, messageFor(e.getCause()));
          onFailure.accept(e.getCause());
          return;
        }
        onSuccess.accept(result);
      }
    }.execute();
  }

  /** 예외를 사용자에게 보여 줄 한국어 문구로 바꿉니다. */
  public static String messageFor(Throwable t) {
    if (t instanceof AppException && t.getMessage() != null) {
      return t.getMessage();
    }
    return UNKNOWN_ERROR;
  }

  /** EDT에서 실행합니다. 이미 EDT이면 바로 실행합니다. */
  public static void onEdt(Runnable r) {
    if (SwingUtilities.isEventDispatchThread()) {
      r.run();
    } else {
      SwingUtilities.invokeLater(r);
    }
  }
}
