package market.util;

import java.math.BigDecimal;
import java.util.regex.Pattern;
import market.error.ValidationException;

/** 사용자가 입력한 문자열을 검증하고 변환합니다. 실패하면 항상 ValidationException을 던집니다. */
public final class Inputs {
  /** DECIMAL(10,2)에 들어가는 최대 금액. */
  public static final BigDecimal MAX_MONEY = new BigDecimal("99999999.99");

  /** 수량 최대값. */
  public static final int MAX_QUANTITY = 1_000_000;

  private static final Pattern MONEY = Pattern.compile("\\d{1,12}(\\.\\d{1,2})?");
  private static final Pattern MONEY_TOO_PRECISE = Pattern.compile("\\d{1,12}\\.\\d{3,}");
  private static final Pattern DIGITS = Pattern.compile("\\d{1,10}");

  private Inputs() {}

  /**
   * 금액을 읽습니다. 앞뒤 공백, 천 단위 쉼표, 전각 숫자를 허용하고 지수 표기와 음수는 거부합니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @return 0 이상 99,999,999.99 이하, 소수점 둘째 자리까지의 금액
   */
  public static BigDecimal parseMoney(String field, String raw) {
    String s = normalizeNumber(field, raw);
    if (MONEY_TOO_PRECISE.matcher(s).matches()) {
      throw new ValidationException(field, field + "은(는) 소수점 둘째 자리까지 입력할 수 있습니다");
    }
    if (!MONEY.matcher(s).matches()) {
      throw new ValidationException(field, field + "에는 0 이상의 숫자를 입력해 주세요");
    }
    BigDecimal v = new BigDecimal(s);
    if (v.compareTo(MAX_MONEY) > 0) {
      throw new ValidationException(field, field + "은(는) 99,999,999.99 이하로 입력해 주세요");
    }
    return v;
  }

  /**
   * 수량을 읽습니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @return 0 이상 1,000,000 이하의 정수
   */
  public static int parseQuantity(String field, String raw) {
    long v = parseWhole(field, raw);
    if (v > MAX_QUANTITY) {
      throw new ValidationException(field, field + "은(는) 1,000,000 이하로 입력해 주세요");
    }
    return (int) v;
  }

  /**
   * ID를 읽습니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @return 1 이상의 ID
   */
  public static int parseId(String field, String raw) {
    long v = parseWhole(field, raw);
    if (v < 1 || v > Integer.MAX_VALUE) {
      throw new ValidationException(field, field + "에는 1 이상의 번호를 입력해 주세요");
    }
    return (int) v;
  }

  /**
   * 필수 문자열을 읽습니다. 앞뒤 공백을 지우고 빈 값과 너무 긴 값을 거부합니다.
   *
   * @param field 입력 항목 이름
   * @param raw 입력 문자열
   * @param maxLen 최대 글자 수
   * @return 다듬은 문자열
   */
  public static String requireText(String field, String raw, int maxLen) {
    String s = raw == null ? "" : raw.strip();
    if (s.isEmpty()) {
      throw new ValidationException(field, field + "을(를) 입력해 주세요");
    }
    checkLength(field, s, maxLen);
    return s;
  }

  /**
   * 선택 문자열을 읽습니다. 비어 있으면 null을 돌려줍니다.
   *
   * @param raw 입력 문자열
   * @param maxLen 최대 글자 수
   * @return 다듬은 문자열 또는 null
   */
  public static String optionalText(String raw, int maxLen) {
    String s = raw == null ? "" : raw.strip();
    if (s.isEmpty()) {
      return null;
    }
    checkLength("입력값", s, maxLen);
    return s;
  }

  private static void checkLength(String field, String s, int maxLen) {
    if (s.codePointCount(0, s.length()) > maxLen) {
      throw new ValidationException(field, field + "은(는) " + maxLen + "자 이하로 입력해 주세요");
    }
  }

  private static long parseWhole(String field, String raw) {
    String s = normalizeNumber(field, raw);
    if (!DIGITS.matcher(s).matches()) {
      throw new ValidationException(field, field + "에는 0 이상의 정수를 입력해 주세요");
    }
    return Long.parseLong(s);
  }

  /** 전각 숫자·쉼표·마침표를 반각으로 바꾸고, 공백과 천 단위 쉼표를 지웁니다. */
  private static String normalizeNumber(String field, String raw) {
    if (raw == null) {
      throw new ValidationException(field, field + "을(를) 입력해 주세요");
    }
    StringBuilder b = new StringBuilder(raw.length());
    for (int i = 0; i < raw.length(); i++) {
      char ch = raw.charAt(i);
      if (ch >= '０' && ch <= '９') {
        b.append((char) ('0' + (ch - '０')));
      } else if (ch == '．') {
        b.append('.');
      } else if (ch == ',' || ch == '，' || Character.isWhitespace(ch) || ch == ' ') {
        continue;
      } else {
        b.append(ch);
      }
    }
    if (b.length() == 0) {
      throw new ValidationException(field, field + "을(를) 입력해 주세요");
    }
    return b.toString();
  }
}
