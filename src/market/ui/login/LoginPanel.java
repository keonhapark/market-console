package market.ui.login;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import market.domain.Admin;
import market.error.AppException;
import market.error.AuthException;
import market.service.AuthService;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.FormField;
import market.ui.components.Ui;
import market.ui.glass.Backdrop;
import market.ui.glass.GlassStyle;
import market.ui.glass.GlassSurface;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/**
 * 로그인 화면 본문입니다(A14). 유리 카드에 아이디·비밀번호를 받고, Enter로 제출합니다. 실패하면 카드가 흔들리고, 잠기면 남은 초를 셉니다.
 *
 * <p>화면이 만들어지면 먼저 백그라운드에서 기본 관리자를 준비합니다. 해시 계산과 DB 호출은 모두 EDT 밖에서 합니다.
 */
public final class LoginPanel extends JPanel implements Backdrop {
  private static final long serialVersionUID = 1L;
  private static final int CARD_WIDTH = 360;
  private static final int SHAKE = 14;

  /** 로그인 시도 결과. 성공하면 session, 실패하면 message와 잠금 남은 초가 담깁니다. */
  private record Outcome(Session session, String message, long lockedSeconds) {}

  private final transient AuthService auth;
  private final transient Consumer<Session> onSuccess;
  private final JTextField username = new JTextField(20);
  private final JPasswordField password = new JPasswordField(20);
  private final JButton login = new Button("로그인", ButtonKind.PRIMARY);
  private final JButton retry = new Button("다시 시도", ButtonKind.SECONDARY);
  private final JLabel messageLabel = new JLabel(" ");
  private final GlassSurface card;
  private final Timer countdown;
  private String message;
  private long lockedLeft;
  private boolean ready;
  private boolean busy;
  private double shake;

