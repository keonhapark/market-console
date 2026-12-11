package market.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class FormatsTest {

  @Test
  void wonKeepsStoredValueWithoutRounding() {
    assertEquals("₩12,000", Formats.won(new BigDecimal("12000.00")));
    assertEquals("₩12,000.50", Formats.won(new BigDecimal("12000.50")));
    assertEquals("₩12,000.50", Formats.won(new BigDecimal("12000.5")));
    assertEquals("₩0.05", Formats.won(new BigDecimal("0.05")));
    assertEquals("₩12,000.55", Formats.won(new BigDecimal("12000.55")));
    assertEquals("-₩1,500.25", Formats.won(new BigDecimal("-1500.25")));
    assertEquals("₩0", Formats.won(BigDecimal.ZERO));
    assertEquals("₩120,000", Formats.won(new BigDecimal("1.2E+5")));
    assertEquals("—", Formats.won((BigDecimal) null));
  }

  @Test
  void doubleUsesSameRuleAndDropsFloatNoise() {
    assertEquals("₩12,840,000", Formats.won(12_840_000d));
    assertEquals("₩12,000.50", Formats.won(12000.5));
    assertEquals("₩0.30", Formats.won(0.1 + 0.2));
    assertEquals("-₩1,500", Formats.won(-1500d));
    assertEquals("₩0", Formats.won(Double.NaN));
  }

  @Test
  void amountHasNoSymbolAndIgnoresDefaultLocale() {
    Locale before = Locale.getDefault();
    Locale.setDefault(Locale.GERMANY);
    try {
      assertEquals("12,000.50", Formats.amount(new BigDecimal("12000.50")));
      assertEquals("12,000", Formats.amount(new BigDecimal("12000.00")));
      assertEquals("", Formats.amount(null));
    } finally {
      Locale.setDefault(before);
    }
  }
}
