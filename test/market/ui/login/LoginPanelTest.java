package market.ui.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import market.domain.Admin;
import market.error.AuthException;
import market.error.DataAccessException;
import market.service.AuthService;
import org.junit.jupiter.api.Test;

/** 로그인 화면 로직 테스트. 서비스는 가짜를 씁니다. */
class LoginPanelTest {

  /** 동작을 필드로 바꿔 끼우는 가짜 인증 서비스입니다. */
  private static final class FakeAuth implements AuthService {
    volatile RuntimeException loginFailure;
    volatile RuntimeException prepareFailure;
    volatile boolean preparedOnEdt;
    volatile int prepared;

    @Override
    public Admin login(String username, char[] password) {
      if (loginFailure != null) {
        throw loginFailure;
      }
      return new Admin(3, "admin", new byte[] {1}, new byte[] {2});
    }

    @Override
    public void createAdmin(String username, char[] password) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void changePassword(String username, char[] current, char[] next) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void ensureDefaultAdmin() {
      preparedOnEdt = SwingUtilities.isEventDispatchThread();
      prepared++;
      if (prepareFailure != null) {
        throw prepareFailure;
      }
    }
  }

  private final FakeAuth auth = new FakeAuth();
  private final AtomicReference<Session> session = new AtomicReference<>();
  private LoginPanel panel;

  private void create() throws Exception {
    SwingUtilities.invokeAndWait(() -> panel = new LoginPanel(auth, session::set));
  }

  private static void await(BooleanSupplier condition) throws Exception {
    long deadline = System.nanoTime() + 5_000_000_000L;
    while (System.nanoTime() < deadline) {
      AtomicReference<Boolean> ok = new AtomicReference<>();
      SwingUtilities.invokeAndWait(() -> ok.set(condition.getAsBoolean()));
      if (ok.get()) {
        return;
      }
      Thread.sleep(20);
    }
    fail("조건이 5초 안에 참이 되지 않았습니다");
  }

  private void submit(String user, String password) throws Exception {
    await(() -> panel.canSubmit());
    SwingUtilities.invokeAndWait(() -> {
      panel.username().setText(user);
      panel.password().setText(password);
      panel.submit();
    });
  }

  @Test
  void preparesDefaultAdminOffEdt() throws Exception {
    create();
    await(() -> panel.canSubmit());
    assertEquals(1, auth.prepared);
    assertFalse(auth.preparedOnEdt);
  }

  @Test
  void successKeepsOnlyIdAndNameAndClearsPassword() throws Exception {
    create();
    submit("admin", "market1234!");
    await(() -> session.get() != null);
    assertEquals(new Session(3, "admin"), session.get());
    assertEquals(0, panel.password().getPassword().length);
  }

  @Test
  void wrongPasswordShowsMessageAndAllowsRetry() throws Exception {
    auth.loginFailure = new AuthException("아이디 또는 비밀번호가 올바르지 않습니다", 0);
    create();
    submit("admin", "wrong");
    await(() -> panel.message() != null);
    assertEquals("아이디 또는 비밀번호가 올바르지 않습니다", panel.message());
    assertTrue(panel.canSubmit());
    assertNull(session.get());
  }

  @Test
  void lockedCountsDownAndReenables() throws Exception {
    auth.loginFailure = new AuthException("잠겼습니다", 3);
    create();
    submit("admin", "wrong");
    await(() -> !panel.canSubmit() && panel.message() != null);
    SwingUtilities.invokeAndWait(() -> {
      assertTrue(panel.message().contains("3초"));
      panel.tick();
      assertTrue(panel.message().contains("2초"));
      panel.tick();
      panel.tick();
      assertTrue(panel.canSubmit());
      assertNull(panel.message());
    });
  }

  @Test
  void changingUsernameEndsCountdown() throws Exception {
    auth.loginFailure = new AuthException("잠겼습니다", 30);
    create();
    submit("admin", "wrong");
    await(() -> !panel.canSubmit() && panel.message() != null);
    SwingUtilities.invokeAndWait(() -> {
      panel.username().setText("other");
      assertTrue(panel.canSubmit());
    });
  }

  @Test
  void prepareFailureOffersRetry() throws Exception {
    auth.prepareFailure = new DataAccessException("데이터베이스에 연결할 수 없습니다.", null);
    create();
    await(() -> panel.retryVisible());
    SwingUtilities.invokeAndWait(() -> {
      assertFalse(panel.canSubmit());
      assertTrue(panel.message().contains("연결할 수 없습니다"));
      auth.prepareFailure = null;
      panel.retry();
    });
    await(() -> panel.canSubmit());
    assertFalse(panel.retryVisible());
  }
}
