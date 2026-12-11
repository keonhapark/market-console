package market.ui.glass;

/**
 * 정수 픽셀 배열에 쓰는 이동 평균(박스) 블러입니다. 두 번 적용하면 가우시안에 가까워집니다. 가로 한 번, 세로 한 번으로 나누어 반경과 상관없이 픽셀마다 일정한 비용이
 * 듭니다.
 */
public final class FastBlur {

  private FastBlur() {}

  /**
   * RGB 박스 블러를 제자리에서 적용합니다. 알파는 255로 채웁니다.
   *
   * @param px 픽셀(0xRRGGBB, 결과도 여기에 씁니다)
   * @param tmp px와 같은 길이의 작업 배열
   * @param w 너비
   * @param h 높이
   * @param r 반경(1 이상)
   */
  public static void boxBlur(int[] px, int[] tmp, int w, int h, int r) {
    for (int y = 0; y < h; y++) {
      blurLine(px, tmp, y * w, 1, w, r);
    }
    for (int x = 0; x < w; x++) {
      blurLine(tmp, px, x, w, h, r);
    }
  }

  /**
   * 알파 채널만 흐리게 합니다. 그림자에 씁니다.
   *
   * @param px 픽셀(알파만 의미 있음, 결과도 여기에 씁니다)
   * @param tmp 작업 배열
   * @param w 너비
   * @param h 높이
   * @param r 반경
   */
  public static void blurAlpha(int[] px, int[] tmp, int w, int h, int r) {
    for (int y = 0; y < h; y++) {
      alphaLine(px, tmp, y * w, 1, w, r);
    }
    for (int x = 0; x < w; x++) {
      alphaLine(tmp, px, x, w, h, r);
    }
  }

  /** start에서 step 간격으로 n개를 읽어 같은 위치의 dst에 평균을 씁니다. */
  private static void blurLine(int[] src, int[] dst, int start, int step, int n, int r) {
    int div = 2 * r + 1;
    int rs = 0;
    int gs = 0;
    int bs = 0;
    for (int i = -r; i <= r; i++) {
      int p = src[start + clamp(i, n) * step];
      rs += (p >> 16) & 255;
      gs += (p >> 8) & 255;
      bs += p & 255;
    }
    for (int i = 0; i < n; i++) {
      dst[start + i * step] = 0xFF000000 | (rs / div) << 16 | (gs / div) << 8 | bs / div;
      int out = src[start + Math.max(0, i - r) * step];
      int in = src[start + Math.min(n - 1, i + r + 1) * step];
      rs += ((in >> 16) & 255) - ((out >> 16) & 255);
      gs += ((in >> 8) & 255) - ((out >> 8) & 255);
      bs += (in & 255) - (out & 255);
    }
  }

  private static void alphaLine(int[] src, int[] dst, int start, int step, int n, int r) {
    int div = 2 * r + 1;
    int sum = 0;
    for (int i = -r; i <= r; i++) {
      sum += src[start + clamp(i, n) * step] >>> 24;
    }
    for (int i = 0; i < n; i++) {
      dst[start + i * step] = (sum / div) << 24;
      sum +=
          (src[start + Math.min(n - 1, i + r + 1) * step] >>> 24)
              - (src[start + Math.max(0, i - r) * step] >>> 24);
    }
  }

  private static int clamp(int i, int n) {
    return Math.max(0, Math.min(n - 1, i));
  }
}
