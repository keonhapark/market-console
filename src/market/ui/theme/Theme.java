package market.ui.theme;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.extras.FlatAnimatedLafChange;
import java.awt.Color;
import java.awt.Window;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;

/** 앱 테마의 진입점입니다. FlatLaf 설정, 토큰 계산, 열린 창 갱신, 변경 알림을 맡습니다. {@link #install}은 EDT에서 호출합니다. */
public final class Theme {

  /** 기본 포인트 색(인디고)입니다. 시안 A의 강조색과 같습니다. */
  public static final Color DEFAULT_SEED = new Color(0x4F46E5);

  /**
   * 기본 seed일 때 다크 테마에 쓰는 seed(청록)입니다. 시안 B의 강조색과 같습니다. 사용자가 seed를 직접 고르면 그 seed 하나로 라이트와 다크를 모두
   * 만듭니다.
   */
  public static final Color DEFAULT_DARK_SEED = new Color(0x5EEAD4);

  /** 기본 본문 글자 크기(px)입니다. */
  private static final float BASE_FONT_SIZE = 13f;

  private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
  private static volatile Tokens tokens = DynamicPalette.from(DEFAULT_SEED, false);
  private static volatile ThemeMode mode = ThemeMode.LIGHT;
  private static volatile boolean dark;
  private static boolean sourceRegistered;

  private Theme() {}

  /**
   * 테마를 적용합니다. 토큰을 다시 계산하고 FlatLaf를 설정한 뒤, 열린 창이 있으면 색 전환 애니메이션과 함께 갱신하고 리스너를 한 번씩 호출합니다.
   *
   * @param newMode 라이트, 다크, 시스템
   * @param seed 포인트 색
   */
  public static void install(ThemeMode newMode, Color seed) {
    boolean newDark =
        switch (newMode) {
          case LIGHT -> false;
          case DARK -> true;
          case SYSTEM -> systemPrefersDark();
        };
    Tokens t = DynamicPalette.from(seedFor(seed, newDark), newDark);
    boolean animate = anyWindowShowing();
    if (animate) {
      // 현재 화면을 찍어 두고 새 테마 위로 서서히 사라지게 합니다.
      FlatAnimatedLafChange.showSnapshot();
    }
    if (!sourceRegistered) {
      FlatLaf.registerCustomDefaultsSource("theme");
      sourceRegistered = true;
    }
    FlatLaf.setGlobalExtraDefaults(extraDefaults(t));
    UIManager.put("defaultFont", new FontUIResource(Fonts.regular(BASE_FONT_SIZE)));
    FlatLaf.setup(newDark ? new FlatDarkLaf() : new FlatLightLaf());
    tokens = t;
    mode = newMode;
    dark = newDark;
    if (animate) {
      FlatLaf.updateUI();
      FlatAnimatedLafChange.hideSnapshotWithAnimation();
    }
    for (Runnable r : LISTENERS) {
      r.run();
    }
  }

  /** 현재 토큰입니다. install 전에는 기본 seed의 라이트 토큰입니다. */
  public static Tokens tokens() {
    return tokens;
  }

  /**
   * 테마가 바뀔 때마다 EDT에서 호출될 리스너를 등록합니다.
   *
   * @return 실행하면 등록을 해제하는 Runnable
   */
  public static Runnable addListener(Runnable r) {
    LISTENERS.add(r);
    return () -> LISTENERS.remove(r);
  }

  /** 마지막으로 적용한 모드입니다. */
  public static ThemeMode mode() {
    return mode;
  }

  /** 지금 다크 테마이면 true입니다(SYSTEM이면 실제로 고른 쪽). */
  public static boolean isDark() {
    return dark;
  }

  /** 기본 seed이면 테마별 기본 seed를, 아니면 받은 seed를 돌려줍니다. */
  private static Color seedFor(Color seed, boolean dark) {
    return dark && DEFAULT_SEED.equals(seed) ? DEFAULT_DARK_SEED : seed;
  }

  /** 토큰을 FlatLaf 변수와 키로 옮깁니다. */
  private static Map<String, String> extraDefaults(Tokens t) {
    Map<String, String> m = new HashMap<>();
    m.put("@accentColor", ColorMath.hex(t.accent()));
    m.put("@background", ColorMath.hex(t.bg()));
    m.put("@foreground", ColorMath.hex(t.text()));
    m.put("@selectionBackground", ColorMath.hex(t.accentSoft()));
    m.put("@selectionForeground", ColorMath.hex(t.text()));
    m.put("@selectionInactiveBackground", ColorMath.hex(t.surfaceAlt()));
    m.put("@disabledForeground", ColorMath.hex(t.textMuted()));
    m.put("Panel.background", ColorMath.hex(t.bg()));
    m.put("TextComponent.background", ColorMath.hex(t.surface()));
    m.put("TextField.background", ColorMath.hex(t.surface()));
    m.put("Table.background", ColorMath.hex(t.surface()));
    m.put("List.background", ColorMath.hex(t.surface()));
    m.put("Button.background", ColorMath.hex(t.surface()));
    m.put("Button.default.background", ColorMath.hex(t.accent()));
    m.put("Button.default.foreground", ColorMath.hex(t.onAccent()));
    m.put("Label.disabledForeground", ColorMath.hex(t.textMuted()));
    return m;
  }

  private static boolean anyWindowShowing() {
    for (Window w : Window.getWindows()) {
      if (w.isShowing()) {
        return true;
      }
    }
    return false;
  }

  /** 운영체제가 다크 모드인지 확인합니다. 확인할 수 없으면 라이트로 봅니다. */
  private static boolean systemPrefersDark() {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    if (os.contains("mac")) {
      return run("defaults", "read", "-g", "AppleInterfaceStyle").contains("Dark");
    }
    if (os.contains("win")) {
      String out =
          run(
              "reg",
              "query",
              "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
              "/v",
              "AppsUseLightTheme");
      return out.contains("0x0");
    }
    return false;
  }

  private static String run(String... cmd) {
    try {
      Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
      try (InputStream in = p.getInputStream()) {
        if (!p.waitFor(1, TimeUnit.SECONDS)) {
          p.destroyForcibly();
          return "";
        }
        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
    } catch (IOException e) {
      return "";
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return "";
    }
  }
}
