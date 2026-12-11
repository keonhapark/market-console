package market.ui;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * 화면 전체가 같이 쓰는 금액 표기입니다. 표, 입력칸, 차트 툴팁이 모두 이 규칙을 따릅니다.
 *
 * <ul>
 *   <li>반올림하지 않습니다. DB 값({@code DECIMAL(10,2)}) 그대로 보여 줍니다
 *   <li>정수면 소수 없이, 소수가 있으면 둘째 자리까지 씁니다: {@code 12000.00} → {@code ₩12,000}, {@code 12000.5} →
 *       {@code ₩12,000.50}
 *   <li>음수는 기호 앞에 붙입니다: {@code -₩1,500}
 *   <li>숫자 형식은 기본 로케일과 상관없이 한국식(쉼표 묶음, 점 소수)입니다
 * </ul>
 */
public final class Formats {

  /** double 금액이 의미 있는 자리수입니다(DB가 원 아래 둘째 자리까지 저장). */
  private static final int DOUBLE_SCALE = 2;

  private Formats() {}

  /**
   * 원화 기호를 붙인 금액입니다. 예: {@code ₩12,000}, {@code ₩12,000.50}, {@code -₩1,500}.
   *
   * @param v 금액(null이면 "—")
   * @return 표기
   */
  public static String won(BigDecimal v) {
    if (v == null) {
      return "—";
    }
    return (v.signum() < 0 ? "-₩" : "₩") + amount(v.abs());
  }

  /**
   * 차트처럼 double로 계산한 금액입니다. 부동소수 오차를 지우려고 DB 정밀도(원 아래 둘째 자리)까지만 보고, 그 밖에는 {@link #won(BigDecimal)}과
   * 같습니다. NaN·무한대는 0으로 봅니다.
   *
   * @param v 금액
   * @return 표기
   */
  public static String won(double v) {
    double finite = Double.isFinite(v) ? v : 0;
    return won(BigDecimal.valueOf(finite).setScale(DOUBLE_SCALE, RoundingMode.HALF_UP));
  }

  /**
   * 기호 없는 금액입니다(입력칸용). 예: {@code 12,000}, {@code 12,000.50}, {@code -1,500}.
   *
   * @param v 금액(null이면 빈 문자열)
   * @return 표기
   */
  public static String amount(BigDecimal v) {
    if (v == null) {
      return "";
    }
    BigDecimal plain = v.stripTrailingZeros();
    DecimalFormat f = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.KOREA));
    if (plain.scale() > 0) {
      // 소수가 있으면 둘째 자리까지 맞춰 씁니다(12000.5 → 12,000.50). 그보다 긴 값은 자르지 않습니다.
      f.setMinimumFractionDigits(2);
      f.setMaximumFractionDigits(Math.max(2, plain.scale()));
    }
    f.setRoundingMode(RoundingMode.UNNECESSARY);
    return f.format(plain);
  }
}
