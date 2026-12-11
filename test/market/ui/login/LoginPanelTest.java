package market.ui.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Color;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import market.Main;
import market.app.Preferences;
import market.domain.Admin;
import market.error.AuthException;
import market.error.ConflictException;
import market.error.DataAccessException;
import market.error.ValidationException;
import market.service.AuthService;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.theme.ColorMath;
import market.ui.theme.DynamicPalette;
import market.ui.theme.Theme;
import market.ui.theme.ThemeMode;
import market.ui.theme.Tokens;
import org.junit.jupiter.api.Test;

/** 로그인 화면 로직 테스트. 서비스는 가짜를 씁니다. */
class LoginPanelTest {

  /** 동작을 필드로 바꿔 끼우는 가짜 인증 서비스입니다. */
  private static final class FakeAuth implements AuthService {
    volatile RuntimeException loginFailure;
    volatile RuntimeException createFailure;
    volatile RuntimeException prepareFailure;
    volatile boolean preparedOnEdt;
    volatile boolean createOnEdt;
    volatile int prepared;
    volatile String createdUsername;
    volatile String createdPassword;
    volatile String loggedInUsername;
    volatile String loggedInPassword;

    @Override
    public Admin login(String username, char[] password) {
      loggedInUsername = username;
      loggedInPassword = new String(password);
      Arrays.fill(password, '\0');
      if (loginFailure != null) {
        throw loginFailure;
      }
      return new Admin(3, username, new byte[] {1}, new byte[] {2});
    }

