package market.ui.components;

import com.formdev.flatlaf.FlatClientProperties;
import javax.swing.JTextField;
import market.error.ValidationException;
import market.ui.theme.Fonts;
import market.util.Inputs;

/** 수량 입력칸입니다. 값은 {@link Inputs#parseQuantity}로 검증합니다. */
public class QuantityField extends JTextField {

  private static final long serialVersionUID = 1L;

  private final String field;

  /**
   * 수량 입력칸을 만듭니다.
   *
   * @param field 검증 예외에 쓸 필드 이름(예: quantity)
   */
  @SuppressWarnings("this-escape") // 생성 중 표시 속성만 정합니다
  public QuantityField(String field) {
    super(6);
    this.field = field;
    setHorizontalAlignment(TRAILING);
    setFont(Fonts.regular(14));
    putClientProperty(FlatClientProperties.STYLE, "margin:7,10,7,10; arc:10");
    putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "0");
  }

  /**
   * 입력값을 수량으로 바꿉니다.
   *
   * @return 수량
   * @throws ValidationException 정수가 아니거나 범위를 벗어나면
   */
  public int value() {
    return Inputs.parseQuantity(field, getText());
  }

  /** 수량을 넣습니다. */
  public void setValue(int v) {
    setText(Integer.toString(v));
  }
}
