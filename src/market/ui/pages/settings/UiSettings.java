package market.ui.pages.settings;

import java.awt.Color;
import market.app.Preferences;
import market.ui.glass.GlassSurface;
import market.ui.motion.Animator;
import market.ui.theme.Theme;
import market.ui.theme.ThemeMode;

/** 저장한 사용자 설정을 화면에 적용합니다. 앱 시작과 설정 변경 때 EDT에서 부릅니다. */
public final class UiSettings {
  private UiSettings() {}

  /**
   * 테마 모드, 포인트 색, 유리 효과 줄이기, 모션 줄이기를 적용합니다.
   *
   * @param prefs 사용자 설정
   */
  public static void apply(Preferences prefs) {
    applyEffects(prefs);
    Theme.install(ThemeMode.valueOf(prefs.themeMode().name()), new Color(prefs.seedColor(), false));
  }

  /** 유리·모션 설정만 적용합니다. 테마를 다시 설치하지 않습니다. */
  static void applyEffects(Preferences prefs) {
    GlassSurface.setReduceEffects(prefs.reduceTransparency());
    Animator.reducedMotion(prefs.reduceMotion());
  }

  /**
   * 라이트와 다크를 바꾸고 저장합니다. 시스템 설정을 따르던 중이면 지금 보이는 모드의 반대로 바꿉니다.
   *
   * @param prefs 사용자 설정
   */
  public static void toggleTheme(Preferences prefs) {
    prefs.setThemeMode(Theme.isDark() ? Preferences.ThemeMode.LIGHT : Preferences.ThemeMode.DARK);
    apply(prefs);
  }
}
