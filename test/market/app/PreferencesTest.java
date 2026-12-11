package market.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.prefs.BackingStoreException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 사용자 설정 저장 테스트. 실제 설정을 건드리지 않도록 테스트 전용 노드를 씁니다. */
class PreferencesTest {
  private java.util.prefs.Preferences node;
  private Preferences prefs;

  @BeforeEach
  void setUp() {
    node = java.util.prefs.Preferences.userRoot().node("market-console-test/" + System.nanoTime());
    prefs = new Preferences(node);
  }

  @AfterEach
  void tearDown() throws BackingStoreException {
    node.removeNode();
  }

  @Test
  void defaults() {
    assertEquals(Preferences.ThemeMode.SYSTEM, prefs.themeMode());
    assertEquals(0x3D6FC4, prefs.seedColor());
    assertFalse(prefs.reduceTransparency());
    assertFalse(prefs.reduceMotion());
  }

  @Test
  void roundTripThroughNewInstance() {
    prefs.setThemeMode(Preferences.ThemeMode.DARK);
    prefs.setSeedColor(0x10B981);
    prefs.setReduceTransparency(true);
    prefs.setReduceMotion(true);
    Preferences again = new Preferences(node);
    assertEquals(Preferences.ThemeMode.DARK, again.themeMode());
    assertEquals(0x10B981, again.seedColor());
    assertTrue(again.reduceTransparency());
    assertTrue(again.reduceMotion());
  }

  @Test
  void seedColorDropsAlpha() {
    prefs.setSeedColor(0xFF10B981);
    assertEquals(0x10B981, prefs.seedColor());
  }

  @Test
  void unknownStoredThemeFallsBackToSystem() {
    node.put("themeMode", "NEON");
    assertEquals(Preferences.ThemeMode.SYSTEM, prefs.themeMode());
  }

  @Test
  void rememberedUsernameRoundTripsAndClears() {
    assertEquals("", prefs.rememberedUsername());
    prefs.setRememberedUsername("  admin  ");
    assertEquals("admin", new Preferences(node).rememberedUsername());
    prefs.setRememberedUsername(" ");
    assertEquals("", new Preferences(node).rememberedUsername());
  }
}
