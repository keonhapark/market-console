package market.ui.components;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;

/** 예/아니오를 묻는 모달 대화상자입니다. */
public final class ConfirmDialog {

  private ConfirmDialog() {}

  /**
   * 확인을 묻습니다. 위험한 동작이면 확인 버튼이 위험색이고, 처음 초점은 취소 버튼에 있습니다. Esc나 창 닫기는 취소입니다.
   *
   * @param parent 기준 컴포넌트(가운데 정렬과 소유 창)
   * @param title 제목
   * @param message 설명(여러 줄이면 \n)
   * @param confirmLabel 확인 버튼 글자(예: "삭제")
   * @param danger 되돌릴 수 없는 동작이면 true
   * @return 확인을 눌렀으면 true. 화면이 없는 환경에서는 언제나 false
   */
  public static boolean confirm(
      Component parent, String title, String message, String confirmLabel, boolean danger) {
    if (GraphicsEnvironment.isHeadless()) {
      return false;
    }
    boolean[] result = {false};
    JPanel body = new JPanel(new BorderLayout(0, 8));
    body.setOpaque(false);
    JLabel t = new JLabel(title);
    t.setFont(Fonts.semibold(17));
    JLabel m = new JLabel("<html>" + escape(message).replace("\n", "<br>") + "</html>");
    m.setFont(Fonts.regular(14));
    m.setForeground(Theme.tokens().textMuted());
    body.add(t, BorderLayout.NORTH);
    body.add(m, BorderLayout.CENTER);
    Button cancel = new Button("취소", ButtonKind.SECONDARY);
    Button ok = new Button(confirmLabel, danger ? ButtonKind.DANGER : ButtonKind.PRIMARY);
    JDialog[] holder = new JDialog[1];
    JDialog d = Dialogs.modal(parent, title, () -> holder[0].dispose(), body, cancel, ok);
    holder[0] = d;
    cancel.addActionListener(e -> d.dispose());
    ok.addActionListener(e -> {
      result[0] = true;
      d.dispose();
    });
    if (danger) {
      cancel.requestFocusInWindow();
    } else {
      d.getRootPane().setDefaultButton(ok);
    }
    d.setVisible(true);
    return result[0];
  }

  static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
