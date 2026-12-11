package market.ui.glass;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 둥근 사각형 유리의 가장자리 굴절 방향과 세기입니다. 픽셀마다 바깥 방향 단위 벡터(nx, ny)와 변위 크기(mag, 출력 px)를 담습니다.
 *
 * <p>부호 거리 함수(SDF)로 가장자리까지의 거리를 구하고, 볼록한 유리 단면 {@code 1 − √(1 − t²)}로 가장자리에 가까울수록 급하게 휘게 합니다. 만드는
 * 비용이 크므로 (크기, 반경, 배율, 세기)를 키로 최근 것 몇 개를 캐시합니다.
 */
final class DisplacementMap {

  /** 캐시할 맵 수입니다. 화면에 동시에 뜨는 유리 수보다 넉넉하게 둡니다. */
  private static final int CACHE_SIZE = 16;

  /** 굴절이 일어나는 띠의 폭은 반경의 이 배수입니다. */
  private static final double BEZEL_FACTOR = 1.2;

  private static final Map<Key, DisplacementMap> CACHE =
      new LinkedHashMap<>(CACHE_SIZE, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, DisplacementMap> eldest) {
          return size() > CACHE_SIZE;
        }
      };

  final int width;
  final int height;
  final float[] nx;
  final float[] ny;
  final float[] mag;

  private DisplacementMap(int width, int height) {
    this.width = width;
    this.height = height;
    this.nx = new float[width * height];
    this.ny = new float[width * height];
    this.mag = new float[width * height];
  }

  private record Key(int w, int h, double radius, double scale, double strength) {}

  /**
   * 맵을 캐시에서 꺼내거나 새로 만듭니다.
   *
   * @param w 논리 너비
   * @param h 논리 높이
   * @param radius 모서리 반경(논리 px)
   * @param scale 화면 배율
   * @param strength 최대 변위(논리 px)
   */
  static DisplacementMap get(int w, int h, double radius, double scale, double strength) {
    Key key = new Key(w, h, radius, scale, strength);
    synchronized (CACHE) {
      return CACHE.computeIfAbsent(key, k -> build(w, h, radius, scale, strength));
    }
  }

  /** 테스트용: 지금 캐시에 든 맵 수입니다. */
  static int cachedCount() {
    synchronized (CACHE) {
      return CACHE.size();
    }
  }

  private static DisplacementMap build(int w, int h, double radius, double scale, double strength) {
    int pw = (int) Math.ceil(w * scale);
    int ph = (int) Math.ceil(h * scale);
    DisplacementMap m = new DisplacementMap(pw, ph);
    double r = Math.min(radius, Math.min(w, h) / 2.0);
    double hw = w / 2.0;
    double hh = h / 2.0;
    double bezel = Math.max(1, Math.min(Math.max(r, 8) * BEZEL_FACTOR, Math.min(w, h) / 2.0));
    double safe = Math.max(r, bezel);
    for (int y = 0; y < ph; y++) {
      double py = (y + 0.5) / scale - hh;
      boolean skipY = Math.abs(py) <= hh - safe;
      for (int x = 0; x < pw; x++) {
        double px = (x + 0.5) / scale - hw;
        if (skipY && Math.abs(px) <= hw - safe) {
          continue;
        }
        double d = -sdf(px, py, hw, hh, r);
        if (d >= 0 && d < bezel) {
          m.fill(y * pw + x, px, py, hw, hh, r, 1 - d / bezel, strength * scale);
        }
      }
    }
    return m;
  }

  /** 한 픽셀의 방향과 크기를 채웁니다. t는 가장자리에서 1, 띠 안쪽 끝에서 0입니다. */
  private void fill(
      int i, double px, double py, double hw, double hh, double r, double t, double maxPx) {
    mag[i] = (float) (maxPx * (1 - Math.sqrt(1 - t * t)));
    double e = 0.5;
    double gx = sdf(px + e, py, hw, hh, r) - sdf(px - e, py, hw, hh, r);
    double gy = sdf(px, py + e, hw, hh, r) - sdf(px, py - e, hw, hh, r);
    double len = Math.hypot(gx, gy);
    if (len > 0) {
      nx[i] = (float) (gx / len);
      ny[i] = (float) (gy / len);
    }
  }

  /** 중심 기준 둥근 사각형의 부호 거리입니다(안쪽이 음수). */
  static double sdf(double px, double py, double hw, double hh, double r) {
    double qx = Math.abs(px) - (hw - r);
    double qy = Math.abs(py) - (hh - r);
    double outside = Math.hypot(Math.max(qx, 0), Math.max(qy, 0));
    double inside = Math.min(Math.max(qx, qy), 0);
    return outside + inside - r;
  }
}
