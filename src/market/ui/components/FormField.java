package market.ui.components;

import java.awt.BorderLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;

/**
 * 이름표·입력·오류 문구를 세로로 묶은 폼 한 줄입니다. name은 {@link market.error.ValidationException#field()}와 같은 값을 써서,
 * {@link FormDialog}가 오류를 해당 줄에 표시할 수 있게 합니다.
 */
public class FormField extends JPanel {

  private static final long serialVersionUID = 1L;

  private final String name;
  private final JComponent input;
  private final JLabel errorLabel = new JLabel();
  private String error;

  /**
   * 폼 한 줄을 만듭니다.
   *
   * @param name 필드 이름(검증 예외의 field와 같게)
   * @param label 화면에 보이는 이름표
   * @param input 입력 컴포넌트
   */
  @SuppressWarnings("this-escape") // 생성 중 자식 배치만 합니다
  public FormField(String name, String label, JComponent input) {
    super(new BorderLayout(0, 6));
    this.name = name;
    this.input = input;
    setOpaque(false);
    JLabel l = new JLabel(label);
    l.setFont(Fonts.semibold(12));
    l.setForeground(Theme.tokens().textMuted());
    l.setLabelFor(input);
    errorLabel.setFont(Fonts.regular(12));
    errorLabel.setVisible(false);
    add(l, BorderLayout.NORTH);
    add(input, BorderLayout.CENTER);
    add(errorLabel, BorderLayout.SOUTH);
  }

  @Override
  public java.awt.Dimension getMaximumSize() {
    // BoxLayout 안에서 세로로 늘어나지 않게 합니다.
    return new java.awt.Dimension(Integer.MAX_VALUE, getPreferredSize().height);
  }

  /** 필드 이름입니다. */
  public String name() {
    return name;
  }

  /** 입력 컴포넌트입니다. */
  public JComponent input() {
    return input;
  }

  /** 지금 표시 중인 오류 문구입니다. 없으면 null입니다. */
  public String error() {
    return error;
  }

  /** 입력 아래에 오류 문구를 표시하고 입력 테두리를 위험색으로 바꿉니다. */
  public void setError(String message) {
    this.error = message;
    errorLabel.setText(message);
    errorLabel.setForeground(Theme.tokens().danger());
    errorLabel.setVisible(message != null);
    input.putClientProperty("JComponent.outline", message == null ? null : "error");
    revalidate();
    repaint();
  }

  /** 오류 표시를 지웁니다. */
  public void clearError() {
    setError(null);
  }
}
