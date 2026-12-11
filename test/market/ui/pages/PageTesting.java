package market.ui.pages;

import static org.junit.jupiter.api.Assertions.fail;

import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;

/** 화면 테스트 도우미입니다. Ui.async 결과가 EDT에 반영될 때까지 기다립니다. */
public final class PageTesting {
  private PageTesting() {}

  /** EDT에서 조건이 참이 될 때까지 최대 5초 기다립니다. */
  public static void await(String what, BooleanSupplier cond) throws Exception {
    long end = System.currentTimeMillis() + 5000;
    while (true) {
      boolean[] ok = new boolean[1];
      SwingUtilities.invokeAndWait(() -> ok[0] = cond.getAsBoolean());
      if (ok[0]) {
        return;
      }
      if (System.currentTimeMillis() > end) {
        fail("시간 안에 끝나지 않았습니다: " + what);
      }
      Thread.sleep(20);
    }
  }

  /** EDT에서 실행하고 끝날 때까지 기다립니다. */
  public static void onEdt(Runnable r) throws Exception {
    SwingUtilities.invokeAndWait(r);
  }
}