    @Override
    public void createAdmin(String username, char[] password) {
      createOnEdt = SwingUtilities.isEventDispatchThread();
      createdUsername = username;
      createdPassword = new String(password);
      Arrays.fill(password, '\0');
      if (createFailure != null) {
        throw createFailure;
      }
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

  @Test
  void switchesBetweenLoginAndSignupMode() throws Exception {
    create();
    await(() -> panel.canSubmit());
    SwingUtilities.invokeAndWait(() -> {
      assertFalse(panel.isSignupMode());
      assertEquals("로그인", panel.titleText());
      assertEquals("처음이면 '계정 만들기'로 관리자 계정을 만들어 주세요", panel.hintText());
      assertTrue(panel.hintVisible());
      assertEquals("로그인", panel.primaryButton().getText());
      assertEquals("계정 만들기", panel.switchModeButton().getText());
      assertEquals(ButtonKind.GHOST, ((Button) panel.switchModeButton()).kind());
      assertFalse(panel.confirmVisible());

      panel.switchModeButton().doClick();
      assertTrue(panel.isSignupMode());
      assertEquals("관리자 계정 만들기", panel.titleText());
      assertFalse(panel.hintVisible());
      assertEquals("계정 만들기", panel.primaryButton().getText());
      assertEquals("로그인으로 돌아가기", panel.switchModeButton().getText());
      assertTrue(panel.confirmVisible());

      panel.switchModeButton().doClick();
      assertFalse(panel.isSignupMode());
      assertEquals("로그인", panel.titleText());
      assertTrue(panel.hintVisible());
    });
  }

  @Test
  void signupPasswordMismatchShowsMessageWithoutCallingService() throws Exception {
    create();
    await(() -> panel.canSubmit());
    SwingUtilities.invokeAndWait(() -> {
      panel.switchModeButton().doClick();
      panel.username().setText("newadmin");
      panel.password().setText("secret123");
      panel.confirmPassword().setText("different1");
      panel.submit();

      assertEquals("비밀번호가 서로 다릅니다", panel.message());
      assertNull(auth.createdUsername);
      assertEquals(0, panel.password().getPassword().length);
      assertEquals(0, panel.confirmPassword().getPassword().length);
      assertTrue(panel.canSubmit());
      assertNull(session.get());
    });
  }

  @Test
  void signupSuccessCallsCreateAdminOffEdtAndLogsIn() throws Exception {
    create();
    await(() -> panel.canSubmit());
    SwingUtilities.invokeAndWait(() -> {
      panel.switchModeButton().doClick();
      panel.username().setText("newadmin");
      panel.password().setText("secret123");
      panel.confirmPassword().setText("secret123");
      panel.submit();
    });
    await(() -> session.get() != null);
    assertFalse(auth.createOnEdt);
    assertEquals("newadmin", auth.createdUsername);
    assertEquals("secret123", auth.createdPassword);
    assertEquals("newadmin", auth.loggedInUsername);
    assertEquals("secret123", auth.loggedInPassword);
    assertEquals(new Session(3, "newadmin"), session.get());
    assertEquals(0, panel.password().getPassword().length);
    assertEquals(0, panel.confirmPassword().getPassword().length);
  }

  @Test
  void signupShowsConflictAndValidationErrorsFromService() throws Exception {
    create();
    await(() -> panel.canSubmit());
    auth.createFailure = new ConflictException("이미 있는 아이디입니다: admin");
    SwingUtilities.invokeAndWait(() -> {
      panel.switchModeButton().doClick();
      panel.username().setText("admin");
      panel.password().setText("secret123");
      panel.confirmPassword().setText("secret123");
      panel.submit();
    });
    await(() -> panel.message() != null);
    assertEquals("이미 있는 아이디입니다: admin", panel.message());
    assertNull(session.get());

    auth.createFailure = new ValidationException("password", "비밀번호는 8자 이상 128자 이하로 입력해 주세요");
    SwingUtilities.invokeAndWait(() -> {
      panel.username().setText("newadmin");
      panel.password().setText("short");
      panel.confirmPassword().setText("short");
      panel.submit();
    });
    await(() -> "비밀번호는 8자 이상 128자 이하로 입력해 주세요".equals(panel.message()));
    assertNull(session.get());
  }

  @Test
  void configuresFieldIconsPlaceholdersRevealAndCapsLock() throws Exception {
    SwingUtilities.invokeAndWait(() -> Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED));
    create();
    await(() -> panel.canSubmit());
    SwingUtilities.invokeAndWait(() -> {
      assertEquals(
          "아이디를 입력하세요", panel.username().getClientProperty(FlatClientProperties.PLACEHOLDER_TEXT));
      assertEquals(
          "비밀번호를 입력하세요", panel.password().getClientProperty(FlatClientProperties.PLACEHOLDER_TEXT));
      assertEquals(
          "비밀번호를 한 번 더 입력하세요",
          panel.confirmPassword().getClientProperty(FlatClientProperties.PLACEHOLDER_TEXT));
      assertTrue(
          panel.username().getClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON) != null);
      assertTrue(
          panel.password().getClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON) != null);
      assertTrue(
          panel.confirmPassword().getClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON)
              != null);
      String userStyle = (String) panel.username().getClientProperty(FlatClientProperties.STYLE);
      String pwStyle = (String) panel.password().getClientProperty(FlatClientProperties.STYLE);
      String confirmStyle =
          (String) panel.confirmPassword().getClientProperty(FlatClientProperties.STYLE);
      assertTrue(userStyle.contains("arc:10"));
      assertTrue(userStyle.contains("focusColor:"));
      assertTrue(pwStyle.contains("showRevealButton: true"));
      assertTrue(pwStyle.contains("showCapsLock: true"));
      assertTrue(pwStyle.contains("arc:10"));
      assertTrue(confirmStyle.contains("showRevealButton: true"));
      assertTrue(confirmStyle.contains("showCapsLock: true"));
      int userHeight = panel.username().getPreferredSize().height;
      int pwHeight = panel.password().getPreferredSize().height;
      assertTrue(userHeight >= 40 && userHeight <= 48, "username height: " + userHeight);
      assertTrue(pwHeight >= 40 && pwHeight <= 48, "password height: " + pwHeight);
      assertEquals("v" + Main.VERSION, panel.versionText());
    });
  }

  @Test
  void hidesBrandWhenWindowIsNarrow() throws Exception {
    create();
    await(() -> panel.canSubmit());
    SwingUtilities.invokeAndWait(() -> {
      panel.setSize(880, 560);
      panel.doLayout();
      assertTrue(panel.brandVisible());

      panel.setSize(500, 560);
      panel.doLayout();
      assertFalse(panel.brandVisible());
    });
  }

  @Test
  void remembersAndClearsUsernameInPreferences() throws Exception {
    java.util.prefs.Preferences node =
        java.util.prefs.Preferences.userRoot()
            .node("market-console-login-test/" + System.nanoTime());
    try {
      Preferences prefs = new Preferences(node);
      SwingUtilities.invokeAndWait(() -> panel = new LoginPanel(auth, prefs, session::set));
      await(() -> panel.canSubmit());
      SwingUtilities.invokeAndWait(() -> {
        panel.rememberMe().setSelected(true);
        panel.username().setText("manager1");
        panel.password().setText("secret123");
        panel.submit();
      });
      await(() -> session.get() != null);
      assertEquals("manager1", prefs.rememberedUsername());

      session.set(null);
      SwingUtilities.invokeAndWait(() -> panel = new LoginPanel(auth, prefs, session::set));
      await(() -> panel.canSubmit());
      SwingUtilities.invokeAndWait(() -> {
        assertEquals("manager1", panel.username().getText());
        assertTrue(panel.rememberMe().isSelected());
        panel.rememberMe().setSelected(false);
        panel.password().setText("secret123");
        panel.submit();
      });
      await(() -> session.get() != null);
      assertEquals("", prefs.rememberedUsername());
    } finally {
      node.removeNode();
    }
  }

  @Test
  void brandPaletteMaintainsAaContrastInLightAndDarkThemes() {
    int[] seeds = {
      Preferences.DEFAULT_SEED_COLOR, 0x4F46E5, 0x0F9D8A, 0x10B981, 0xD97706, 0xDB2777
    };
    for (int rgb : seeds) {
      Color seed = new Color(rgb);
      for (boolean dark : new boolean[] {false, true}) {
        Tokens tokens = DynamicPalette.from(seed, dark);
        LoginPanel.BrandPalette bp = LoginPanel.brandPalette(tokens, dark);
        assertTrue(ColorMath.contrast(bp.titleFg(), bp.gradStart()) >= 4.5);
        assertTrue(ColorMath.contrast(bp.titleFg(), bp.gradEnd()) >= 4.5);
        assertTrue(ColorMath.contrast(bp.subtitleFg(), bp.gradStart()) >= 4.5);
        assertTrue(ColorMath.contrast(bp.subtitleFg(), bp.gradEnd()) >= 4.5);
      }
    }
  }
}
