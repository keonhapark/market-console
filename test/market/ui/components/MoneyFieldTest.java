package market.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import javax.swing.SwingUtilities;
import market.error.ValidationException;
import org.junit.jupiter.api.Test;

class MoneyFieldTest {

  @Test
  void parsesViaInputs() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      MoneyField m = new MoneyField("price");
      m.setText("12,000");
      assertEquals(new BigDecimal("12000.00"), m.value());
      m.setText(" 1500.5 ");
      assertEquals(new BigDecimal("1500.50"), m.value());
      m.setText("-3");
      ValidationException e = assertThrows(ValidationException.class, m::value);
      assertEquals("price", e.field());
      m.setValue(new BigDecimal("34000.00"));
      assertEquals("34,000", m.getText());
    });
  }

  @Test
  void quantityParsesViaInputs() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      QuantityField q = new QuantityField("quantity");
      q.setText("12");
      assertEquals(12, q.value());
      q.setText("1.5");
      assertEquals("quantity", assertThrows(ValidationException.class, q::value).field());
    });
  }
}
