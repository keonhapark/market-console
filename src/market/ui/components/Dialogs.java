package market.ui.components;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import market.ui.theme.Theme;

/** 대화상자 공통 틀입니다(여백, 버튼 줄, Esc로 닫기). */
final class Dialogs {

  private Dialogs() {}

  /**
   * 본문과 버튼 줄로 모달 대화상자를 만듭니다. 크기는 내용에 맞추고 parent 가운데에 둡니다. Esc와 창 닫기 단추는 바로 닫지 않고 onCancel을 부릅니다(저장
   * 중에는 무시할 수 있도록).
   */
  static JDialog modal(
      Component parent, String title, Runnable onCancel, JComponent body, JComponent... buttons) {
    Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
    if (owner == null && parent instanceof Window w) {
      owner = w;
    }
    JDialog d = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
    JPanel root = new JPanel(new BorderLayout(0, 20));
    int pad = Theme.tokens().space5() + 4;
    root.setBorder(BorderFactory.createEmptyBorder(pad, pad, pad, pad));
    root.setBackground(Theme.tokens().surface());
    root.add(body, BorderLayout.CENTER);
    JPanel row = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
    row.setOpaque(false);
    for (JComponent b : buttons) {
      row.add(b);
    }
    root.add(row, BorderLayout.SOUTH);
    root.registerKeyboardAction(
        e -> onCancel.run(),
        KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
        JComponent.WHEN_IN_FOCUSED_WINDOW);
    d.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    d.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent e) {
            onCancel.run();
          }
        });
    d.setContentPane(root);
    d.setResizable(false);
    d.pack();
    d.setLocationRelativeTo(owner);
    return d;
  }
}
