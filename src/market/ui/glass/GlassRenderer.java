package market.ui.glass;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Window;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Objects;
import market.ui.theme.Theme;

/**
 * 리퀴드 글래스 한 장을 그립니다. 순서는 배경 캡처 → 박스 블러 2회 → 변위 맵 굴절과 색수차 → 채도 보정입니다. 틴트·광택·테두리 빛·그림자는 {@link
 * GlassSurface}가 그 위에 그립니다.
 *
 * <p>최적화
 *
 * <ul>
 *   <li>배경은 절반 해상도로 캡처하고 블러합니다(블러 결과는 어차피 흐리므로 차이가 거의 보이지 않습니다).
 *   <li>변위 맵은 (크기, 반경, 배율, 세기)로 캐시합니다({@link DisplacementMap}).
 *   <li>{@link #invalidate()}가 불리지 않았고 인자가 같으면 지난 결과 이미지를 그대로 돌려줍니다.
 *   <li>작업 버퍼는 크기가 같으면 다시 씁니다.
 * </ul>
 *
 * <p>한 인스턴스는 유리 한 장 전용이고 EDT에서만 씁니다.
 */
public final class GlassRenderer {

  /** 블러 샘플링을 위해 유리 둘레로 더 캡처하는 여백의 최솟값(논리 px)입니다. */
  private static final int MIN_MARGIN = 4;

  /** 채도 보정 배율(×10)과 밝기 보정입니다. 유리 너머가 살짝 맑고 밝게 보이게 합니다. */
  private static final int SATURATION_X10 = 13;

  private static final int LIFT = 6;

  private static volatile boolean frozen;

  private boolean dirty = true;
  private Object lastKey;
  private BufferedImage out;
  private BufferedImage capture;
  private int[] tmp;
  private BufferedImage mask;
  private Object maskKey;
  private int renders;

  /** 빈 렌더러를 만듭니다. */
  public GlassRenderer() {
    // 버퍼는 첫 render에서 크기에 맞춰 만듭니다.
  }

  /**
   * 화면 전환이나 사이드바 애니메이션 동안 배경 캡처·블러·굴절 재계산을 멈춥니다. 멈춘 동안에는 마지막 유리 이미지(없으면 테마 틴트 반투명 단색)를 쓰고, 끄면 열린 창을
   * 다시 그려 한 번만 다시 계산합니다.
   *
   * @param on 멈춤 여부
   */
  public static void setFrozen(boolean on) {
    if (frozen == on) {
      return;
    }
    frozen = on;
    if (!on) {
      for (Window w : Window.getWindows()) {
        if (w.isShowing()) {
          w.repaint();
        }
      }
    }
  }

  /** 배경 재계산이 멈춰 있으면 true입니다. */
  public static boolean isFrozen() {
    return frozen;
  }

  /** 배경이 바뀌었음을 알립니다. 다음 render는 캐시를 쓰지 않고 다시 그립니다. */
  public void invalidate() {
    dirty = true;
  }

  /**
   * 유리 이미지를 그립니다.
   *
   * @param b 유리 아래 배경
   * @param area 유리의 위치와 크기(배경 좌표, 논리 px)
   * @param shape 유리 모양(area 기준 좌표). {@link RoundRectangle2D}이면 모서리 반경을 굴절에 씁니다
   * @param scale 화면 배율(레티나 2)
   * @param style 블러·굴절 설정
   * @return area×scale 크기의 ARGB 이미지(모양 밖은 투명). 다음 render 전까지만 유효합니다
   */
  public BufferedImage render(
      Backdrop b, Rectangle area, Shape shape, double scale, GlassStyle style) {
    int w = (int) Math.ceil(area.width * scale);
    int h = (int) Math.ceil(area.height * scale);
    if (frozen) {
      if (out != null && out.getWidth() == w && out.getHeight() == h) {
        return out;
      }
      return fallback(shape, scale, style, w, h);
    }
    Object key = new RenderKey(b, new Rectangle(area), shape, scale, style, Theme.isDark());
    if (!dirty && key.equals(lastKey) && out != null) {
      return out;
    }
    renders++;
    int margin = marginFor(style);
    ensureBuffers(area, scale, w, h, margin);
    int[] src = capture(b, area, scale, margin);
    double half = scale / 2;
    int br = (int) Math.max(1, Math.round(style.blurRadius() * half));
    int cw = capture.getWidth();
    int ch = capture.getHeight();
    FastBlur.boxBlur(src, tmp, cw, ch, br);
    FastBlur.boxBlur(src, tmp, cw, ch, br);
    // 채도·밝기 보정은 출력 픽셀마다가 아니라 (4배 적은) 절반 해상도 캡처에 한 번만 합니다.
    boostAll(src);
    int[] msk = maskPixels(shape, scale, w, h);
    int[] dst = ((DataBufferInt) out.getRaster().getDataBuffer()).getData();
    Sampler s = new Sampler(src, cw, ch, margin * half, w, h);
    if (style.refracts()) {
      double radius = shape instanceof RoundRectangle2D rr ? rr.getArcWidth() / 2 : 0;
      DisplacementMap map =
          DisplacementMap.get(area.width, area.height, radius, scale, style.refraction());
      composeRefracted(dst, msk, map, s, (float) style.chroma());
    } else {
      composeFlat(dst, msk, w, h, s);
    }
    lastKey = key;
    dirty = false;
    return out;
  }

