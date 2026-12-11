package market.ui.components;

import java.awt.Component;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import market.ui.theme.Fonts;
import market.ui.theme.Icons;
import market.ui.theme.Theme;

/** 데이터가 없을 때 보여 주는 안내입니다(아이콘, 제목, 설명, 선택적인 버튼). */
public class EmptyState extends JPanel {

  private static final long serialVersionUID = 1L;

  private final String title;

  /**
   * 빈 상태 안내를 만듭니다.
   *
   * @param iconName Lucide 아이콘 이름
   * @param title 제목(예: "주문이 없습니다")
   * @param description 설명(다음에 할 일)
   */
  @SuppressWarnings("this-escape") // 생성 중 자식 배치만 합니다
  public EmptyState(String iconName, String title, String description) {
    this.title = title;
    setOpaque(false);
    setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    JLabel icon = new JLabel(Icons.get(iconName, 40, Theme.tokens().textMuted()));
    JLabel t = new JLabel(title);
    t.setFont(Fonts.semibold(15));
    JLabel d =
        new JLabel("<html><div style='text-align:center'>" + escape(description) + "</div></html>");
    d.setFont(Fonts.regular(13));
    d.setForeground(Theme.tokens().textMuted());
    d.setHorizontalAlignment(SwingConstants.CENTER);
    add(Box.createVerticalGlue());
    for (JLabel l : new JLabel[] {icon, t, d}) {
      l.setAlignmentX(Component.CENTER_ALIGNMENT);
      add(l);
      add(Box.createVerticalStrut(8));
    }
    add(Box.createVerticalGlue());
  }

  /** 제목입니다. */
  public String title() {
    return title;
  }

  /** 아래에 동작 버튼을 하나 더합니다(예: "새 상품"). */
  public EmptyState withAction(String label, Runnable action) {
    Button b = new Button(label, ButtonKind.SECONDARY);
    b.setAlignmentX(Component.CENTER_ALIGNMENT);
    b.addActionListener(e -> action.run());
    add(b, getComponentCount() - 1);
    return this;
  }

  private static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
