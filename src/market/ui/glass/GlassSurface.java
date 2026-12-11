package market.ui.glass;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import market.ui.theme.Theme;

/**
 * 배경을 굴절시키는 떠 있는 유리 패널입니다. 자식 컴포넌트를 그 위에 올릴 수 있습니다. 상단바, 명령 팔레트, 토스트, 모달, 일괄 작업 바에만 씁니다(본문 카드에는 쓰지
 * 않습니다).
 *
 * <p>둘레에 그림자 여백이 있고 {@link #getInsets()}에 포함됩니다. 배경이 바뀌면(스크롤, 데이터 갱신) 소유자가 {@link #setDirty()}를 불러야
 * 다음 그리기에서 배경을 다시 캡처합니다. 크기·위치·테마가 바뀌면 스스로 dirty가 됩니다.
 */
public class GlassSurface extends JPanel {

  private static final long serialVersionUID = 1L;

  /** 그림자를 그리는 여백(논리 px)입니다. */
  private static final int SHADOW_PAD = 16;

  /** 그림자가 아래로 내려가는 거리와 블러 반경입니다. */
  private static final int SHADOW_DROP = 6;

  private static final int SHADOW_BLUR = 10;

  private static volatile boolean reduceEffects;

  private final transient Backdrop backdrop;
  private final transient GlassRenderer renderer = new GlassRenderer();

  /** 배경을 캡처하는 중이면 true입니다(EDT에서만 다룹니다). */
  private boolean capturing;

  private final int radius;
  private transient GlassStyle style;
  private boolean shadow = true;
  private transient BufferedImage shadowImage;
  private transient Object shadowKey;
  private transient BufferedImage finishImage;
  private transient Object finishKey;
  private transient Runnable themeOff;