  /** 멈춤 상태에서 바로 재사용할 수 있는 마지막 유리 이미지입니다. 없으면 null입니다. */
  BufferedImage cachedImage() {
    return out;
  }

  /** 멈춤 상태에서 캐시가 없을 때 쓸 테마 틴트 반투명 색입니다. */
  static Color fallbackColor(GlassStyle style) {
    Color tint = style.tint();
    if (tint == null) {
      return Theme.isDark() ? new Color(24, 28, 36, 185) : new Color(255, 255, 255, 185);
    }
    int alpha = Math.max(tint.getAlpha(), 165);
    return new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), alpha);
  }

  private static BufferedImage fallback(Shape shape, double scale, GlassStyle style, int w, int h) {
    BufferedImage img =
        new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = img.createGraphics();
    try {
      g.setComposite(AlphaComposite.Src);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.scale(scale, scale);
      g.setColor(fallbackColor(style));
      g.fill(shape);
    } finally {
      g.dispose();
    }
    return img;
  }

  /** 두 번 적용하는 박스 블러 반경에 맞춰 필요한 여백(논리 px)만 계산합니다. */
  private static int marginFor(GlassStyle style) {
    return Math.max(MIN_MARGIN, (int) Math.ceil(style.blurRadius() * 2) + 2);
  }

  /** 테스트용: 실제로 다시 그린 횟수입니다. */
  int renderCount() {
    return renders;
  }

  private record RenderKey(
      Backdrop b, Rectangle area, Shape shape, double scale, GlassStyle style, boolean dark) {
    @Override
    public boolean equals(Object o) {
      return o instanceof RenderKey k
          && k.b == b
          && k.area.equals(area)
          && Objects.equals(k.shape, shape)
          && k.scale == scale
          && k.style.equals(style)
          && k.dark == dark;
    }

    @Override
    public int hashCode() {
      return Objects.hash(System.identityHashCode(b), area, scale, style, dark);
    }
  }

  private void ensureBuffers(Rectangle area, double scale, int w, int h, int margin) {
    if (out == null || out.getWidth() != w || out.getHeight() != h) {
      out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }
    double half = scale / 2;
    int cw = (int) Math.ceil((area.width + 2 * margin) * half);
    int ch = (int) Math.ceil((area.height + 2 * margin) * half);
    if (capture == null || capture.getWidth() != cw || capture.getHeight() != ch) {
      capture = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB);
      tmp = new int[cw * ch];
    }
  }

  /** 유리 아래(블러 여백 포함)를 절반 해상도로 캡처합니다. */
  private int[] capture(Backdrop b, Rectangle area, double scale, int margin) {
    Graphics2D g = capture.createGraphics();
    try {
      g.setColor(Theme.tokens().bg());
      g.fillRect(0, 0, capture.getWidth(), capture.getHeight());
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.scale(scale / 2, scale / 2);
      g.translate(-(area.x - margin), -(area.y - margin));
      Rectangle grown = new Rectangle(area);
      grown.grow(margin, margin);
      g.clip(grown);
      b.paintBackdrop(g, grown);
    } finally {
      g.dispose();
    }
    return ((DataBufferInt) capture.getRaster().getDataBuffer()).getData();
  }

  /** 모양의 알파 마스크입니다. 모양과 크기가 같으면 다시 쓰입니다. */
  private int[] maskPixels(Shape shape, double scale, int w, int h) {
    Object key = new MaskKey(shape, scale, w, h);
    if (mask == null || !key.equals(maskKey)) {
      mask = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = mask.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.transform(AffineTransform.getScaleInstance(scale, scale));
      g.setColor(Color.WHITE);
      g.fill(shape);
      g.dispose();
      maskKey = key;
    }
    return ((DataBufferInt) mask.getRaster().getDataBuffer()).getData();
  }

  private record MaskKey(Shape shape, double scale, int w, int h) {}

  /** 굴절 없이 블러된 배경만 옮깁니다. */
  private static void composeFlat(int[] dst, int[] msk, int w, int h, Sampler s) {
    for (int y = 0; y < h; y++) {
      int row = s.rows[y];
      for (int x = 0; x < w; x++) {
        int i = y * w + x;
        int a = msk[i] >>> 24;
        dst[i] = a == 0 ? 0 : a << 24 | s.src[row + s.cols[x]];
      }
    }
  }

  /** 변위 맵으로 굴절시키고, 채널마다 변위를 조금씩 달리해 가장자리에 색수차를 냅니다. */
  private static void composeRefracted(
      int[] dst, int[] msk, DisplacementMap map, Sampler s, float chroma) {
    int w = map.width;
    int h = map.height;
    float kr = 1 + chroma;
    float kb = 1 - chroma;
    for (int y = 0; y < h; y++) {
      int row = s.rows[y];
      for (int x = 0; x < w; x++) {
        int i = y * w + x;
        int a = msk[i] >>> 24;
        float m = map.mag[i];
        if (a == 0) {
          dst[i] = 0;
        } else if (m == 0) {
          dst[i] = a << 24 | s.src[row + s.cols[x]];
        } else {
          // 바깥 방향 법선의 반대로(안쪽 내용을 끌어당기듯) 샘플합니다.
          float dx = -map.nx[i] * m;
          float dy = -map.ny[i] * m;
          int r = s.at(x + dx * kr, y + dy * kr) & 0xFF0000;
          int g = s.at(x + dx, y + dy) & 0x00FF00;
          int bl = s.at(x + dx * kb, y + dy * kb) & 0x0000FF;
          dst[i] = a << 24 | r | g | bl;
        }
      }
    }
  }

  /** 출력 좌표를 절반 해상도 캡처 좌표로 바꿔 가장 가까운 픽셀을 읽습니다. 정수 좌표는 행·열 인덱스를 미리 계산해 둡니다. */
  private static final class Sampler {
    final int[] src;
    final int[] rows;
    final int[] cols;
    private final int w;
    private final int h;
    private final float margin;

    @SuppressWarnings("PMD.ArrayIsStoredDirectly") // 복사하면 매 프레임 버퍼를 새로 만들게 되므로 같은 배열을 빌려 씁니다
    Sampler(int[] src, int w, int h, double margin, int outW, int outH) {
      this.src = src;
      this.w = w;
      this.h = h;
      this.margin = (float) margin;
      cols = new int[outW];
      for (int x = 0; x < outW; x++) {
        cols[x] = clampIndex((x + 0.5f) * 0.5f + this.margin, w);
      }
      rows = new int[outH];
      for (int y = 0; y < outH; y++) {
        rows[y] = clampIndex((y + 0.5f) * 0.5f + this.margin, h) * w;
      }
    }

    int at(float x, float y) {
      int sx = clampIndex((x + 0.5f) * 0.5f + margin, w);
      int sy = clampIndex((y + 0.5f) * 0.5f + margin, h);
      return src[sy * w + sx];
    }

    private static int clampIndex(float v, int n) {
      return Math.max(0, Math.min(n - 1, (int) v));
    }
  }

  private static void boostAll(int[] px) {
    for (int i = 0; i < px.length; i++) {
      px[i] = boost(px[i]);
    }
  }

  /** 채도와 밝기를 살짝 올립니다. */
  private static int boost(int rgb) {
    int r = (rgb >> 16) & 255;
    int g = (rgb >> 8) & 255;
    int b = rgb & 255;
    int l = (r * 3 + g * 6 + b) / 10;
    r = clamp(l + (r - l) * SATURATION_X10 / 10 + LIFT);
    g = clamp(l + (g - l) * SATURATION_X10 / 10 + LIFT);
    b = clamp(l + (b - l) * SATURATION_X10 / 10 + LIFT);
    return r << 16 | g << 8 | b;
  }

  private static int clamp(int v) {
    return Math.max(0, Math.min(255, v));
  }
}
