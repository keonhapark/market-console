package market.ui.login;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Arrays;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JProgressBar;
import javax.swing.JRootPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import market.Main;
import market.app.Preferences;
import market.domain.Admin;
import market.error.AppException;
import market.error.AuthException;
import market.service.AuthService;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.FormField;
import market.ui.components.Ui;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.ColorMath;
import market.ui.theme.Fonts;
import market.ui.theme.Icons;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/**
 * 로그인·관리자 계정 만들기 화면 본문입니다(A14). 넓은 창에서는 왼쪽 브랜드 영역과 오른쪽 폼 카드의 두 단으로 배치되고, 창이 좁아지면 폼 카드만 가운데에 보입니다.
 *
 * <p>화면이 만들어지면 먼저 백그라운드에서 기본 관리자를 준비합니다. 해시 계산과 DB 호출은 모두 EDT 밖에서 합니다.
 */
public final class LoginPanel extends JPanel {
  private static final long serialVersionUID = 1L;
  private static final int PREF_WIDTH = 880;
  private static final int PREF_HEIGHT = 560;
  private static final int SPLIT_BREAKPOINT = 700;
  private static final int BRAND_MIN_WIDTH = 320;
  private static final int BRAND_MAX_WIDTH = 400;
  private static final int CARD_WIDTH = 380;
  private static final int SHAKE = 14;
  private static final int FIELD_ARC = 10;
  private static final String BASE_STYLE_FORMAT =
      "arc:"
          + FIELD_ARC
          + "; margin:9,12,9,12; iconTextGap:10; borderWidth:1; "
          + "focusWidth:2; innerFocusWidth:1; ";

  /** 로그인 시도 결과. 성공하면 session, 실패하면 message와 잠금 남은 초가 담깁니다. */
  private record Outcome(Session session, String message, long lockedSeconds) {}

  /** 브랜드 영역의 라이트·다크 테마별 색 조합입니다. */
  record BrandPalette(
      Color gradStart,
      Color gradEnd,
      Color titleFg,
      Color subtitleFg,
      Color badgeBg,
      Color badgeBorder,
      Color iconFg) {}

  private final transient AuthService auth;
  private final transient Preferences prefs;
  private final transient Consumer<Session> onSuccess;
  private final JTextField username = new JTextField(20);
  private final JPasswordField password = new JPasswordField(20);
  private final JPasswordField confirmPassword = new JPasswordField(20);
  private final JLabel title = new JLabel("로그인");
  private final JLabel sub = new JLabel("관리자 계정으로 로그인해 주세요");
  private final JLabel hint = new JLabel("처음이면 '계정 만들기'로 관리자 계정을 만들어 주세요");
  private final JPanel loginIntro = new JPanel();
  private final FormField confirmField = new FormField("confirm", "비밀번호 확인", confirmPassword);
  private final JCheckBox rememberMe = new JCheckBox("아이디 기억하기");
  private final JProgressBar progress = new JProgressBar();
  private final JButton login = new Button("로그인", ButtonKind.PRIMARY);
  private final JButton retry = new Button("다시 시도", ButtonKind.SECONDARY);
  private final JButton switchMode = new Button("계정 만들기", ButtonKind.GHOST);
  private final Component rememberStrut = Box.createVerticalStrut(14);
  private final Component progressStrut = Box.createVerticalStrut(8);
  private final Component retryStrut = Box.createVerticalStrut(10);
  private final JLabel messageLabel = new JLabel(" ");
  private final JLabel versionLabel = new JLabel("v" + Main.VERSION, SwingConstants.CENTER);
  private final BrandPanel brand = new BrandPanel();
  private final Card card = new Card();
  private final Timer countdown;
  private transient Runnable themeOff;
  private String message;
  private long lockedLeft;
  private boolean ready;
  private boolean prepareFailed;
  private boolean signup;
  private boolean busy;
  private double shake;

  /**
   * 화면을 만듭니다(EDT). 설정 저장 없이 동작합니다.
   *
   * @param auth 인증 서비스
   * @param onSuccess 로그인에 성공하면 EDT에서 받을 콜백
   */
  public LoginPanel(AuthService auth, Consumer<Session> onSuccess) {
    this(auth, null, onSuccess);
  }

