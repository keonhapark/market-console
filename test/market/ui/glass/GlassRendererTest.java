package market.ui.glass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

/** 유리 렌더러의 블러, 굴절, 캐시, 줄인 효과, 속도를 검사합니다. */
class GlassRendererTest {

  private static final Rectangle AREA = new Rectangle(40, 30, 200, 120);
  private static final RoundRectangle2D SHAPE = new RoundRectangle2D.Double(0, 0, 200, 120, 40, 40);

  /** 4px 칸의 흑백 체커보드입니다. */
  private static final Backdrop CHECKER =
      (g, area) -> {
        for (int y = area.y - area.y % 4; y < area.y + area.height; y += 4) {
          for (int x = area.x - area.x % 4; x < area.x + area.width; x += 4) {
            g.setColor(((x + y) / 4) % 2 == 0 ? Color.BLACK : Color.WHITE);
            g.fillRect(x, y, 4, 4);
          }
        }
      };

  /** 10px 폭의 세로 줄무늬(빨강·파랑)입니다. */
  private static final Backdrop STRIPES =
      (g, area) -> {
        for (int x = area.x - area.x % 10; x < area.x + area.width; x += 10) {
          g.setColor((x / 10) % 2 == 0 ? Color.RED : Color.BLUE);
          g.fillRect(x, area.y, 10, area.height);
        }
      };

  @Test
  void interiorIsBlurredBackdrop() {
    BufferedImage out = new GlassRenderer().render(CHECKER, AREA, SHAPE, 1, GlassStyle.PANEL);
    BufferedImage src = new BufferedImage(AREA.width, AREA.height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = src.createGraphics();
    g.translate(-AREA.x, -AREA.y);
    CHECKER.paintBackdrop(g, AREA);
    g.dispose();
    int cx = AREA.width / 2;
    int cy = AREA.height / 2;
    double blurred = variance(out, cx, cy);
    double original = variance(src, cx, cy);
    assertTrue(blurred < original / 4, "블러 분산 " + blurred + ", 원본 분산 " + original);
  }

  @Test
  void edgeIsDisplaced() {
    GlassStyle sharp = new GlassStyle(1, 22, 0.10, null, false);
    GlassStyle flat = new GlassStyle(1, 0, 0, null, false);
    BufferedImage bent = new GlassRenderer().render(STRIPES, AREA, SHAPE, 1, sharp);
    BufferedImage straight = new GlassRenderer().render(STRIPES, AREA, SHAPE, 1, flat);
    int y = AREA.height / 2;
    // 왼쪽 가장자리 근처 열: 굴절이 있으면 같은 위치의 원래 색과 달라집니다.
    int differing = 0;
    for (int x = 1; x < 20; x++) {
      if (bent.getRGB(x, y) != straight.getRGB(x, y)) {
        differing++;
      }
    }
    assertTrue(differing >= 5, "달라진 픽셀 수: " + differing);
    // 가운데는 굴절하지 않습니다.
    int cx = AREA.width / 2;
    assertTrue(bent.getRGB(cx, y) == straight.getRGB(cx, y));
  }

  @Test
  void cachedWhenClean() {
    GlassRenderer r = new GlassRenderer();
    BufferedImage first = r.render(CHECKER, AREA, SHAPE, 1, GlassStyle.BAR);
    BufferedImage second = r.render(CHECKER, AREA, SHAPE, 1, GlassStyle.BAR);
    assertSame(first, second);
    assertEquals(1, r.renderCount(), "dirty가 아니면 다시 그리지 않습니다");
    r.invalidate();
    BufferedImage third = r.render(CHECKER, AREA, SHAPE, 1, GlassStyle.BAR);
    assertEquals(2, r.renderCount());
    assertArrayEquals(
        pixels(first.getSubimage(0, 0, 10, 10)), pixels(third.getSubimage(0, 0, 10, 10)));
    r.render(CHECKER, new Rectangle(41, 30, 200, 120), SHAPE, 1, GlassStyle.BAR);
    assertEquals(3, r.renderCount(), "영역이 바뀌면 다시 그립니다");
  }

  @Test
  void reducedSkipsRefraction() {
    GlassStyle sameBlurNoRefraction =
        new GlassStyle(GlassStyle.REDUCED.blurRadius(), 0, 0, null, false);
    BufferedImage reduced = new GlassRenderer().render(STRIPES, AREA, SHAPE, 1, GlassStyle.REDUCED);
    BufferedImage blurOnly =
        new GlassRenderer().render(STRIPES, AREA, SHAPE, 1, sameBlurNoRefraction);
    assertArrayEquals(pixels(blurOnly), pixels(reduced));
  }

  @Test
  void renderUnder4msAt1x() {
    Rectangle area = new Rectangle(0, 0, 400, 60);
    RoundRectangle2D shape = new RoundRectangle2D.Double(0, 0, 400, 60, 30, 30);
    GlassRenderer r = new GlassRenderer();
    for (int i = 0; i < 20; i++) {
      r.invalidate();
      r.render(STRIPES, area, shape, 1, GlassStyle.BAR);
    }
    int runs = 50;
    long start = System.nanoTime();
    for (int i = 0; i < runs; i++) {
      r.invalidate();
      r.render(STRIPES, area, shape, 1, GlassStyle.BAR);
    }
    double avgMs = (System.nanoTime() - start) / 1e6 / runs;
    assertTrue(avgMs < 4, "평균 " + avgMs + "ms");
  }

  private static int[] pixels(BufferedImage img) {
    return img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
  }

  /** (cx, cy) 둘레 9×9 픽셀 밝기의 분산입니다. */
  private static double variance(BufferedImage img, int cx, int cy) {
    double sum = 0;
    double sq = 0;
    int n = 0;
    for (int y = cy - 4; y <= cy + 4; y++) {
      for (int x = cx - 4; x <= cx + 4; x++) {
        int p = img.getRGB(x, y);
        double l = ((p >> 16) & 255) * 0.3 + ((p >> 8) & 255) * 0.59 + (p & 255) * 0.11;
        sum += l;
        sq += l * l;
        n++;
      }
    }
    double mean = sum / n;
    return sq / n - mean * mean;
  }
}
