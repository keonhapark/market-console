package market.ui.pages.common;

import java.math.BigDecimal;
import market.error.ValidationException;
import market.util.Inputs;

/** 폼 입력을 읽습니다. 오류 문구에는 한글 이름을 쓰고, field에는 FormField의 이름을 담아 해당 칸 아래에 보이게 합니다. */
public final class FormInputs {
  private FormInputs() {}

  /**
   * 금액을 읽습니다.
   *
   * @param field 폼 칸 이름
   * @param label 사용자에게 보일 이름
   * @param raw 입력 문자열
   * @return 금액
   */
  public static BigDecimal money(String field, String label, String raw) {
    try {
      return Inputs.parseMoney(label, raw);
    } catch (ValidationException e) {
      throw new ValidationException(field, e.getMessage(), e);
    }
  }

  /**
   * 수량을 읽습니다.
   *
   * @param field 폼 칸 이름
   * @param label 사용자에게 보일 이름
   * @param raw 입력 문자열
   * @return 수량
   */
  public static int quantity(String field, String label, String raw) {
    try {
      return Inputs.parseQuantity(label, raw);
    } catch (ValidationException e) {
      throw new ValidationException(field, e.getMessage(), e);
    }
  }
}
