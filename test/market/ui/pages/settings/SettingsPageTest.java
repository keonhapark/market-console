package market.ui.pages.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import market.app.Preferences;
import market.domain.Admin;
import market.service.AuthService;
import market.ui.components.FormDialog;
import market.ui.glass.GlassSurface;
import market.ui.motion.Animator;
import market.ui.shell.NavGroup;
import market.ui.theme.Theme;
import market.ui.theme.ThemeMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 설정 화면 조작이 저장되고 바로 적용되는지 확인합니다. */
class SettingsPageTest {
  private java.util.prefs.Preferences node;
  private Preferences prefs;
  private SettingsPage page;
  private final List<String> changed = new CopyOnWriteArrayList<>();
  private final AtomicInteger reseeded = new AtomicInteger();

  private final AuthService auth =
      new AuthService() {
        @Override
        public Admin login(String username, char[] password) {
          throw new UnsupportedOperationException();
        }

        @Override
        public void createAdmin(String username, char[] password) {
          throw new UnsupportedOperationException();
        }

        @Override
        public void changePassword(String username, char[] current, char[] next) {
          changed.add(username + ":" + new String(current) + ":" + new String(next));
        }

        @Override
        public void ensureDefaultAdmin() {
          throw new UnsupportedOperationException();
        }
      };

  private static void await(BooleanSupplier condition) throws Exception {
    long deadline = System.nanoTime() + 5_000_000_000L;
    while (System.nanoTime() < deadline) {
      AtomicBoolean ok = new AtomicBoolean();
      SwingUtilities.invokeAndWait(() -> ok.set(condition.getAsBoolean()));
      if (ok.get()) {
        return;
      }
      Thread.sleep(20);
    }
    fail("조건이 5초 안에 참이 되지 않았습니다");
  }

  private static void type(FormDialog<Void> form, String name, String value) {
    ((JTextField) form.field(name).orElseThrow().input()).setText(value);
  }

  @Test
  void passwordFormSendsValues() throws Exception {
    AtomicReference<FormDialog<Void>> form = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      form.set(page.passwordForm());
      type(form.get(), "username", "admin");
      type(form.get(), "current", "old-pass-1");
      type(form.get(), "password", "new-pass-2");
      type(form.get(), "confirm", "new-pass-2");
      form.get().submit();
    });
    await(() -> form.get().wasSaved());
    assertEquals(List.of("admin:old-pass-1:new-pass-2"), changed);
  }

  @Test
  void passwordFormRejectsMismatch() throws Exception {
    AtomicReference<FormDialog<Void>> form = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      form.set(page.passwordForm());
      type(form.get(), "username", "admin");
      type(form.get(), "current", "old-pass-1");
      type(form.get(), "password", "new-pass-2");
      type(form.get(), "confirm", "different-3");
      form.get().submit();
    });
    await(() -> form.get().field("confirm").orElseThrow().error() != null);
    assertTrue(changed.isEmpty());
  }

  @Test
  void reseedRunsOffEdtAndReenablesButton() throws Exception {
    SwingUtilities.invokeAndWait(() -> page.runReseed());
    await(() -> page.reseedButton().isEnabled());
    assertEquals(1, reseeded.get());
  }

  @BeforeEach
  void setUp() throws Exception {
    node = java.util.prefs.Preferences.userRoot().node("market-console-test/" + System.nanoTime());
    prefs = new Preferences(node);
    SwingUtilities.invokeAndWait(() ->
        page =
            new SettingsPage(
                prefs,
                auth,
                () -> {
                  assertFalse(SwingUtilities.isEventDispatchThread());
                  reseeded.incrementAndGet();
                }));
  }

  @AfterEach
  void tearDown() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      page.onHide();
      Animator.reducedMotion(false);
      GlassSurface.setReduceEffects(false);
      Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
    });
    node.removeNode();
  }

  @Test
  void identity() {
    assertEquals("settings", page.id());
    assertEquals("설정", page.title());
    assertEquals(NavGroup.SYSTEM, page.group());
  }

  @Test
  void themeColorAndEffectsApplyImmediately() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      page.chooseMode(Preferences.ThemeMode.DARK);
      assertTrue(Theme.isDark());
      page.chooseColor(0x10B981);
      page.reduceGlass().doClick();
      page.reduceMotion().doClick();
    });
    assertEquals(Preferences.ThemeMode.DARK, prefs.themeMode());
    assertEquals(0x10B981, prefs.seedColor());
    assertTrue(prefs.reduceTransparency());
    assertTrue(prefs.reduceMotion());
    assertTrue(GlassSurface.isReduceEffects());
    assertTrue(Animator.isReducedMotion());
  }

  @Test
  void onShowReflectsChangesMadeElsewhere() throws Exception {
    prefs.setThemeMode(Preferences.ThemeMode.DARK);
    SwingUtilities.invokeAndWait(() -> page.onShow());
    assertEquals(1, page.modeControl().selectedIndex());
  }
}
