package market.ui.pages.common;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import javax.swing.JComponent;
import javax.swing.JPanel;
import market.ui.components.EmptyState;
import market.ui.components.Ui;

/** 본문과 오류 상태(재시도 버튼)를 바꿔 보여 줍니다. DB 오류가 나도 화면이 비어 보이지 않게 합니다. */
public final class LoadPanel {
  private static final String CONTENT = "content";
  private static final String ERROR = "error";

  private final CardLayout cards = new CardLayout();
  private final JPanel view = new JPanel(cards);
  private final JPanel errorHolder = new JPanel(new BorderLayout());
  private final Runnable retry;
  private boolean failed;

  /**
   * 만듭니다.
   *
   * @param content 정상일 때의 본문
   * @param retry 다시 시도 버튼이 부를 작업
   */
  public LoadPanel(JComponent content, Runnable retry) {
    this.retry = retry;
    view.setOpaque(false);
    errorHolder.setOpaque(false);
    view.add(content, CONTENT);
    view.add(errorHolder, ERROR);
  }

  /** 화면에 넣을 컴포넌트입니다. */
  public JComponent view() {
    return view;
  }

  /** 본문을 보여 줍니다. */
  public void showContent() {
    failed = false;
    cards.show(view, CONTENT);
  }

  /**
   * 오류 상태를 보여 줍니다.
   *
   * @param cause 불러오기 실패 원인
   */
  public void showError(Throwable cause) {
    failed = true;
    errorHolder.removeAll();
    errorHolder.add(
        new EmptyState("triangle-alert", "불러오지 못했습니다", Ui.messageFor(cause))
            .withAction("다시 시도", retry),
        BorderLayout.CENTER);
    errorHolder.revalidate();
    cards.show(view, ERROR);
  }

  /** 지금 오류 상태를 보여 주는지 알려 줍니다. */
  public boolean isError() {
    return failed;
  }
}
