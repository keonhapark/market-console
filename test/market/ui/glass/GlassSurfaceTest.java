package market.ui.glass;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GlassSurfaceTest {

  @AfterEach
  void resetFrozen() {
    GlassRenderer.setFrozen(false);
  }

  @Test
  void backdropPaintingAncestorDoesNotRecurse() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      JPanel content = new JPanel(null);
      content.setBackground(Color.WHITE);
      content.setSize(400, 300);
      // 유리가 배경 컴포넌트의 자식인 경우: 배경 그리기가 유리를 다시 그리게 됩니다.
      GlassSurface glass = new GlassSurface((g, area) -> content.paint(g), GlassStyle.PANEL, 16);
      glass.add(new JLabel("안쪽 글자"));
      glass.setBounds(40, 40, 240, 140);
      content.add(glass);
      content.doLayout();
      BufferedImage img = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = img.createGraphics();
      try {
        assertDoesNotThrow(() -> content.paint(g));
      } finally {
        g.dispose();
      }
      // 유리 안쪽이 그려졌습니다(투명하지 않음).
      assertEquals(255, (img.getRGB(160, 110) >>> 24) & 0xff);
    });
  }

  @Test
  void frozenSurfaceSkipsBackdropAndDrawsFallbackOrCachedAcrossResize() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      AtomicInteger backdropCalls = new AtomicInteger();
      Backdrop spy =
          (g, area) -> {
            backdropCalls.incrementAndGet();
            g.setColor(Color.WHITE);
            g.fill(area);
          };
      GlassSurface bar = new GlassSurface(spy, GlassStyle.BAR, 16);
      bar.setStaticFill(false);
      bar.setBounds(0, 0, 400, 88);

      BufferedImage img = new BufferedImage(400, 88, BufferedImage.TYPE_INT_ARGB);
      GlassRenderer.setFrozen(true);
      paintSurface(bar, img);
      assertEquals(0, backdropCalls.get(), "캐시 없는 고정 상태에서는 배경을 캡처하지 않습니다");
      assertTrue(((img.getRGB(200, 44) >>> 24) & 0xff) > 0, "반투명 단색 대체 유리가 그려집니다");

      GlassRenderer.setFrozen(false);
      paintSurface(bar, img);
      assertEquals(1, backdropCalls.get(), "고정 해제 뒤 한 번 계산합니다");

      // 폭이 바뀌는 사이드바 애니메이션 중에도 마지막 이미지를 늘려 그리고 배경 캡처는 건너뜁니다.
      GlassRenderer.setFrozen(true);
      bar.setBounds(0, 0, 460, 88);
      BufferedImage wider = new BufferedImage(460, 88, BufferedImage.TYPE_INT_ARGB);
      paintSurface(bar, wider);
      assertEquals(1, backdropCalls.get(), "고정 중 폭 변경에는 배경을 다시 캡처하지 않습니다");
      assertTrue(((wider.getRGB(230, 44) >>> 24) & 0xff) > 0);

      GlassRenderer.setFrozen(false);
      paintSurface(bar, wider);
      assertEquals(2, backdropCalls.get(), "고정 해제 뒤 최종 크기로 한 번만 다시 계산합니다");
    });
  }

  @Test
  void setDirtyRepaintsParentIncludingShadowArea() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      List<Rectangle> repaints = new ArrayList<>();
      JPanel parent =
          new JPanel(null) {
            private static final long serialVersionUID = 1L;

            @Override
            public void repaint(long tm, int x, int y, int width, int height) {
              repaints.add(new Rectangle(x, y, width, height));
              super.repaint(tm, x, y, width, height);
            }
          };
      parent.setSize(600, 200);
      GlassSurface bar = new GlassSurface((g, area) -> {}, GlassStyle.BAR, 16);
      bar.setBounds(100, 20, 300, 88);
      parent.add(bar);

      repaints.clear();
      bar.setDirty();
      assertTrue(
          repaints.stream()
              .anyMatch(r ->
                  r.x <= bar.getX() - 16
                      && r.y <= bar.getY() - 16
                      && r.x + r.width >= bar.getX() + bar.getWidth() + 16
                      && r.y + r.height >= bar.getY() + bar.getHeight() + 16),
          "그림자 여백을 포함한 영역이 부모 repaint에 포함되어야 합니다: " + repaints);
    });
  }

  private static void paintSurface(GlassSurface surface, BufferedImage target) {
    Graphics2D g = target.createGraphics();
    try {
      surface.paint(g);
    } finally {
      g.dispose();
    }
  }
}
