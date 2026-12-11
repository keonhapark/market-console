package market.app;

import java.util.Locale;

/** 사용자 설정(테마 모드, 포인트 색, 유리 효과 줄이기, 모션 줄이기)을 java.util.prefs에 저장합니다. DB에는 두지 않습니다. */
public final class Preferences {
  /** 테마 모드입니다. */
  public enum ThemeMode {
    /** 라이트. */
    LIGHT,
    /** 다크. */
    DARK,
    /** 운영체제 설정을 따릅니다. */
    SYSTEM
  }

  /** 기본 포인트 색입니다. 테마의 기본 seed(부드러운 파랑 #3D6FC4)와 같습니다. */
  public static final int DEFAULT_SEED_COLOR = 0x3D6FC4;

  private static final String NODE = "market-console";
  private static final String THEME_MODE = "themeMode";
  private static final String SEED_COLOR = "seedColor";
  private static final String REDUCE_TRANSPARENCY = "reduceTransparency";
  private static final String REDUCE_MOTION = "reduceMotion";
  private static final String REMEMBERED_USERNAME = "rememberedUsername";
  private static final int RGB_MASK = 0xFFFFFF;

  private final java.util.prefs.Preferences node;

  /** 현재 사용자의 기본 설정 노드를 씁니다. */
  public Preferences() {
    this(java.util.prefs.Preferences.userRoot().node(NODE));
  }

  /**
   * 지정한 설정 노드를 씁니다. 테스트에서 실제 설정을 건드리지 않으려고 씁니다.
   *
   * @param node 설정 노드
   */
  public Preferences(java.util.prefs.Preferences node) {
    this.node = node;
  }

  /**
   * 테마 모드를 돌려줍니다. 저장된 값이 없거나 알 수 없는 값이면 SYSTEM입니다.
   *
   * @return 테마 모드
   */
  public ThemeMode themeMode() {
    String v = node.get(THEME_MODE, ThemeMode.SYSTEM.name());
    for (ThemeMode m : ThemeMode.values()) {
      if (m.name().equals(v.toUpperCase(Locale.ROOT))) {
        return m;
      }
    }
    // 이전 판이나 손으로 고친 값이 남아 있어도 앱이 뜨도록 기본값으로 둡니다.
    return ThemeMode.SYSTEM;
  }

  /**
   * 테마 모드를 저장합니다.
   *
   * @param mode 테마 모드
   */
  public void setThemeMode(ThemeMode mode) {
    node.put(THEME_MODE, mode.name());
  }

  /**
   * 포인트 색(0xRRGGBB)을 돌려줍니다.
   *
   * @return RGB 값
   */
  public int seedColor() {
    return node.getInt(SEED_COLOR, DEFAULT_SEED_COLOR) & RGB_MASK;
  }

  /**
   * 포인트 색을 저장합니다. 알파 값은 버립니다.
   *
   * @param rgb RGB 값
   */
  public void setSeedColor(int rgb) {
    node.putInt(SEED_COLOR, rgb & RGB_MASK);
  }

  /**
   * 유리 효과 줄이기 여부를 돌려줍니다.
   *
   * @return 줄이면 true
   */
  public boolean reduceTransparency() {
    return node.getBoolean(REDUCE_TRANSPARENCY, false);
  }

  /**
   * 유리 효과 줄이기 여부를 저장합니다.
   *
   * @param on 줄이면 true
   */
  public void setReduceTransparency(boolean on) {
    node.putBoolean(REDUCE_TRANSPARENCY, on);
  }

  /**
   * 모션 줄이기 여부를 돌려줍니다.
   *
   * @return 줄이면 true
   */
  public boolean reduceMotion() {
    return node.getBoolean(REDUCE_MOTION, false);
  }

  /**
   * 모션 줄이기 여부를 저장합니다.
   *
   * @param on 줄이면 true
   */
  public void setReduceMotion(boolean on) {
    node.putBoolean(REDUCE_MOTION, on);
  }

  /**
   * 기억해 둔 로그인 아이디를 돌려줍니다. 저장된 값이 없으면 빈 문자열입니다.
   *
   * @return 저장된 아이디
   */
  public String rememberedUsername() {
    return node.get(REMEMBERED_USERNAME, "");
  }

  /**
   * 로그인 아이디를 저장하거나 지웁니다. null이나 공백이면 저장된 아이디를 지웁니다.
   *
   * @param username 저장할 아이디
   */
  public void setRememberedUsername(String username) {
    if (username == null || username.isBlank()) {
      node.remove(REMEMBERED_USERNAME);
    } else {
      node.put(REMEMBERED_USERNAME, username.strip());
    }
  }
}
