package market.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hct.Hct;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** 테마 전환, 기본 seed 색, 글꼴과 아이콘 로딩을 검사합니다. */
class ThemeTest {

  private static final Color MOCKUP_ACCENT = new Color(0x3D6FC4);

  @Test
  void switchesModeAndNotifies() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
      assertFalse(Theme.isDark());
      AtomicInteger calls = new AtomicInteger();
      Runnable remove = Theme.addListener(calls::incrementAndGet);
      Theme.install(ThemeMode.DARK, Theme.DEFAULT_SEED);
      assertEquals(1, calls.get());
      assertTrue(Theme.isDark());
      assertEquals(ThemeMode.DARK, Theme.mode());
      remove.run();
      Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
      assertEquals(1, calls.get(), "해제한 리스너는 다시 호출되지 않습니다");
      assertFalse(Theme.isDark());
    });
  }

  @Test
  void defaultSeedMatchesMockup() throws Exception {
    SwingUtilities.invokeAndWait(() -> Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED));
    double de = ColorMath.deltaE(Theme.tokens().accent(), MOCKUP_ACCENT);
    assertTrue(de < 10, "ΔE: " + de);
  }

  @Test
  void lightAndDarkAccentShareHue() {
    Tokens light = DynamicPalette.from(Theme.DEFAULT_SEED, false);
    Tokens dark = DynamicPalette.from(Theme.DEFAULT_SEED, true);
    // 지각 색상각(HCT hue)으로 비교합니다.
    double diff =
        Math.abs(
            Hct.fromInt(light.accent().getRGB()).getHue()
                - Hct.fromInt(dark.accent().getRGB()).getHue());
    diff = Math.min(diff, 360 - diff);
    assertTrue(diff <= 15, "색상각 차이: " + diff);
    assertTrue(ColorMath.contrast(light.accent(), light.bg()) >= 4.5);
    assertTrue(ColorMath.contrast(dark.accent(), dark.bg()) >= 4.5);
  }

  @Test
  void accentFlowsIntoFlatLaf() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
      Color focus = UIManager.getColor("Component.accentColor");
      assertNotNull(focus);
      assertEquals(Theme.tokens().accent().getRGB(), focus.getRGB());
      assertEquals(Theme.tokens().radiusMd(), UIManager.getInt("ScrollPane.arc"));
    });
  }

  @Test
  void fontsLoadKoreanAndTabularDigits() {
    Font f = Fonts.regular(14);
    assertEquals(14f, f.getSize2D());
    assertTrue(f.canDisplayUpTo("마켓 콘솔 ₩12,000 · ← →") < 0, "한글과 기호를 그릴 수 있어야 합니다");
    Font n = Fonts.numeric(14);
    BufferedImage img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    var fm = img.createGraphics().getFontMetrics(n);
    assertEquals(fm.charWidth('1'), fm.charWidth('8'), "숫자 폭이 같아야 합니다");
    assertTrue(Fonts.bold(14).canDisplay('한'));
    assertTrue(Fonts.semibold(14).canDisplay('한'));
  }

  @Test
  void fallbackCoversCharsOutsideSubset() throws Exception {
    // 굵기마다 자기 글꼴을 유지합니다(합성 글꼴을 찾다가 Regular로 바뀌지 않음).
    assertEquals("MarketSans Regular", Fonts.regular(13).getFontName());
    assertEquals("MarketSans SemiBold", Fonts.semibold(13).getFontName());
    assertEquals("MarketSans Bold", Fonts.bold(13).getFontName());
    // 맥 JDK는 직접 읽은 글꼴에 대체 글꼴을 붙이지 못합니다(Fonts 설명 참고). 윈도우·리눅스에서만 확인합니다.
    Assumptions.assumeFalse(
        System.getProperty("os.name", "").startsWith("Mac"), "맥 JDK는 합성 글꼴을 지원하지 않습니다");
    Font system = new Font(Font.DIALOG, Font.PLAIN, 13);
    SwingUtilities.invokeAndWait(() -> Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED));
    Font defaultFont = javax.swing.UIManager.getFont("defaultFont");
    // 2,350자 밖 한글(고객 이름), 유로, 한자: 시스템이 그릴 수 있는 글자는 앱 글꼴로도 그려야 합니다.
    for (char ch : "똠햏뷁쌰€中".toCharArray()) {
      if (!system.canDisplay(ch)) {
        continue; // 이 기기에 그 글자를 가진 글꼴이 없음
      }
      for (Font f :
          new Font[] {Fonts.regular(13), Fonts.semibold(20), Fonts.bold(28), defaultFont}) {
        assertTrue(f.canDisplay(ch), f.getFontName() + "이(가) '" + ch + "'를 그려야 합니다");
      }
    }
  }

  @Test
  void iconsRenderInGivenColor() {
    Icon icon = Icons.get("package", 24, Color.RED);
    assertEquals(24, icon.getIconWidth());
    BufferedImage img = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
    var g = img.createGraphics();
    icon.paintIcon(null, g, 0, 0);
    g.dispose();
    boolean red = false;
    for (int y = 0; y < 24 && !red; y++) {
      for (int x = 0; x < 24 && !red; x++) {
        Color c = new Color(img.getRGB(x, y), true);
        red = c.getAlpha() > 200 && c.getRed() > 200 && c.getGreen() < 50;
      }
    }
    assertTrue(red, "아이콘이 지정한 색으로 그려져야 합니다");
    assertThrows(IllegalArgumentException.class, () -> Icons.get("no-such-icon", 16));
  }
}
