package market.ui.pages.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.prefs.BackingStoreException;
import javax.swing.SwingUtilities;
import market.app.Preferences;
import market.ui.glass.GlassSurface;
import market.ui.motion.Animator;
import market.ui.theme.Theme;
import market.ui.theme.ThemeMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 저장한 설정이 테마와 효과에 적용되는지 확인합니다. */
class UiSettingsTest {
  private java.util.prefs.Preferences node;
  private Preferences prefs;

  @BeforeEach
  void setUp() {
    node = java.util.prefs.Preferences.userRoot().node("market-console-test/" + System.nanoTime());
    prefs = new Preferences(node);
  }

  @AfterEach
  void tearDown() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Animator.reducedMotion(false);
      GlassSurface.setReduceEffects(false);
      Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
    });
    try {
      node.removeNode();
    } catch (BackingStoreException e) {
      throw new IllegalStateException(e);
    }
  }

  @Test
  void defaultSeedMatchesTheme() {
    assertEquals(Theme.DEFAULT_SEED.getRGB() & 0xFFFFFF, prefs.seedColor());
  }

  @Test
  void applyInstallsModeAndEffects() throws Exception {
    prefs.setThemeMode(Preferences.ThemeMode.DARK);
    prefs.setReduceTransparency(true);
    prefs.setReduceMotion(true);
    SwingUtilities.invokeAndWait(() -> UiSettings.apply(prefs));
    assertTrue(Theme.isDark());
    assertTrue(GlassSurface.isReduceEffects());
    assertTrue(Animator.isReducedMotion());
  }

  @Test
  void toggleSwitchesBetweenLightAndDarkAndSaves() throws Exception {
    prefs.setThemeMode(Preferences.ThemeMode.LIGHT);
    SwingUtilities.invokeAndWait(() -> UiSettings.apply(prefs));
    SwingUtilities.invokeAndWait(() -> UiSettings.toggleTheme(prefs));
    assertTrue(Theme.isDark());
    assertEquals(Preferences.ThemeMode.DARK, prefs.themeMode());
    SwingUtilities.invokeAndWait(() -> UiSettings.toggleTheme(prefs));
    assertFalse(Theme.isDark());
    assertEquals(Preferences.ThemeMode.LIGHT, prefs.themeMode());
  }
}
