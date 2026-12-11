package market.ui.pages.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.swing.SwingUtilities;
import market.app.Preferences;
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

  @BeforeEach
  void setUp() throws Exception {
    node = java.util.prefs.Preferences.userRoot().node("market-console-test/" + System.nanoTime());
    prefs = new Preferences(node);
    SwingUtilities.invokeAndWait(() -> page = new SettingsPage(prefs));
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
