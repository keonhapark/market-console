package market.ui.glass;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class GlassSurfaceTest {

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
}
