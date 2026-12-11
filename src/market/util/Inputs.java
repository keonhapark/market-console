package market.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;
import market.error.ValidationException;

/** 사용자가 입력한 문자열을 검증하고 변환합니다. 실패하면 항상 ValidationException을 던집니다. */
public final class Inputs {
  /** DECIMAL(10,2)에 들어가는 최대 금액. */
  public static final BigDecimal MAX_MONEY = new BigDecimal("99999999.99");

  /** 수량 최대값. */
  public static final int MAX_QUANTITY = 1_000_000;

  /** 숫자 형식: 정수부는 쉼표 없이 쓰거나 세 자리마다 쉼표, 소수부는 선택. */
  private static final Pattern NUMBER = Pattern.compile("(\\d+|\\d{1,3}(,\\d{3})+)(\\.\\d+)?");

  private static final Pattern WHOLE = Pattern.compile("\\d+|\\d{1,3}(,\\d{3})+");

  /** 정규화 때 지우는 보이지 않는 문자: 폭 없는 공백(U+200B)과 BOM(U+FEFF). */
  private static final Pattern INVISIBLE = Pattern.compile("[\\x{200B}\\x{FEFF}]");

  private Inputs() {}

  /**
   * 금액을 읽습니다. 앞뒤 공백, 세 자리 쉼표, 전각 숫자를 허용하고 지수 표기와 음수는 거부합니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @return 0 이상 99,999,999.99 이하, scale 2인 금액
   */
  public static BigDecimal parseMoney(String field, String raw) {
    String s = normalizeNumber(field, raw);
    if (!NUMBER.matcher(s).matches()) {
      throw new ValidationException(field, field + "에는 0 이상의 숫자를 입력해 주세요(예: 12,000)");
    }
    BigDecimal v = new BigDecimal(s.replace(",", ""));
    if (v.stripTrailingZeros().scale() > 2) {
      throw new ValidationException(field, field + "은(는) 소수점 둘째 자리까지 입력할 수 있습니다");
    }
    if (v.compareTo(MAX_MONEY) > 0) {
      throw new ValidationException(field, field + "은(는) 99,999,999.99 이하로 입력해 주세요");
    }
    // DB의 DECIMAL(10,2)에서 읽은 값과 equals로 비교할 수 있도록 scale을 2로 맞춥니다.
    return v.setScale(2, RoundingMode.UNNECESSARY);
  }

  /**
   * 수량을 읽습니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @return 0 이상 1,000,000 이하의 정수
   */
  public static int parseQuantity(String field, String raw) {
    BigDecimal v = parseWhole(field, raw);
    if (v.compareTo(BigDecimal.valueOf(MAX_QUANTITY)) > 0) {
      throw new ValidationException(field, field + "은(는) 1,000,000 이하로 입력해 주세요");
    }
    return v.intValueExact();
  }

  /**
   * ID를 읽습니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @return 1 이상의 ID
   */
  public static int parseId(String field, String raw) {
    BigDecimal v = parseWhole(field, raw);
    if (v.signum() <= 0 || v.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
      throw new ValidationException(field, field + "에는 1 이상의 번호를 입력해 주세요");
    }
    return v.intValueExact();
  }

  /**
   * 필수 문자열을 읽습니다. 앞뒤 공백과 보이지 않는 문자를 지우고 빈 값과 너무 긴 값을 거부합니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @param maxLen 최대 글자 수
   * @return 다듬은 문자열
   */
  public static String requireText(String field, String raw, int maxLen) {
    String s = clean(raw);
    if (s.isEmpty()) {
      throw new ValidationException(field, field + "을(를) 입력해 주세요");
    }
    checkLength(field, s, maxLen);
    return s;
  }

  /**
   * 선택 문자열을 읽습니다. 비어 있으면 null을 돌려줍니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @param maxLen 최대 글자 수
   * @return 다듬은 문자열 또는 null
   */
  public static String optionalText(String field, String raw, int maxLen) {
    String s = clean(raw);
    if (s.isEmpty()) {
      return null;
    }
    checkLength(field, s, maxLen);
    return s;
  }

  /**
   * 선택 문자열을 읽습니다. 오류의 field는 "입력값"입니다. 가능하면 field를 받는 판을 씁니다.
   *
   * @param raw 입력 문자열
   * @param maxLen 최대 글자 수
   * @return 다듬은 문자열 또는 null
   */
  public static String optionalText(String raw, int maxLen) {
    return optionalText("입력값", raw, maxLen);
  }

  /** 보이지 않는 문자를 지우고 앞뒤의 모든 유니코드 공백(줄 바꿈 없는 공백 포함)을 지웁니다. */
  private static String clean(String raw) {
    if (raw == null) {
      return "";
    }
    return INVISIBLE.matcher(raw).replaceAll("").replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
  }

  private static void checkLength(String field, String s, int maxLen) {
    if (s.codePointCount(0, s.length()) > maxLen) {
      throw new ValidationException(field, field + "은(는) " + maxLen + "자 이하로 입력해 주세요");
    }
  }

  private static BigDecimal parseWhole(String field, String raw) {
    String s = normalizeNumber(field, raw);
    if (!WHOLE.matcher(s).matches()) {
      throw new ValidationException(field, field + "에는 0 이상의 정수를 입력해 주세요");
    }
    return new BigDecimal(s.replace(",", ""));
  }

  /** 앞뒤 공백을 지우고 전각 숫자·쉼표·마침표를 반각으로 바꿉니다. 숫자 사이의 공백은 그대로 두어 형식 오류가 되게 합니다. */
  private static String normalizeNumber(String field, String raw) {
    String t = clean(raw);
    if (t.isEmpty()) {
      throw new ValidationException(field, field + "을(를) 입력해 주세요");
    }
    StringBuilder b = new StringBuilder(t.length());
    for (int i = 0; i < t.length(); i++) {
      char ch = t.charAt(i);
      if (ch >= 0xFF10 && ch <= 0xFF19) {
        b.append((char) ('0' + (ch - 0xFF10)));
      } else if (ch == 0xFF0C) {
        b.append(',');
      } else if (ch == 0xFF0E) {
        b.append('.');
      } else {
        b.append(ch);
      }
    }
    return b.toString();
  }
}
