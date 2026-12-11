package market.ui.pages.orders;

import java.awt.CardLayout;
import javax.swing.JComponent;
import javax.swing.JPanel;
import market.ui.components.EmptyState;
import market.ui.components.Ui;

/** 본문과 오류 상태(재시도 단추)를 갈아 끼우는 틀입니다. 불러오기에 실패해도 빈 화면이 남지 않게 합니다. */
public final class RetryPanel extends JPanel {
  private static final long serialVersionUID = 1L;

  private final CardLayout cards = new CardLayout();
  private final JPanel errorHolder = new JPanel(new java.awt.BorderLayout());

  /**
   * 본문을 감쌉니다.
   *
   * @param content 정상일 때 보일 본문
   */
  public RetryPanel(JComponent content) {
    setLayout(cards);
    setOpaque(false);
    errorHolder.setOpaque(false);
    add(content, "content");
    add(errorHolder, "error");
  }

  /** 본문을 보입니다. */
  public void showContent() {
    cards.show(this, "content");
  }

  /**
   * 오류 상태를 보입니다.
   *
   * @param error 실패 원인
   * @param retry 다시 시도 동작
   */
  public void showError(Throwable error, Runnable retry) {
    errorHolder.removeAll();
    errorHolder.add(
        new EmptyState("triangle-alert", "불러오지 못했습니다", Ui.messageFor(error))
            .withAction("다시 시도", retry));
    errorHolder.revalidate();
    errorHolder.repaint();
    cards.show(this, "error");
  }
}
