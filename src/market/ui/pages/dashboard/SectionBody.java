package market.ui.pages.dashboard;

import java.awt.CardLayout;
import java.awt.Dimension;
import javax.swing.JComponent;
import javax.swing.JPanel;
import market.ui.components.EmptyState;

/** 카드 안 본문의 네 상태(내용, 불러오는 중, 빈 데이터, 오류)를 바꿔 보여 줍니다. 오류에는 다시 시도 단추가 있습니다. */
final class SectionBody extends JPanel {
  private static final long serialVersionUID = 1L;

  private static final String CONTENT = "content";
  private static final String LOADING = "loading";
  private static final String EMPTY = "empty";
  private static final String ERROR = "error";

  private final CardLayout deck = new CardLayout();
  private final JComponent content;
  private String state = LOADING;

  SectionBody(JComponent content, EmptyState empty, Runnable retry) {
    super();
    this.content = content;
    setLayout(deck);
    setOpaque(false);
    add(content, CONTENT);
    add(new EmptyState("refresh-cw", "불러오는 중입니다", "잠시만 기다려 주세요"), LOADING);
    add(empty, EMPTY);
    add(
        new EmptyState("triangle-alert", "불러오지 못했습니다", "데이터베이스 연결을 확인해 주세요")
            .withAction("다시 시도", retry),
        ERROR);
    deck.show(this, LOADING);
  }

  String state() {
    return state;
  }

  void showContent() {
    show(CONTENT);
  }

  void showEmpty() {
    show(EMPTY);
  }

  void showError() {
    show(ERROR);
  }

  private void show(String next) {
    state = next;
    deck.show(this, next);
    revalidate();
    repaint();
  }

  /** 상태가 바뀌어도 카드 높이가 흔들리지 않도록 내용의 선호 높이를 기준으로 삼되, 안내 문구가 잘리지 않는 최소 높이를 둡니다. */
  @Override
  public Dimension getPreferredSize() {
    Dimension d = content.getPreferredSize();
    return new Dimension(d.width, Math.max(d.height, 220));
  }
}