  /**
   * 사용자 설정과 함께 화면을 만듭니다(EDT).
   *
   * @param auth 인증 서비스
   * @param prefs 아이디 기억하기에 쓰는 사용자 설정(null이면 저장하지 않음)
   * @param onSuccess 로그인에 성공하면 EDT에서 받을 콜백
   */
  @SuppressWarnings("this-escape") // 생성 중 자식 배치와 리스너 등록만 합니다
  public LoginPanel(AuthService auth, Preferences prefs, Consumer<Session> onSuccess) {
    super(null);
    this.auth = auth;
    this.prefs = prefs;
    this.onSuccess = onSuccess;
    countdown = new Timer(1000, e -> tick());

    configureInputs();
    card.add(form(), BorderLayout.CENTER);
    add(brand);
    add(card);
    add(versionLabel);
    restyle();

    if (prefs != null) {
      String saved = prefs.rememberedUsername();
      if (!saved.isBlank()) {
        username.setText(saved);
        rememberMe.setSelected(true);
      }
    }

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

  private void configureInputs() {
    username.setFont(Fonts.regular(14));
    username.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "아이디를 입력하세요");

    configurePasswordField(password, "비밀번호를 입력하세요");
    configurePasswordField(confirmPassword, "비밀번호를 한 번 더 입력하세요");
  }

  private static void configurePasswordField(JPasswordField field, String placeholder) {
    field.setFont(Fonts.regular(14));
    field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
  }

