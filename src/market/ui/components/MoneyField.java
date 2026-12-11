package market.ui.components;

import com.formdev.flatlaf.FlatClientProperties;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import javax.swing.JLabel;
import javax.swing.JTextField;
import market.error.ValidationException;
import market.ui.theme.Fonts;
import market.util.Inputs;

/** 금액 입력칸입니다. "12,000", 전각 숫자 등은 {@link Inputs#parseMoney}가 받아들이고, 잘못된 값은 검증 예외가 됩니다. */
public class MoneyField extends JTextField {

  private static final long serialVersionUID = 1L;

  private final String field;

  /**
   * 금액 입력칸을 만듭니다.
   *
   * @param field 검증 예외에 쓸 필드 이름(예: price)
   */
  @SuppressWarnings("this-escape") // 생성 중 표시 속성만 정합니다
  public MoneyField(String field) {
    super(12);
    this.field = field;
    setHorizontalAlignment(TRAILING);
    setFont(Fonts.regular(14));
    putClientProperty(FlatClientProperties.STYLE, "margin:7,10,7,10; arc:10");
    putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "0");
    putClientProperty(FlatClientProperties.TEXT_FIELD_TRAILING_COMPONENT, new JLabel("원 "));
  }

  /**
   * 입력값을 금액으로 바꿉니다.
   *
   * @return 소수 둘째 자리까지의 금액
   * @throws ValidationException 숫자가 아니거나 범위를 벗어나면
   */
  public BigDecimal value() {
    return Inputs.parseMoney(field, getText());
  }

  /** 금액을 쉼표 형식으로 넣습니다(소수는 있을 때만 둘째 자리까지). null이면 비웁니다. */
  public void setValue(BigDecimal v) {
    setText(
        v == null
            ? ""
            : new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.KOREA))
                .format(v));
  }
}
