package market.ui.shell;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import javax.swing.JComponent;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/** 콘텐츠 뒤의 배경입니다. 배경색 위에 포인트 색이 아주 옅게 번져 있어 유리 상단바가 비칠 거리가 생깁니다. 크기와 테마가 같으면 그려 둔 이미지를 다시 씁니다. */
final class AmbientBackground extends JComponent {

  private static final long serialVersionUID = 1L;

  /** 캐시를 실제 크기보다 이만큼 크게 그립니다. */
  private static final int SLACK = 256;

  private transient BufferedImage cache;
  private Color cachedAccent;
  private boolean cachedDark;

  AmbientBackground() {
    setOpaque(true);
  }

  @Override
  protected void paintComponent(Graphics g) {
    int w = getWidth();
    int h = getHeight();
    if (w <= 0 || h <= 0) {
      return;
    }
    Tokens t = Theme.tokens();
    // 사이드바가 움직이는 동안 크기가 프레임마다 바뀌므로, 넉넉한 크기로 한 번 그려 두고 더 커질 때만 다시 그립니다.
    if (cache == null
        || cache.getWidth() < w
        || cache.getHeight() < h
        || cache.getWidth() > w + 2 * SLACK
        || cache.getHeight() > h + 2 * SLACK
        || !t.accent().equals(cachedAccent)
        || Theme.isDark() != cachedDark) {
      cache = render(w + SLACK, h + SLACK, t);
      cachedAccent = t.accent();
      cachedDark = Theme.isDark();
    }
    g.drawImage(cache, 0, 0, null);
  }

  private static BufferedImage render(int w, int h, Tokens t) {
    BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = img.createGraphics();
    try {
      g.setColor(t.bg());
      g.fillRect(0, 0, w, h);
      if (Theme.isDark()) {
        // 다크에서는 색 번짐이 탁해 보여 거의 단색으로 둡니다. 왼쪽 위에만 아주 옅게 남깁니다.
        bloom(g, w * 0.12, h * -0.05, Math.max(w, h) * 0.55, t.accent(), 0.05);
      } else {
        bloom(g, w * 0.12, h * -0.05, Math.max(w, h) * 0.55, t.accent(), 0.13);
        bloom(g, w * 0.95, h * 0.85, Math.max(w, h) * 0.50, t.accent(), 0.07);
        bloom(g, w * 0.70, h * 0.10, Math.max(w, h) * 0.35, t.success(), 0.04);
      }
    } finally {
      g.dispose();
    }
    return img;
  }

  private static void bloom(Graphics2D g, double cx, double cy, double r, Color c, double a) {
    Color in = new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(255 * a));
    Color out = new Color(c.getRed(), c.getGreen(), c.getBlue(), 0);
    g.setPaint(
        new RadialGradientPaint(
            new Point2D.Double(cx, cy),
            (float) r,
            new float[] {0f, 1f},
            new Color[] {in, out},
            MultipleGradientPaint.CycleMethod.NO_CYCLE));
    g.fillRect(0, 0, (int) Math.ceil(cx + r) + 1, (int) Math.ceil(cy + r) + 1);
  }
}
