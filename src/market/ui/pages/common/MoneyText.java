package market.ui.pages.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** 금액을 ₩과 천 단위 구분으로 씁니다. 정수로 반올림하지 않고, 소수 부분이 있으면 둘째 자리까지 보여 줍니다. */
public final class MoneyText {
  private MoneyText() {}

  /**
   * 금액 문자열을 만듭니다.
   *
   * @param v 금액
   * @return 예: ₩24,500 또는 ₩19.99
   */
  public static String won(BigDecimal v) {
    BigDecimal two = v.setScale(2, RoundingMode.HALF_UP);
    boolean whole = two.remainder(BigDecimal.ONE).signum() == 0;
    String body = String.format(Locale.KOREA, whole ? "%,.0f" : "%,.2f", two.abs());
    return (two.signum() < 0 ? "-₩" : "₩") + body;
  }

  /**
   * 개수를 천 단위 구분으로 씁니다.
   *
   * @param v 개수
   * @return 예: 1,234
   */
  public static String count(long v) {
    return String.format(Locale.KOREA, "%,d", v);
  }
}
