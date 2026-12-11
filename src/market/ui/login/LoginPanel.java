package market.ui.login;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.util.Arrays;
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
  private final JPasswordField confirmPassword = new JPasswordField(20);
  private final JLabel title = new JLabel("마켓 콘솔");
  private final JLabel hint = new JLabel("처음이면 '계정 만들기'로 관리자 계정을 만들어 주세요");
  private final JPanel loginIntro = new JPanel();
  private final FormField confirmField = new FormField("confirm", "비밀번호 확인", confirmPassword);
  private final JButton login = new Button("로그인", ButtonKind.PRIMARY);
  private final JButton retry = new Button("다시 시도", ButtonKind.SECONDARY);
  private final JButton switchMode = new Button("계정 만들기", ButtonKind.GHOST);
  private final Component retryStrut = Box.createVerticalStrut(12);
  private final JLabel messageLabel = new JLabel(" ");
  private final GlassSurface card;
  private final Timer countdown;
  private String message;
  private long lockedLeft;
  private boolean ready;
  private boolean prepareFailed;
  private boolean signup;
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
    confirmPassword.addActionListener(this::onEnter);
    login.addActionListener(this::onEnter);
    retry.addActionListener(e -> retry());
    switchMode.addActionListener(e -> toggleMode());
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
    title.setFont(Fonts.bold(22));
    title.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));

    JLabel sub = new JLabel("관리자 계정으로 로그인해 주세요");
    sub.setForeground(Theme.tokens().textMuted());
    hint.setFont(Fonts.regular(12));
    hint.setForeground(Theme.tokens().textMuted());
    loginIntro.setOpaque(false);
    loginIntro.setLayout(new BoxLayout(loginIntro, BoxLayout.Y_AXIS));
    loginIntro.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
    sub.setAlignmentX(LEFT_ALIGNMENT);
    hint.setAlignmentX(LEFT_ALIGNMENT);
    loginIntro.add(sub);
    loginIntro.add(Box.createVerticalStrut(4));
    loginIntro.add(hint);

    FormField userField = new FormField("username", "아이디", username);
    userField.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
    FormField passField = new FormField("password", "비밀번호", password);
    passField.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
    confirmField.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
    confirmField.setVisible(false);

    messageLabel.setForeground(Theme.tokens().danger());
    messageLabel.setFont(Fonts.regular(12));
    messageLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));

    login.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
    retry.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
    retry.setVisible(false);
    retryStrut.setVisible(false);
    switchMode.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));

    for (JComponent c :
        new JComponent[] {
          title, loginIntro, userField, passField, confirmField, messageLabel, login
        }) {
      c.setAlignmentX(LEFT_ALIGNMENT);
      p.add(c);
    }
    p.add(retryStrut);
    retry.setAlignmentX(LEFT_ALIGNMENT);
    p.add(retry);
    p.add(Box.createVerticalStrut(8));
    switchMode.setAlignmentX(LEFT_ALIGNMENT);
    p.add(switchMode);
    return p;
  }

  /** 기본 관리자 준비(관리자가 없을 때만 생성). 실패하면 오류와 다시 시도 버튼을 보여 줍니다. */
  private void prepare() {
    ready = false;
    prepareFailed = false;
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
          prepareFailed = !ready;
          setMessage(r.message());
          refresh();
        });
  }

  /** 준비를 다시 시도합니다. */
  void retry() {
    prepare();
  }

  /** 로그인 모드와 관리자 계정 만들기 모드를 전환합니다. */
  void toggleMode() {
    setSignup(!signup);
  }

  private void setSignup(boolean nextSignup) {
    if (busy || signup == nextSignup) {
      return;
    }
    signup = nextSignup;
    password.setText("");
    confirmPassword.setText("");
    setMessage(!signup && lockedLeft > 0 ? lockedText(lockedLeft) : null);
    refresh();
    if (signup) {
      username.requestFocusInWindow();
    } else {
      (username.getText().isEmpty() ? username : password).requestFocusInWindow();
    }
  }

  private void onEnter(ActionEvent e) {
    submit();
  }

  /** 현재 모드에 따라 로그인하거나 새 관리자 계정을 만듭니다. 준비 중이거나 잠긴 동안에는 아무것도 하지 않습니다. */
  void submit() {
    if (!canSubmit()) {
      return;
    }
    if (signup) {
      submitSignup();
    } else {
      submitLogin();
    }
  }

  private void submitLogin() {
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
          } finally {
            Arrays.fill(pw, '\0');
          }
        },
        this::finish,
        error -> {
          busy = false;
          refresh();
        });
  }

  private void submitSignup() {
    String user = username.getText();
    char[] pw = password.getPassword();
    char[] confirm = confirmPassword.getPassword();
    boolean same = Arrays.equals(pw, confirm);
    Arrays.fill(confirm, '\0');
    password.setText("");
    confirmPassword.setText("");
    if (!same) {
      Arrays.fill(pw, '\0');
      setMessage("비밀번호가 서로 다릅니다");
      refresh();
      shake();
      password.requestFocusInWindow();
      return;
    }
    busy = true;
    setMessage(null);
    refresh();
    Ui.async(
        () -> {
          // createAdmin과 login 모두 전달된 char[]를 지우므로 각각 사본을 넘깁니다.
          char[] createPw = pw.clone();
          try {
            auth.createAdmin(user, createPw);
            Admin a = auth.login(user, pw);
            return new Outcome(new Session(a.id(), a.username()), null, 0);
          } catch (AuthException e) {
            return new Outcome(null, e.getMessage(), e.lockedSeconds());
          } catch (AppException e) {
            return new Outcome(null, e.getMessage(), 0);
          } finally {
            Arrays.fill(createPw, '\0');
            Arrays.fill(pw, '\0');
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
    } else if (!signup) {
      setMessage(lockedText(lockedLeft));
    }
  }

  private void endCountdown() {
    countdown.stop();
    lockedLeft = 0;
    if (!signup) {
      setMessage(null);
    }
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
    title.setText(signup ? "관리자 계정 만들기" : "마켓 콘솔");
    title.setBorder(BorderFactory.createEmptyBorder(0, 0, signup ? 12 : 4, 0));
    loginIntro.setVisible(!signup);
    confirmField.setVisible(signup);
    boolean showRetry = !signup && prepareFailed;
    retry.setVisible(showRetry);
    retryStrut.setVisible(showRetry);
    login.setEnabled(canSubmit());
    if (busy) {
      login.setText("확인 중…");
    } else {
      login.setText(signup ? "계정 만들기" : "로그인");
    }
    switchMode.setEnabled(ready && !busy);
    switchMode.setText(signup ? "로그인으로 돌아가기" : "계정 만들기");
    card.revalidate();
    card.repaint();
    revalidate();
    repaint();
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
    return new Dimension(480, 560);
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

  /** 비밀번호 확인 칸입니다. */
  JPasswordField confirmPassword() {
    return confirmPassword;
  }

  /** 비밀번호 확인 칸이 보이면 true입니다. */
  boolean confirmVisible() {
    return confirmField.isVisible();
  }

  /** 지금 제출할 수 있으면 true입니다. */
  boolean canSubmit() {
    return ready && !busy && (signup || lockedLeft == 0);
  }

  /** 가입 모드이면 true입니다. */
  boolean isSignupMode() {
    return signup;
  }

  /** 카드 제목 문구입니다. */
  String titleText() {
    return title.getText();
  }

  /** 로그인 안내 문구입니다. */
  String hintText() {
    return hint.getText();
  }

  /** 로그인 안내 문구가 보이면 true입니다. */
  boolean hintVisible() {
    return loginIntro.isVisible() && hint.isVisible();
  }

  /** 주 동작 버튼입니다. */
  JButton primaryButton() {
    return login;
  }

  /** 모드 전환 버튼입니다. */
  JButton switchModeButton() {
    return switchMode;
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