  /**
   * 화면을 만듭니다(EDT).
   *
   * @param auth 인증 서비스
   * @param onSuccess 로그인에 성공하면 EDT에서 받을 콜백
   */
  @SuppressWarnings("this-escape") // 생성 중 자식 배치와 리스너 등록만 합니다
  public LoginPanel(AuthService auth, Consumer<Session> onSuccess) {
    super(null);
    this.auth = auth;
    this.onSuccess = onSuccess;
    countdown = new Timer(1000, e -> tick());

    card = new GlassSurface(this, GlassStyle.PANEL, 20);
    card.setLayout(new BorderLayout());
    card.add(form(), BorderLayout.CENTER);
    add(card);

    username.addActionListener(this::onEnter);
    password.addActionListener(this::onEnter);
    login.addActionListener(this::onEnter);
    retry.addActionListener(e -> retry());
    username
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                usernameChanged();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                usernameChanged();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {
                usernameChanged();
              }
            });
    prepare();
  }

  private JPanel form() {
    JPanel p = new JPanel();
    p.setOpaque(false);
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setBorder(BorderFactory.createEmptyBorder(28, 28, 24, 28));
    JLabel title = new JLabel("마켓 콘솔");
    title.setFont(Fonts.bold(22));
    JLabel sub = new JLabel("관리자 계정으로 로그인해 주세요");
    sub.setForeground(Theme.tokens().textMuted());
    messageLabel.setForeground(Theme.tokens().danger());
    messageLabel.setFont(Fonts.regular(12));
    login.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
    retry.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
    retry.setVisible(false);
    for (JComponent c :
        new JComponent[] {
          title,
          sub,
          new FormField("username", "아이디", username),
          new FormField("password", "비밀번호", password),
          messageLabel,
          login,
          retry
        }) {
      c.setAlignmentX(LEFT_ALIGNMENT);
      p.add(c);
      p.add(Box.createVerticalStrut(title.equals(c) ? 4 : 12));
    }
    return p;
  }

  /** 기본 관리자 준비(관리자가 없을 때만 생성). 실패하면 오류와 다시 시도 버튼을 보여 줍니다. */
  private void prepare() {
    ready = false;
    retry.setVisible(false);
    setMessage(null);
    refresh();
    Ui.async(
        () -> {
          try {
            auth.ensureDefaultAdmin();
            return new Outcome(null, null, 0);
          } catch (AppException e) {
            return new Outcome(null, e.getMessage(), 0);
          }
        },
        r -> {
          ready = r.message() == null;
          retry.setVisible(!ready);
          setMessage(r.message());
          refresh();
        });
  }

  /** 준비를 다시 시도합니다. */
  void retry() {
    prepare();
  }

  private void onEnter(ActionEvent e) {
    submit();
  }

  /** 입력한 아이디와 비밀번호로 로그인합니다. 준비 중이거나 잠긴 동안에는 아무것도 하지 않습니다. */
  void submit() {
    if (!canSubmit()) {
      return;
    }
    busy = true;
    setMessage(null);
    refresh();
    String user = username.getText();
    // getPassword는 사본을 돌려주고, 서비스가 사용 후 0으로 채웁니다. 입력칸도 바로 비웁니다.
    char[] pw = password.getPassword();
    password.setText("");
    Ui.async(
        () -> {
          try {
            Admin a = auth.login(user, pw);
            return new Outcome(new Session(a.id(), a.username()), null, 0);
          } catch (AuthException e) {
            return new Outcome(null, e.getMessage(), e.lockedSeconds());
          } catch (AppException e) {
            return new Outcome(null, e.getMessage(), 0);
          }
        },
        this::finish,
        error -> {
          busy = false;
          refresh();
        });
  }

  private void finish(Outcome r) {
    busy = false;
    if (r.session() != null) {
      refresh();
      onSuccess.accept(r.session());
      return;
    }
    if (r.lockedSeconds() > 0) {
      lockedLeft = r.lockedSeconds();
      setMessage(lockedText(lockedLeft));
      countdown.restart();
    } else {
      setMessage(r.message());
    }
    refresh();
    shake();
    password.requestFocusInWindow();
  }

  /** 잠금 카운트다운 1초를 진행합니다. */
  void tick() {
    if (lockedLeft <= 0) {
      return;
    }
    lockedLeft--;
    if (lockedLeft == 0) {
      endCountdown();
    } else {
      setMessage(lockedText(lockedLeft));
    }
  }

  private void endCountdown() {
    countdown.stop();
    lockedLeft = 0;
    setMessage(null);
    refresh();
  }

  /** 잠금은 아이디별이므로 다른 아이디를 입력하면 바로 시도할 수 있게 합니다. 같은 아이디는 서비스가 다시 막습니다. */
  private void usernameChanged() {
    if (lockedLeft > 0) {
      endCountdown();
    }
  }

  private static String lockedText(long seconds) {
    return "로그인에 여러 번 실패해 잠겼습니다. " + seconds + "초 남았습니다";
  }

  private void shake() {
    Animator.animate(
        SHAKE,
        0,
        SpringSpec.BOUNCY,
        v -> {
          shake = v;
          revalidate();
          repaint();
        },
        null);
  }

  private void setMessage(String text) {
    message = text;
    // 긴 안내는 카드 너비 안에서 줄을 바꿉니다.
    messageLabel.setText(
        text == null
            ? " "
            : "<html><body style='width:220px'>"
                + text.replace("&", "&amp;").replace("<", "&lt;")
                + "</body></html>");
  }

  private void refresh() {
    login.setEnabled(canSubmit());
    login.setText(busy ? "확인 중…" : "로그인");
  }

  @Override
  public void doLayout() {
    Dimension pref = card.getPreferredSize();
    int w = Math.min(CARD_WIDTH + 32, getWidth());
    int h = Math.min(pref.height, getHeight());
    card.setBounds((getWidth() - w) / 2 + (int) Math.round(shake), (getHeight() - h) / 2, w, h);
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(480, 480);
  }

  @Override
  protected void paintComponent(Graphics g) {
    paintBackdrop((Graphics2D) g, new Rectangle(0, 0, getWidth(), getHeight()));
  }

  @Override
  public void paintBackdrop(Graphics2D g0, Rectangle area) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      Tokens t = Theme.tokens();
      g.setPaint(new GradientPaint(0, 0, t.accentSoft(), getWidth(), getHeight(), t.bg()));
      g.fillRect(area.x, area.y, area.width, area.height);
    } finally {
      g.dispose();
    }
  }

  @Override
  public void removeNotify() {
    countdown.stop();
    super.removeNotify();
  }

  /** 아이디 칸입니다. */
  JTextField username() {
    return username;
  }

  /** 비밀번호 칸입니다. */
  JPasswordField password() {
    return password;
  }

  /** 지금 제출할 수 있으면 true입니다. */
  boolean canSubmit() {
    return ready && !busy && lockedLeft == 0;
  }

  /** 표시 중인 안내 문구입니다. 없으면 null입니다. */
  String message() {
    return message;
  }

  /** 다시 시도 버튼이 보이면 true입니다. */
  boolean retryVisible() {
    return retry.isVisible();
  }
}
