package market.ui.components;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;
import javax.swing.BoxLayout;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import market.error.ValidationException;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;

/**
 * 입력 폼 대화상자입니다. {@link FormField}를 넣고 {@link #showDialog}로 띄웁니다. 저장을 누르면 onSubmit(검증과 저장)을 백그라운드에서
 * 실행하고, 그 사이 버튼은 잠깁니다.
 *
 * <ul>
 *   <li>성공하면 결과를 돌려주고 닫힙니다.
 *   <li>{@link ValidationException}이면 같은 이름의 FormField 아래에 문구를 표시하고 열어 둡니다. 그런 필드가 없으면 폼 위쪽에 표시합니다.
 *   <li>그 밖의 예외도 폼 위쪽에 표시하고 열어 둡니다({@link Ui#messageFor} 문구).
 * </ul>
 *
 * <p>onSubmit은 백그라운드 스레드에서 불리므로 텍스트 칸(getText, {@link MoneyField#value()} 등)만 읽습니다. 콤보 상자나 체크 상자처럼
 * 다른 Swing 상태가 필요하면 저장 버튼을 누르기 전에 EDT에서 값을 담아 둡니다. 저장하는 동안 입력 칸은 잠깁니다.
 *
 * @param <R> 저장 결과 타입
 */
public class FormDialog<R> extends JPanel {

  private static final long serialVersionUID = 1L;

  private final String title;
  private final transient Function<FormDialog<R>, R> onSubmit;
  private final transient List<FormField> fields = new ArrayList<>();
  private final JPanel form = new JPanel();
  private final JLabel formError = new JLabel();
  private final Button saveButton;
  private final Button cancelButton = new Button("취소", ButtonKind.SECONDARY);
  private transient JDialog dialog;
  private transient R result;
  private boolean busy;
  private boolean saved;

  /**
   * 폼을 만듭니다.
   *
   * @param title 제목(예: "상품 추가")
   * @param saveLabel 저장 버튼 글자(예: "저장")
   * @param onSubmit 입력을 읽어 검증하고 저장한 뒤 결과를 돌려주는 함수. 백그라운드 스레드에서 불립니다
   */
  @SuppressWarnings("this-escape") // 생성 중 자식 배치와 리스너 등록만 합니다
  public FormDialog(String title, String saveLabel, Function<FormDialog<R>, R> onSubmit) {
    super(new BorderLayout(0, 16));
    this.title = title;
    this.onSubmit = onSubmit;
    setOpaque(false);
    JLabel t = new JLabel(title);
    t.setFont(Fonts.semibold(17));
    formError.setFont(Fonts.regular(13));
    formError.setVisible(false);
    JPanel head = new JPanel(new BorderLayout(0, 8));
    head.setOpaque(false);
    head.add(t, BorderLayout.NORTH);
    head.add(formError, BorderLayout.SOUTH);
    form.setOpaque(false);
    form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
    add(head, BorderLayout.NORTH);
    add(form, BorderLayout.CENTER);
    saveButton = new Button(saveLabel, ButtonKind.PRIMARY);
    saveButton.addActionListener(e -> submit());
    cancelButton.addActionListener(e -> cancel());
  }

  /** 폼 줄을 더하고 그대로 돌려줍니다. */
  public FormField add(FormField f) {
    if (!fields.isEmpty()) {
      form.add(javax.swing.Box.createVerticalStrut(14));
    }
    f.setAlignmentX(LEFT_ALIGNMENT);
    fields.add(f);
    form.add(f);
    return f;
  }

  /** 이름으로 폼 줄을 찾습니다. */
  public Optional<FormField> field(String name) {
    return fields.stream().filter(f -> f.name().equals(name)).findFirst();
  }

  /** 폼 위쪽에 표시 중인 오류 문구입니다. 없으면 null입니다. */
  public String formError() {
    return formError.isVisible() ? formError.getText() : null;
  }

  /**
   * 모달로 띄우고 닫힐 때까지 기다립니다.
   *
   * @param parent 기준 컴포넌트
   * @return 저장했으면 결과, 취소했으면 빈 값. 결과가 null인 폼은 {@link #wasSaved()}로 구분합니다. 화면이 없는 환경에서는 언제나 빈 값
   */
  public Optional<R> showDialog(Component parent) {
    if (GraphicsEnvironment.isHeadless()) {
      return Optional.empty();
    }
    result = null;
    saved = false;
    dialog = Dialogs.modal(parent, title, this::cancel, this, cancelButton, saveButton);
    dialog.getRootPane().setDefaultButton(saveButton);
    dialog.setVisible(true);
    dialog = null;
    return Optional.ofNullable(result);
  }

  /** 마지막으로 띄운 대화상자에서 저장에 성공했으면 true입니다. 결과가 null인(Void) 폼에서 씁니다. */
  public boolean wasSaved() {
    return saved;
  }

  /** 저장 중이면 true입니다. */
  public boolean isBusy() {
    return busy;
  }

  /** 대화상자가 떠 있으면 true입니다. */
  public boolean isOpen() {
    return dialog != null && dialog.isVisible();
  }

  /** 저장 버튼과 같은 동작입니다. EDT에서 부릅니다. 결과는 나중에 EDT에서 반영됩니다. */
  public void submit() {
    if (busy) {
      return;
    }
    for (FormField f : fields) {
      f.clearError();
    }
    showFormError(null);
    setBusy(true);
    new SwingWorker<R, Void>() {
      @Override
      protected R doInBackground() {
        return onSubmit.apply(FormDialog.this);
      }

      @Override
      protected void done() {
        setBusy(false);
        try {
          result = get();
          saved = true;
          close();
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
          showFailure(e.getCause());
        }
      }
    }.execute();
  }

  private void showFailure(Throwable cause) {
    if (cause instanceof ValidationException v) {
      Optional<FormField> f = field(v.field());
      if (f.isPresent()) {
        f.get().setError(v.getMessage());
        f.get().input().requestFocusInWindow();
        return;
      }
    }
    showFormError(Ui.messageFor(cause));
  }

  private void showFormError(String msg) {
    formError.setText(msg == null ? "" : msg);
    formError.setForeground(Theme.tokens().danger());
    formError.setVisible(msg != null);
    revalidate();
  }

  private void setBusy(boolean b) {
    busy = b;
    saveButton.setEnabled(!b);
    cancelButton.setEnabled(!b);
    // 저장하는 동안 입력을 잠가, 저장되는 값과 화면 값이 달라지지 않게 합니다.
    for (FormField f : fields) {
      f.input().setEnabled(!b);
    }
    setCursor(b ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : Cursor.getDefaultCursor());
  }

  /** 취소·Esc·창 닫기. 저장 중에는 결과를 잃지 않도록 무시합니다. */
  private void cancel() {
    if (!busy) {
      close();
    }
  }

  private void close() {
    if (dialog != null) {
      dialog.dispose();
    }
  }
}
