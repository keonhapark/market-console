package market.ui.glass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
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
    // 같은 버퍼를 다시 쓰므로 비교하려면 픽셀을 미리 복사해 둡니다.
    int[] before = pixels(first.getSubimage(0, 0, 10, 10)).clone();
    r.invalidate();
    BufferedImage third = r.render(CHECKER, AREA, SHAPE, 1, GlassStyle.BAR);
    assertEquals(2, r.renderCount());
    assertArrayEquals(before, pixels(third.getSubimage(0, 0, 10, 10)), "같은 배경이면 같은 결과입니다");
    r.render(CHECKER, new Rectangle(41, 30, 200, 120), SHAPE, 1, GlassStyle.BAR);
    assertEquals(3, r.renderCount(), "영역이 바뀌면 다시 그립니다");
  }

  @Test
  void cleanRenderKeepsOldBackdropUntilInvalidated() {
    Color[] fill = {Color.RED};
    Backdrop changing =
        (g, area) -> {
          g.setColor(fill[0]);
          g.fill(area);
        };
    GlassRenderer r = new GlassRenderer();
    int center = r.render(changing, AREA, SHAPE, 1, GlassStyle.BAR).getRGB(AREA.width / 2, 20);
    fill[0] = Color.BLUE;
    int cached = r.render(changing, AREA, SHAPE, 1, GlassStyle.BAR).getRGB(AREA.width / 2, 20);
    assertEquals(center, cached, "dirty가 아니면 배경이 바뀌어도 캐시를 씁니다");
    r.invalidate();
    int fresh = r.render(changing, AREA, SHAPE, 1, GlassStyle.BAR).getRGB(AREA.width / 2, 20);
    assertTrue(fresh != center, "invalidate 뒤에는 새 배경을 읽습니다");
  }

  @Test
  void reducedSkipsRefraction() {
    // 굴절·색수차 값이 있어도 reduced이면 블러만 한 결과와 같아야 합니다.
    GlassStyle reducedWithRefraction = new GlassStyle(8, 22, 0.10, null, true);
    GlassStyle blurOnlyStyle = new GlassStyle(8, 0, 0, null, false);
    GlassStyle refracting = new GlassStyle(8, 22, 0.10, null, false);
    BufferedImage reduced =
        new GlassRenderer().render(STRIPES, AREA, SHAPE, 1, reducedWithRefraction);
    BufferedImage blurOnly = new GlassRenderer().render(STRIPES, AREA, SHAPE, 1, blurOnlyStyle);
    BufferedImage bent = new GlassRenderer().render(STRIPES, AREA, SHAPE, 1, refracting);
    assertArrayEquals(pixels(blurOnly), pixels(reduced));
    // 같은 값으로 reduced만 끄면 결과가 달라야 위 비교가 의미가 있습니다.
    assertTrue(!java.util.Arrays.equals(pixels(blurOnly), pixels(bent)));
  }

  @AfterEach
  void resetFrozen() {
    GlassRenderer.setFrozen(false);
  }

  @Test
  void frozenReusesCachedImageWithoutRecomputing() {
    AtomicInteger calls = new AtomicInteger();
    Color[] fill = {Color.RED};
    Backdrop counting =
        (g, area) -> {
          calls.incrementAndGet();
          g.setColor(fill[0]);
          g.fill(area);
        };
    GlassRenderer r = new GlassRenderer();
    BufferedImage first = r.render(counting, AREA, SHAPE, 2, GlassStyle.BAR);
    int beforeRgb = first.getRGB(AREA.width, 40);
    assertEquals(1, calls.get());
    assertEquals(1, r.renderCount());

    r.invalidate();
    fill[0] = Color.BLUE;
    GlassRenderer.setFrozen(true);
    assertTrue(GlassRenderer.isFrozen());
    BufferedImage duringFreeze = r.render(counting, AREA, SHAPE, 2, GlassStyle.BAR);
    assertSame(first, duringFreeze, "고정 중에는 마지막 유리 이미지를 그대로 돌려줍니다");
    assertEquals(1, calls.get(), "고정 중에는 배경을 다시 캡처하지 않습니다");
    assertEquals(1, r.renderCount());

    GlassRenderer.setFrozen(false);
    assertFalse(GlassRenderer.isFrozen());
    BufferedImage after = r.render(counting, AREA, SHAPE, 2, GlassStyle.BAR);
    assertEquals(2, calls.get(), "고정이 풀린 뒤 한 번만 다시 캡처합니다");
    assertEquals(2, r.renderCount());
    assertTrue(after.getRGB(AREA.width, 40) != beforeRgb);
  }

  @Test
  void frozenWithoutCacheReturnsTintedFallbackWithoutBackdrop() {
    AtomicInteger calls = new AtomicInteger();
    Backdrop counting =
        (g, area) -> {
          calls.incrementAndGet();
          g.setColor(Color.GREEN);
          g.fill(area);
        };
    GlassRenderer r = new GlassRenderer();
    GlassRenderer.setFrozen(true);
    BufferedImage fallback = r.render(counting, AREA, SHAPE, 2, GlassStyle.BAR);
    assertEquals(0, calls.get(), "캐시가 없어도 고정 중에는 배경을 캡처하지 않습니다");
    assertEquals(0, r.renderCount());
    assertEquals(AREA.width * 2, fallback.getWidth());
    assertEquals(AREA.height * 2, fallback.getHeight());
    // 안쪽은 반투명 단색, 바깥 모서리는 투명입니다.
    int centerAlpha = (fallback.getRGB(AREA.width, AREA.height) >>> 24) & 0xff;
    assertTrue(centerAlpha > 0 && centerAlpha < 255, "반투명 알파: " + centerAlpha);
    assertEquals(0, (fallback.getRGB(0, 0) >>> 24) & 0xff);

    GlassRenderer.setFrozen(false);
    r.render(counting, AREA, SHAPE, 2, GlassStyle.BAR);
    assertEquals(1, calls.get());
    assertEquals(1, r.renderCount());
  }

  @Test
  void captureOnlyTouchesBarAreaPlusBlurMargin() {
    Rectangle bar = new Rectangle(16, 16, 1168, 56);
    RoundRectangle2D barShape = new RoundRectangle2D.Double(0, 0, 1168, 56, 32, 32);
    Rectangle[] captured = new Rectangle[1];
    Rectangle[] clipped = new Rectangle[1];
    Backdrop spy =
        (g, area) -> {
          captured[0] = new Rectangle(area);
          clipped[0] = g.getClipBounds();
          g.setColor(Color.WHITE);
          g.fill(area);
        };
    new GlassRenderer().render(spy, bar, barShape, 2, GlassStyle.BAR);
    // BAR(blurRadius=7) 기준 여백은 16px 이하(전체 창 높이 900px 대비 아주 작음)입니다.
    assertTrue(captured[0].height <= bar.height + 32, "캡처 높이: " + captured[0].height);
    assertTrue(captured[0].width <= bar.width + 32, "캡처 너비: " + captured[0].width);
    assertTrue(clipped[0].height <= bar.height + 32, "클립 높이: " + clipped[0].height);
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
