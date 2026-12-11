package market.ui.components;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.List;
import market.ui.theme.ColorMath;
import market.ui.theme.DynamicPalette;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;
import org.junit.jupiter.api.Test;

/** 배지(Tone) 다섯 개의 글자 대 바탕 대비가 여러 seed 색과 두 테마에서 AA(4.5:1)를 넘는지 검사합니다. */
class ToneContrastTest {

  @Test
  void badgeTextPassesAaForManySeeds() {
    List<Color> seeds =
        List.of(
            Theme.DEFAULT_SEED,
            new Color(0x0EA5E9),
            new Color(0x16A34A),
            new Color(0xDC2626),
            new Color(0xF59E0B),
            new Color(0xDB2777),
            new Color(0x4F46E5));
    for (Color seed : seeds) {
      for (boolean dark : new boolean[] {false, true}) {
        Tokens t = DynamicPalette.from(seed, dark);
        for (Tone tone : Tone.values()) {
          double ratio = ColorMath.contrast(tone.fg(t), tone.bg(t));
          assertTrue(
              ratio >= 4.5,
              tone
                  + " seed "
                  + Integer.toHexString(seed.getRGB())
                  + (dark ? " 다크 " : " 라이트 ")
                  + ratio);
        }
      }
    }
  }

  @Test
  void readableKeepsColorThatAlreadyPasses() {
    Color fg = new Color(0x1F2937);
    assertTrue(Tone.readable(fg, Color.WHITE) == fg);
  }
}
