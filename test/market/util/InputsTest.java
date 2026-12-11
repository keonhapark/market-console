package market.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import market.error.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InputsTest {
  @Test
  void parseMoneyAcceptsCommasSpacesFullWidthAndCents() {
    assertEquals(0, new BigDecimal("12000").compareTo(Inputs.parseMoney("가격", " 12,000 ")));
    assertEquals(0, new BigDecimal("3000").compareTo(Inputs.parseMoney("가격", "３０００")));
    assertEquals(0, new BigDecimal("19.99").compareTo(Inputs.parseMoney("가격", "19.99")));
    assertEquals(0, BigDecimal.ZERO.compareTo(Inputs.parseMoney("가격", "0")));
    assertEquals(
        0, new BigDecimal("99999999.99").compareTo(Inputs.parseMoney("가격", "99,999,999.99")));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "1e10",
        "-1",
        "abc",
        "",
        "   ",
        "100000000",
        "1.234",
        "1,2,3.4.5",
        "12,5",
        "1,0000",
        "1 2",
        "5 0 0",
        ".5",
        "5.",
        "1234567890123",
        "NaN",
        "Infinity",
        "0x10",
        "+5"
      })
  void parseMoneyRejects(String raw) {
    ValidationException e =
        assertThrows(ValidationException.class, () -> Inputs.parseMoney("가격", raw));
    assertEquals("가격", e.field());
  }

  @Test
  void parseMoneyNormalizesScaleToTwo() {
    assertEquals(new BigDecimal("12000.00"), Inputs.parseMoney("가격", "12000"));
    assertEquals(new BigDecimal("1.00"), Inputs.parseMoney("가격", "1.000"));
    assertEquals(new BigDecimal("12.50"), Inputs.parseMoney("가격", "12.5"));
  }

  @Test
  void parseMoneyAcceptsFullWidthCommaAndNbsp() {
    assertEquals(new BigDecimal("12000.00"), Inputs.parseMoney("가격", "\u00A0１２，０００ "));
  }

  @Test
  void parseMoneyRejectsNull() {
    assertEquals(
        "가격", assertThrows(ValidationException.class, () -> Inputs.parseMoney("가격", null)).field());
  }

  @Test
  void parseQuantityAccepts() {
    assertEquals(7, Inputs.parseQuantity("재고", "7"));
    assertEquals(1000000, Inputs.parseQuantity("재고", "1,000,000"));
    assertEquals(5, Inputs.parseQuantity("재고", " ５ "));
  }

  @ParameterizedTest
  @ValueSource(strings = {"-3", "1.5", "1000001", "x", "", "99999999999", "1 0", "12,34", "1e3"})
  void parseQuantityRejects(String raw) {
    assertEquals(
        "재고",
        assertThrows(ValidationException.class, () -> Inputs.parseQuantity("재고", raw)).field());
  }

  @Test
  void parseIdRequiresPositive() {
    assertEquals(3, Inputs.parseId("ID", "3"));
    assertEquals(
        "ID", assertThrows(ValidationException.class, () -> Inputs.parseId("ID", "0")).field());
    assertEquals(
        "ID", assertThrows(ValidationException.class, () -> Inputs.parseId("ID", "-2")).field());
  }

  @Test
  void requireTextTrimsAndLimits() {
    assertEquals("노트북", Inputs.requireText("이름", "  노트북 ", 100));
    assertEquals(
        "이름",
        assertThrows(ValidationException.class, () -> Inputs.requireText("이름", "  ", 100)).field());
    String tooLong = "가".repeat(101);
    assertEquals(
        "이름",
        assertThrows(ValidationException.class, () -> Inputs.requireText("이름", tooLong, 100))
            .field());
    assertEquals("가".repeat(100), Inputs.requireText("이름", "가".repeat(100), 100));
  }

  @Test
  void requireTextTreatsInvisibleCharactersAsBlank() {
    for (String raw : new String[] {"\u00A0", "\u200B", "\uFEFF", " \u3000 "}) {
      assertThrows(ValidationException.class, () -> Inputs.requireText("이름", raw, 10), raw);
    }
    assertEquals("펜", Inputs.requireText("이름", "\u200B펜\u00A0", 10));
  }

  @Test
  void optionalTextReportsField() {
    assertEquals(
        "메모",
        assertThrows(ValidationException.class, () -> Inputs.optionalText("메모", "가".repeat(11), 10))
            .field());
  }

  @Test
  void optionalTextBlankIsNull() {
    assertNull(Inputs.optionalText("   ", 10));
    assertNull(Inputs.optionalText(null, 10));
    assertEquals("메모", Inputs.optionalText(" 메모 ", 10));
    assertThrows(ValidationException.class, () -> Inputs.optionalText("가".repeat(11), 10));
  }
}