  private JPanel form() {
    JPanel p = new JPanel();
    p.setOpaque(false);
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));
    title.setFont(Fonts.bold(22));
    title.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));

    sub.setFont(Fonts.regular(13));
    hint.setFont(Fonts.regular(12));
    loginIntro.setOpaque(false);
    loginIntro.setLayout(new BoxLayout(loginIntro, BoxLayout.Y_AXIS));
    loginIntro.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
    sub.setAlignmentX(LEFT_ALIGNMENT);
    hint.setAlignmentX(LEFT_ALIGNMENT);
    loginIntro.add(sub);
    loginIntro.add(Box.createVerticalStrut(4));
    loginIntro.add(hint);

    FormField userField = new FormField("username", "아이디", username);
    userField.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
    FormField passField = new FormField("password", "비밀번호", password);
    passField.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
    confirmField.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
    confirmField.setVisible(false);

    messageLabel.setFont(Fonts.regular(12));
    messageLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
    messageLabel.setVisible(false);

    rememberMe.setOpaque(false);
    rememberMe.setFont(Fonts.regular(13));

    progress.setMaximumSize(new Dimension(Integer.MAX_VALUE, 4));
    progress.setPreferredSize(new Dimension(100, 4));
    progress.setVisible(false);
    progressStrut.setVisible(false);

    login.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
    retry.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
    retry.setVisible(false);
    retryStrut.setVisible(false);
    switchMode.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));

    for (JComponent c :
        new JComponent[] {
          title, loginIntro, userField, passField, confirmField, messageLabel, rememberMe
        }) {
      c.setAlignmentX(LEFT_ALIGNMENT);
      p.add(c);
    }
    p.add(rememberStrut);
    progress.setAlignmentX(LEFT_ALIGNMENT);
    p.add(progress);
    p.add(progressStrut);
    login.setAlignmentX(LEFT_ALIGNMENT);
    p.add(login);
    p.add(retryStrut);
    retry.setAlignmentX(LEFT_ALIGNMENT);
    p.add(retry);
    p.add(Box.createVerticalStrut(8));
    switchMode.setAlignmentX(LEFT_ALIGNMENT);
    p.add(switchMode);

    versionLabel.setFont(Fonts.regular(11));
    return p;
  }

  private void restyle() {
    Tokens t = Theme.tokens();
    Color iconColor = t.textMuted();
    Color fill = t.surfaceAlt();
    String inputStyle =
        BASE_STYLE_FORMAT
            + "background:"
            + ColorMath.hex(fill)
            + "; focusedBackground:"
            + ColorMath.hex(fill)
            + "; borderColor:"
            + ColorMath.hex(fill)
            + "; focusedBorderColor:"
            + ColorMath.hex(t.accent())
            + "; focusColor:"
            + ColorMath.hex(t.accent())
            + "3D; placeholderForeground:"
            + ColorMath.hex(t.textMuted());
    String passwordStyle = "showRevealButton: true; showCapsLock: true; " + inputStyle;

    username.putClientProperty(FlatClientProperties.STYLE, inputStyle);
    password.putClientProperty(FlatClientProperties.STYLE, passwordStyle);
    confirmPassword.putClientProperty(FlatClientProperties.STYLE, passwordStyle);
    username.putClientProperty(
        FlatClientProperties.TEXT_FIELD_LEADING_ICON, Icons.get("user", 16, iconColor));
    password.putClientProperty(
        FlatClientProperties.TEXT_FIELD_LEADING_ICON, Icons.get("lock", 16, iconColor));
    confirmPassword.putClientProperty(
        FlatClientProperties.TEXT_FIELD_LEADING_ICON, Icons.get("lock", 16, iconColor));
    sub.setForeground(t.textMuted());
    hint.setForeground(t.textMuted());
    messageLabel.setForeground(t.danger());
    rememberMe.setForeground(t.text());
    versionLabel.setForeground(t.textMuted());
    repaint();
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

  /** 첫 입력칸에 포커스를 둡니다. */
  public void focusInitial() {
    username.requestFocusInWindow();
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
      if (!signup && prefs != null) {
        prefs.setRememberedUsername(rememberMe.isSelected() ? r.session().username() : "");
      }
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
    boolean visible = text != null;
    messageLabel.setVisible(visible);
    // 긴 안내는 카드 너비 안에서 줄을 바꿉니다.
    messageLabel.setText(
        visible
            ? "<html><body style='width:260px'>"
                + text.replace("&", "&amp;").replace("<", "&lt;")
                + "</body></html>"
            : " ");
  }

  private void refresh() {
    title.setText(signup ? "관리자 계정 만들기" : "로그인");
    title.setBorder(BorderFactory.createEmptyBorder(0, 0, signup ? 14 : 4, 0));
    loginIntro.setVisible(!signup);
    confirmField.setVisible(signup);
    rememberMe.setVisible(!signup);
    rememberStrut.setVisible(!signup);
    progress.setVisible(busy);
    progress.setIndeterminate(busy);
    progressStrut.setVisible(busy);

    boolean showRetry = !signup && prepareFailed;
    retry.setVisible(showRetry);
    retryStrut.setVisible(showRetry);

    boolean editable = !busy;
    username.setEnabled(editable);
    password.setEnabled(editable);
    confirmPassword.setEnabled(editable);
    rememberMe.setEnabled(editable && ready);
    login.setEnabled(canSubmit());
    if (busy) {
      login.setText(signup ? "계정 만드는 중…" : "로그인 중…");
    } else {
      login.setText(signup ? "계정 만들기" : "로그인");
    }
    switchMode.setEnabled(ready && editable);
    switchMode.setText(signup ? "로그인으로 돌아가기" : "계정 만들기");
    card.revalidate();
    card.repaint();
    revalidate();
    repaint();
  }

  @Override
  public void doLayout() {
    int w = getWidth();
    int h = getHeight();
    boolean split = w >= SPLIT_BREAKPOINT;
    brand.setVisible(split);
    int formAreaX = 0;
    if (split) {
      int brandW = Math.max(BRAND_MIN_WIDTH, Math.min(BRAND_MAX_WIDTH, (int) Math.round(w * 0.42)));
      brand.setBounds(0, 0, brandW, h);
      formAreaX = brandW;
    }
    int formAreaW = w - formAreaX;
    int verH = versionLabel.getPreferredSize().height;
    int bottomPad = 14;
    versionLabel.setBounds(formAreaX, h - bottomPad - verH, formAreaW, verH);

    Dimension pref = card.getPreferredSize();
    int cardW = Math.min(CARD_WIDTH, Math.max(240, formAreaW - 48));
    int availH = Math.max(0, h - verH - bottomPad - 24);
    int cardH = Math.min(pref.height, availH);
    int cardX = formAreaX + (formAreaW - cardW) / 2 + (int) Math.round(shake);
    int cardY = Math.max(12, (h - verH - bottomPad - cardH) / 2);
    card.setBounds(cardX, cardY, cardW, cardH);
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(PREF_WIDTH, PREF_HEIGHT);
  }

  @Override
  protected void paintComponent(Graphics g) {
    g.setColor(Theme.tokens().bg());
    g.fillRect(0, 0, getWidth(), getHeight());
  }

  @Override
  public void addNotify() {
    super.addNotify();
    if (themeOff == null) {
      themeOff = Theme.addListener(this::restyle);
    }
    JRootPane root = SwingUtilities.getRootPane(this);
    if (root != null) {
      root.setDefaultButton(login);
    }
    SwingUtilities.invokeLater(this::focusInitial);
  }

  @Override
  public void removeNotify() {
    countdown.stop();
    if (themeOff != null) {
      themeOff.run();
      themeOff = null;
    }
    super.removeNotify();
  }

  /** 테마별 브랜드 영역 색 조합을 계산합니다. 라이트·다크 모두 WCAG AA 본문 대비를 지킵니다. */
  static BrandPalette brandPalette(Tokens t, boolean dark) {
    if (dark) {
      Color gradStart = blend(t.accentSoft(), t.accent(), 0.22);
      Color gradEnd = t.bg();
      Color titleFg = t.text();
      Color subtitleFg = blend(t.text(), gradStart, 0.20);
      return new BrandPalette(
          gradStart, gradEnd, titleFg, subtitleFg, t.accent(), t.accent(), t.onAccent());
    }
    boolean lightText = ColorMath.luminance(t.onAccent()) > 0.5;
    Color gradEnd =
        lightText ? blend(t.accent(), Color.BLACK, 0.28) : blend(t.accent(), Color.WHITE, 0.20);
    Color soft = blend(t.onAccent(), t.accent(), 0.10);
    Color subtitleFg =
        ColorMath.contrast(soft, t.accent()) >= 4.5 && ColorMath.contrast(soft, gradEnd) >= 4.5
            ? soft
            : t.onAccent();
    return new BrandPalette(
        t.accent(),
        gradEnd,
        t.onAccent(),
        subtitleFg,
        withAlpha(Color.WHITE, 38),
        withAlpha(Color.WHITE, 72),
        t.onAccent());
  }

  private static Color blend(Color a, Color b, double ratioB) {
    double ratioA = 1.0 - ratioB;
    return new Color(
        clamp((int) Math.round(a.getRed() * ratioA + b.getRed() * ratioB)),
        clamp((int) Math.round(a.getGreen() * ratioA + b.getGreen() * ratioB)),
        clamp((int) Math.round(a.getBlue() * ratioA + b.getBlue() * ratioB)));
  }

  private static Color withAlpha(Color c, int alpha) {
    return new Color(c.getRed(), c.getGreen(), c.getBlue(), clamp(alpha));
  }

  private static int clamp(int value) {
    return Math.max(0, Math.min(255, value));
  }

  /** 왼쪽 브랜드 패널입니다. 그라디언트 배경 위에 앱 로고 아이콘, 제목, 한 줄 소개를 그립니다. */
  private static final class BrandPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int PAD_X = 40;
    private static final int BADGE_SIZE = 52;
    private static final int ICON_SIZE = 28;

    private BrandPanel() {
      setOpaque(false);
    }

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();
        BrandPalette c = brandPalette(Theme.tokens(), Theme.isDark());
        g.setPaint(new GradientPaint(0, 0, c.gradStart(), w, h, c.gradEnd()));
        g.fillRect(0, 0, w, h);

        // 배경 깊이를 더하는 은은한 원형 장식입니다.
        g.setColor(withAlpha(c.titleFg(), 18));
        g.fill(new Ellipse2D.Double(w - 140, -60, 240, 240));
        g.fill(new Ellipse2D.Double(-80, h - 160, 260, 260));

        int blockH = BADGE_SIZE + 20 + 34 + 10 + 20;
        int y = Math.max(36, (h - blockH) / 2);

        RoundRectangle2D badge =
            new RoundRectangle2D.Double(PAD_X, y, BADGE_SIZE, BADGE_SIZE, 14, 14);
        g.setColor(c.badgeBg());
        g.fill(badge);
        g.setColor(c.badgeBorder());
        g.draw(badge);

        Icon logo = Icons.get("shopping-cart", ICON_SIZE, c.iconFg());
        logo.paintIcon(
            this, g, PAD_X + (BADGE_SIZE - ICON_SIZE) / 2, y + (BADGE_SIZE - ICON_SIZE) / 2);

        y += BADGE_SIZE + 20;
        g.setFont(Fonts.bold(28));
        g.setColor(c.titleFg());
        y += g.getFontMetrics().getAscent();
        g.drawString("마켓 콘솔", PAD_X, y);

        y += 14;
        g.setFont(Fonts.regular(14));
        g.setColor(c.subtitleFg());
        y += g.getFontMetrics().getAscent();
        g.drawString("쇼핑몰 상품·주문·재고를 한곳에서", PAD_X, y);
      } finally {
        g.dispose();
      }
    }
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

  /** 아이디 기억하기 체크박스입니다. */
  JCheckBox rememberMe() {
    return rememberMe;
  }

  /** 비밀번호 확인 칸이 보이면 true입니다. */
  boolean confirmVisible() {
    return confirmField.isVisible();
  }

  /** 왼쪽 브랜드 영역이 보이면 true입니다. */
  boolean brandVisible() {
    return brand.isVisible();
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

  /** 표시 중인 안내 문구입니다. 없으면 null입니다. */
  String message() {
    return message;
  }

  /** 다시 시도 버튼이 보이면 true입니다. */
  boolean retryVisible() {
    return retry.isVisible();
  }

  /** 주 동작 버튼입니다. */
  JButton primaryButton() {
    return login;
  }

  /** 모드 전환 버튼입니다. */
  JButton switchModeButton() {
    return switchMode;
  }

  /** 버전 문구입니다. */
  String versionText() {
    return versionLabel.getText();
  }
}
