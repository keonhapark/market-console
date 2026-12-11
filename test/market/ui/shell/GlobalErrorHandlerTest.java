package market.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.GraphicsEnvironment;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;
import market.error.ValidationException;
import market.ui.components.Toast;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GlobalErrorHandlerTest {

  private Thread.UncaughtExceptionHandler previous;
  private Level previousLevel;
  private final Logger log = Logger.getLogger(GlobalErrorHandler.class.getName());

  @BeforeEach
  void save() {
    previous = Thread.getDefaultUncaughtExceptionHandler();
    previousLevel = log.getLevel();
    log.setLevel(Level.OFF); // 일부러 던지는 예외의 스택을 테스트 출력에 남기지 않습니다
  }

  @AfterEach
  void restore() {
    Thread.setDefaultUncaughtExceptionHandler(previous);
    log.setLevel(previousLevel);
  }

  private static int awaitToasts(AppShell shell, int expected) throws Exception {
    long end = System.currentTimeMillis() + 3000;
    int[] n = {0};
    while (System.currentTimeMillis() < end) {
      SwingUtilities.invokeAndWait(() -> n[0] = Toast.showing(shell.toastHost()));
      if (n[0] >= expected) {
        break;
      }
      Thread.sleep(20);
    }
    return n[0];
  }

  @Test
  void uncaughtShowsToast() throws Exception {
    AtomicReference<AppShell> ref = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      r.register(new FakePage("a", NavGroup.OPERATIONS));
      AppShell shell = new AppShell(null, r);
      shell.root().setSize(1200, 800);
      shell.root().doLayout();
      shell.navigate("a");
      ref.set(shell);
    });
    AppShell shell = ref.get();
    GlobalErrorHandler.install(shell);

    SwingUtilities.invokeLater(() -> {
      throw new IllegalStateException("테스트용 예외");
    });
    assertEquals(1, awaitToasts(shell, 1));

    // 앱은 계속 동작합니다: EDT가 다시 일하고, 셸 상태도 그대로입니다.
    SwingUtilities.invokeAndWait(() -> {
      assertEquals("a", shell.currentPage().id());
      assertTrue(shell.root().getComponentCount() > 0);
      if (!GraphicsEnvironment.isHeadless()) {
        assertNotNull(shell.frame());
      }
    });

    // 다른 문구는 새 토스트로 쌓이고, AppException 메시지는 그대로 보입니다.
    Thread worker =
        new Thread(() -> {
          throw new ValidationException("price", "가격을 확인해 주세요");
        });
    worker.start();
    worker.join();
    assertEquals(2, awaitToasts(shell, 2));
  }
}