  /**
   * 유리 패널을 만듭니다.
   *
   * @param b 유리 아래 배경
   * @param s 블러·굴절 설정
   * @param radius 모서리 반경(논리 px)
   */
  @SuppressWarnings("this-escape") // 생성 중 리스너 등록과 setOpaque만 하고, 하위 클래스 상태는 읽지 않습니다
  public GlassSurface(Backdrop b, GlassStyle s, int radius) {
    this.backdrop = b;
    this.style = s;
    this.radius = radius;
    setOpaque(false);
    addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(ComponentEvent e) {
            setDirty();
          }

          @Override
          public void componentMoved(ComponentEvent e) {
            setDirty();
          }
        });
  }

  /**
   * "유리 효과 줄이기"를 켜거나 끕니다. 켜면 모든 유리가 블러만 하고 굴절하지 않습니다. 열린 창을 다시 그립니다.
   *
   * @param on 줄이기 여부
   */
  public static void setReduceEffects(boolean on) {
    reduceEffects = on;
    for (Window w : Window.getWindows()) {
      w.repaint();
    }
  }

  /** "유리 효과 줄이기"가 켜져 있으면 true입니다. */
  public static boolean isReduceEffects() {
    return reduceEffects;
  }

  /** 배경이 바뀌었음을 알립니다. 다음 그리기에서 배경을 다시 캡처합니다. */
  public void setDirty() {
    renderer.invalidate();
    repaint();
  }

  /** 스타일을 바꿉니다. */
  public void setStyle(GlassStyle s) {
    this.style = s;
    setDirty();
  }

  /** 그림자를 그릴지 정합니다. 끄면 그림자 여백도 없어집니다. */
  public void setShadow(boolean on) {
    this.shadow = on;
    revalidate();
    setDirty();
  }

  @Override
  public Insets getInsets() {
    Insets in = super.getInsets();
    int p = pad();
    return new Insets(in.top + p, in.left + p, in.bottom + p, in.right + p);
  }

  @Override
  public void addNotify() {
    super.addNotify();
    themeOff = Theme.addListener(this::setDirty);
  }

  @Override
  public void removeNotify() {
    if (themeOff != null) {
      themeOff.run();
      themeOff = null;
    }
    super.removeNotify();
  }

  /**
   * 배경을 캡처하는 동안 자신(자식 포함)이 다시 그려지면 건너뜁니다. 배경이 이 유리의 조상을 그리는 경우(예: {@code (g, area) ->
   * content.paint(g)})에도 무한 재귀가 나지 않고, 캡처에 유리 자신이 섞이지 않습니다.
   */
  @Override
  public void paint(Graphics g) {
    if (capturing) {
      return;
    }
    super.paint(g);
  }

  @Override
  protected void paintComponent(Graphics g0) {
    int p = pad();
    int w = getWidth() - 2 * p;
    int h = getHeight() - 2 * p;
    if (w <= 0 || h <= 0) {
      return;
    }
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      double scale = Math.max(1, g.getTransform().getScaleX());
      double r = Math.min(radius, Math.min(w, h) / 2.0);
      if (shadow) {
        blit(g, shadowImage(w, h, r, scale), 0, 0, getWidth(), getHeight(), scale);
      }
      RoundRectangle2D local = new RoundRectangle2D.Double(0, 0, w, h, r * 2, r * 2);
      int before = renderer.renderCount();
      BufferedImage glass;
      capturing = true;
      try {
        glass = renderer.render(backdrop, areaInBackdrop(p, w, h), local, scale, effectiveStyle());
      } finally {
        capturing = false;
      }
      if (renderer.renderCount() != before) {
        // 새로 그린 경우에만 틴트·광택·테두리를 유리 버퍼에 한 번 얹습니다. 캐시된 경우에는 이미 얹혀 있습니다.
        Graphics2D gg = glass.createGraphics();
        gg.drawImage(finishImage(w, h, r, scale), 0, 0, null);
        gg.dispose();
      }
      blit(g, glass, p, p, w, h, scale);
    } finally {
      g.dispose();
    }
  }

  private int pad() {
    return shadow ? SHADOW_PAD : 0;
  }

  private GlassStyle effectiveStyle() {
    if (!reduceEffects || style.reduced()) {
      return style;
    }
    return new GlassStyle(style.blurRadius(), 0, 0, style.tint(), true);
  }

  /** 유리 영역을 배경 좌표로 바꿉니다. 배경이 컴포넌트가 아니면 부모 좌표를 그대로 씁니다. */
  private Rectangle areaInBackdrop(int p, int w, int h) {
    Rectangle local = new Rectangle(p, p, w, h);
    if (backdrop instanceof Component c && getParent() != null) {
      return SwingUtilities.convertRectangle(this, local, c);
    }
    return new Rectangle(getX() + p, getY() + p, w, h);
  }

  /** 장치 픽셀 크기로 만든 이미지를 1:1로 옮깁니다. 배율 변환을 거치면 보간 경로를 타서 몇 배 느려지므로, 이동·배율만 있는 변환이면 장치 좌표로 바로 그립니다. */
  private static void blit(
      Graphics2D g, BufferedImage img, int x, int y, int w, int h, double scale) {
    AffineTransform at = g.getTransform();
    int simple = AffineTransform.TYPE_TRANSLATION | AffineTransform.TYPE_UNIFORM_SCALE;
    if ((at.getType() & ~simple) != 0) {
      g.drawImage(img, x, y, w, h, null);
      return;
    }
    Graphics2D d = (Graphics2D) g.create();
    try {
      d.setTransform(AffineTransform.getTranslateInstance(at.getTranslateX(), at.getTranslateY()));
      d.drawImage(img, (int) Math.round(x * scale), (int) Math.round(y * scale), null);
    } finally {
      d.dispose();
    }
  }

  /** 틴트, 광택, 테두리 빛을 장치 해상도 이미지로 만들어 둡니다. 크기·테마가 같으면 다시 씁니다. */
  private BufferedImage finishImage(int w, int h, double r, double scale) {
    Object key = new FinishKey(w, h, r, scale, Theme.isDark(), style.tint());
    if (finishImage != null && key.equals(finishKey)) {
      return finishImage;
    }
    BufferedImage img =
        new BufferedImage(
            (int) Math.ceil(w * scale), (int) Math.ceil(h * scale), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = img.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.scale(scale, scale);
    paintFinish(g, 0, w, h, r);
    g.dispose();
    finishImage = img;
    finishKey = key;
    return img;
  }

  private record FinishKey(int w, int h, double r, double scale, boolean dark, Color tint) {}

  /** 틴트, 위쪽 광택, 테두리 빛(위는 밝고 아래는 어두움)을 그립니다. */
  private void paintFinish(Graphics2D g, int p, int w, int h, double r) {
    boolean dark = Theme.isDark();
    RoundRectangle2D shape = new RoundRectangle2D.Double(p, p, w, h, r * 2, r * 2);
    Color tint = style.tint();
    if (tint == null) {
      tint = dark ? new Color(20, 24, 32, 80) : new Color(255, 255, 255, 70);
    }
    g.setColor(tint);
    g.fill(shape);
    g.setPaint(
        new GradientPaint(
            0, p, new Color(255, 255, 255, dark ? 40 : 90), 0, p + h * 0.55f, transparent()));
    g.fill(shape);
    g.setStroke(new BasicStroke(1.3f));
    g.setPaint(
        new GradientPaint(
            0,
            p,
            new Color(255, 255, 255, dark ? 120 : 230),
            0,
            p + h,
            new Color(255, 255, 255, dark ? 20 : 60)));
    double in = 0.65;
    g.draw(
        new RoundRectangle2D.Double(
            p + in, p + in, w - 2 * in, h - 2 * in, r * 2 - 2 * in, r * 2 - 2 * in));
    double in2 = 1.6;
    g.setPaint(
        new GradientPaint(
            0, p, new Color(0, 0, 0, 0), 0, p + h, new Color(0, 0, 0, dark ? 90 : 30)));
    g.draw(
        new RoundRectangle2D.Double(
            p + in2, p + in2, w - 2 * in2, h - 2 * in2, r * 2 - 2 * in2, r * 2 - 2 * in2));
  }

  private static Color transparent() {
    return new Color(255, 255, 255, 0);
  }

  /** 둥근 사각형을 흐리게 한 그림자입니다. 크기가 같으면 다시 씁니다. */
  private BufferedImage shadowImage(int w, int h, double r, double scale) {
    Object key = new ShadowKey(w, h, r, scale, Theme.isDark());
    if (shadowImage != null && key.equals(shadowKey)) {
      return shadowImage;
    }
    int sw = (int) Math.ceil((w + 2 * SHADOW_PAD) * scale);
    int sh = (int) Math.ceil((h + 2 * SHADOW_PAD) * scale);
    BufferedImage img = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = img.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.scale(scale, scale);
    g.setColor(new Color(0, 0, 0, Theme.isDark() ? 140 : 60));
    g.fill(new RoundRectangle2D.Double(SHADOW_PAD, SHADOW_PAD + SHADOW_DROP, w, h, r * 2, r * 2));
    g.dispose();
    int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    int[] tmp = new int[px.length];
    int br = (int) Math.max(1, SHADOW_BLUR * scale / 2);
    FastBlur.blurAlpha(px, tmp, sw, sh, br);
    FastBlur.blurAlpha(px, tmp, sw, sh, br);
    shadowImage = img;
    shadowKey = key;
    return img;
  }

  private record ShadowKey(int w, int h, double r, double scale, boolean dark) {}
}
