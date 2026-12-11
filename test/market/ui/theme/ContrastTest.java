package market.ui.theme;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 라이트/다크 토큰과 임의 seed의 강조색이 WCAG AA(4.5:1)를 넘는지 검사합니다. */
class ContrastTest {

  private static final double AA = 4.5;

  @Test
  void textPassesAA() {
    for (boolean dark : new boolean[] {false, true}) {
      Tokens t = DynamicPalette.from(dark ? Theme.DEFAULT_DARK_SEED : Theme.DEFAULT_SEED, dark);
      for (Color fg : List.of(t.text(), t.textMuted())) {
        for (Color bg : List.of(t.bg(), t.surface())) {
          check(fg, bg, (dark ? "다크" : "라이트") + " 텍스트");
        }
      }
    }
    List<Color> seeds =
        List.of(
            new Color(0x0EA5E9),
            new Color(0x16A34A),
            new Color(0xDC2626),
            new Color(0xF59E0B),
            new Color(0xDB2777));
    for (Color seed : seeds) {
      for (boolean dark : new boolean[] {false, true}) {
        Tokens t = DynamicPalette.from(seed, dark);
        check(t.onAccent(), t.accent(), "seed " + Integer.toHexString(seed.getRGB()));
      }
    }
  }

  private static void check(Color fg, Color bg, String what) {
    double ratio = ColorMath.contrast(fg, bg);
    assertTrue(ratio >= AA, what + " 대비 " + ratio);
  }
}
