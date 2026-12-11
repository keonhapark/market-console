package market.ui.theme;

import java.awt.Color;

/** 색 대비(WCAG)와 색 차이(CIE76 ΔE) 계산입니다. */
public final class ColorMath {

  private ColorMath() {}

  /** WCAG 2.x 상대 휘도(0~1)를 돌려줍니다. */
  public static double luminance(Color c) {
    return 0.2126 * linear(c.getRed())
        + 0.7152 * linear(c.getGreen())
        + 0.0722 * linear(c.getBlue());
  }

  /** 두 색의 WCAG 대비(1~21)를 돌려줍니다. */
  public static double contrast(Color a, Color b) {
    double la = luminance(a);
    double lb = luminance(b);
    return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
  }

  /** CIELAB 공간의 유클리드 거리(CIE76 ΔE)를 돌려줍니다. 2.3 정도면 눈으로 겨우 구분합니다. */
  public static double deltaE(Color a, Color b) {
    double[] la = lab(a);
    double[] lb = lab(b);
    double dl = la[0] - lb[0];
    double da = la[1] - lb[1];
    double db = la[2] - lb[2];
    return Math.sqrt(dl * dl + da * da + db * db);
  }

  /** 색을 #RRGGBB 문자열로 돌려줍니다. */
  public static String hex(Color c) {
    return String.format("#%06X", c.getRGB() & 0xFFFFFF);
  }

  private static double linear(int channel) {
    double v = channel / 255.0;
    return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
  }

  private static double[] lab(Color c) {
    double r = linear(c.getRed());
    double g = linear(c.getGreen());
    double b = linear(c.getBlue());
    // sRGB → XYZ(D65), 백색점으로 나눈 값
    double x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047;
    double y = 0.2126 * r + 0.7152 * g + 0.0722 * b;
    double z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883;
    double fx = labF(x);
    double fy = labF(y);
    double fz = labF(z);
    return new double[] {116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)};
  }

  private static double labF(double t) {
    return t > 216.0 / 24389 ? Math.cbrt(t) : (24389.0 / 27 * t + 16) / 116;
  }
}
