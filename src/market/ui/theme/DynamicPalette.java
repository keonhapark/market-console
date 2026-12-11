package market.ui.theme;

import dynamiccolor.DynamicScheme;
import hct.Hct;
import java.awt.Color;
import palettes.TonalPalette;
import scheme.SchemeFidelity;

/**
 * 포인트 색(seed)에서 토큰을 만듭니다. 강조색 계열은 material-color-utilities(Apache 2.0)의 {@link SchemeFidelity}로
 * 계산하고, 배경·글자·상태 색은 시안 A(라이트)와 B(다크)의 값을 그대로 씁니다.
 *
 * <p>SchemeTonalSpot은 채도를 36으로 낮춰 seed가 흐려지므로(예: 인디고 {@code #4F46E5} → {@code #5A5892}), seed의 채도를
 * 유지하는 Fidelity를 씁니다. 라이트와 다크는 같은 seed 팔레트에서 나오므로 색상각이 같습니다.
 */
public final class DynamicPalette {

  /** WCAG AA 본문 대비입니다. */
  private static final double AA = 4.5;

  /** 라이트에서 옅은 강조 배경의 톤입니다(시안 A의 #EEF0FF 근처). */
  private static final int LIGHT_SOFT_TONE = 95;

  /** 다크에서 옅은 강조 배경의 톤과 채도입니다(시안 B의 선택 배경 #1A2230 근처). */
  private static final int DARK_SOFT_TONE = 15;

  private static final double DARK_SOFT_CHROMA = 16;

  /** 다크 강조색과 그 위 글자의 톤입니다. */
  private static final int DARK_ACCENT_TONE = 65;

  private static final int DARK_ON_ACCENT_TONE = 10;

  private static final Color DARK_BG = new Color(0x0B0D12);

  private DynamicPalette() {}

  /**
   * seed와 모드로 토큰 전체를 만듭니다.
   *
   * @param seed 포인트 색
   * @param dark 다크 테마 여부
   * @return 토큰
   */
  public static Tokens from(Color seed, boolean dark) {
    Hct source = Hct.fromInt(seed.getRGB());
    DynamicScheme s = new SchemeFidelity(source, dark, 0.0);
    Color surface = dark ? new Color(0x12151C) : Color.WHITE;
    Color accent;
    Color onAccent;
    if (dark) {
      // 다크의 primary(톤 80)는 채도가 낮아 탁해 보이므로, seed 채도를 유지한 같은 팔레트의 톤 65를 씁니다.
      // 기본 seed에서 #6E9DF5이고 다크 표면 대비는 약 6.8:1입니다.
      accent = rgb(s.primaryPalette.tone(DARK_ACCENT_TONE));
      onAccent = rgb(s.primaryPalette.tone(DARK_ON_ACCENT_TONE));
    } else {
      // seed 자체(primaryContainer)가 흰 표면 위에서 충분히 읽히면 그대로 쓰고, 아니면 대비를 맞춘 primary를 씁니다.
      Color container = rgb(s.getPrimaryContainer());
      if (ColorMath.contrast(container, surface) >= AA) {
        accent = container;
        onAccent = rgb(s.getOnPrimaryContainer());
      } else {
        accent = rgb(s.getPrimary());
        onAccent = rgb(s.getOnPrimary());
      }
    }
    // 시안처럼 라이트는 흰 글자, 다크는 배경색 글자가 충분히 읽히면 그 색을 씁니다.
    Color plain = dark ? DARK_BG : Color.WHITE;
    if (ColorMath.contrast(plain, accent) >= AA) {
      onAccent = plain;
    }
    Color accentSoft =
        dark
            ? rgb(
                TonalPalette.fromHueAndChroma(source.getHue(), DARK_SOFT_CHROMA)
                    .tone(DARK_SOFT_TONE))
            : rgb(s.primaryPalette.tone(LIGHT_SOFT_TONE));
    return dark
        ? darkTokens(accent, onAccent, accentSoft)
        : lightTokens(accent, onAccent, accentSoft);
  }

  /** 시안 A(클린 라이트)의 색입니다. */
  private static Tokens lightTokens(Color accent, Color onAccent, Color accentSoft) {
    return new Tokens(
        new Color(0xF6F7F9),
        Color.WHITE,
        new Color(0xF2F4F7),
        new Color(0xE6E8EC),
        new Color(0x1F2430),
        new Color(0x5B6170),
        accent,
        onAccent,
        accentSoft,
        new Color(0x067647),
        new Color(0xB54708),
        new Color(0xB42318),
        new Color(0xECFDF3),
        new Color(0xFFFAEB),
        new Color(0xFEF3F2),
        8,
        10,
        14,
        4,
        8,
        12,
        16,
        20,
        24,
        32,
        40);
  }

  /** 시안 B(다크 프로)의 색입니다. */
  private static Tokens darkTokens(Color accent, Color onAccent, Color accentSoft) {
    return new Tokens(
        DARK_BG,
        new Color(0x12151C),
        new Color(0x1A1E27),
        new Color(0x1C2029),
        new Color(0xE6E9F0),
        new Color(0x8A93A6),
        accent,
        onAccent,
        accentSoft,
        new Color(0x5EEAD4),
        new Color(0xFDBA74),
        new Color(0xF87171),
        new Color(0x0F1F1C),
        new Color(0x2A1E12),
        new Color(0x2A1416),
        8,
        10,
        14,
        4,
        8,
        12,
        16,
        20,
        24,
        32,
        40);
  }

  private static Color rgb(int argb) {
    return new Color(argb & 0xFFFFFF);
  }
}
