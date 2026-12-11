package market.ui.shell;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.glass.Backdrop;
import market.ui.glass.GlassStyle;
import market.ui.glass.GlassSurface;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;

/** 콘텐츠 위에 떠 있는 유리 상단바입니다(화면 제목, LIVE 표시, 명령 팔레트 버튼). */
final class TopBar extends GlassSurface {

  private static final long serialVersionUID = 1L;

  /** 유리 부분의 높이입니다(그림자 여백 제외). */
  static final int HEIGHT = 56;

  private final JLabel title = new JLabel(" ");
  private final LiveDot live = new LiveDot();
  private final Button command;
  private final Button logout;
  private transient Runnable logoutAction;

  TopBar(Backdrop backdrop, Runnable openPalette) {
    super(backdrop, GlassStyle.BAR, 16);
    // 뒤가 스크롤로 계속 바뀌는 상단바는 캡처하지 않고 반투명 판으로 그려 깜박임을 없앱니다.
    setStaticFill(true);
    setLayout(new BorderLayout());
    JPanel inner = new JPanel(new BorderLayout());
    inner.setOpaque(false);
    inner.setBorder(BorderFactory.createEmptyBorder(0, 20, 0, 10));
    title.setFont(Fonts.semibold(17));
    inner.add(title, BorderLayout.WEST);
    JPanel right = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, (HEIGHT - 34) / 2));
    right.setOpaque(false);
    command = new Button(shortcutLabel(), "command", ButtonKind.GHOST);
    command.setToolTipText("명령 팔레트 열기");
    command.getAccessibleContext().setAccessibleName("명령 팔레트 열기");
    command.addActionListener(e -> openPalette.run());
    command.setVisible(false);
    logout = new Button("로그아웃", "log-out", ButtonKind.GHOST);
    logout.setToolTipText("로그아웃하고 로그인 화면으로 돌아가기");
    logout.addActionListener(e -> {
      if (logoutAction != null) {
        logoutAction.run();
      }
    });
    logout.setVisible(false);
    live.setVisible(false);
    right.add(live);
    right.add(command);
    right.add(logout);
    inner.add(right, BorderLayout.EAST);
    add(inner, BorderLayout.CENTER);
  }

  private static String shortcutLabel() {
    boolean mac =
        System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");
    // 글꼴에 ⌘ 글리프가 없어, 맥에서는 command 아이콘 옆에 K만 씁니다.
    return mac ? "K" : "Ctrl K";
  }

  void setTitle(String t) {
    title.setText(t);
    title.setForeground(Theme.tokens().text());
    setDirty();
  }

  String titleText() {
    return title.getText();
  }

  void setCommandVisible(boolean v) {
    command.setVisible(v);
    revalidate();
    repaint();
  }

  void setLogout(Runnable action) {
    logoutAction = action;
    logout.setVisible(action != null);
    revalidate();
  }

  boolean logoutVisible() {
    return logout.isVisible();
  }

  void setLive(String textOrNull) {
    live.set(textOrNull);
    revalidate();
    repaint();
  }

  String liveText() {
    return live.isVisible() ? live.text : null;
  }

  @Override
  public void updateUI() {
    super.updateUI();
    if (title != null) {
      title.setForeground(Theme.tokens().text());
    }
  }

  /** 깜박이는 점과 글자로 된 LIVE 표시입니다. 보일 때만 타이머가 돕니다. */
  private static final class LiveDot extends JComponent {
    private static final long serialVersionUID = 1L;
    private final Timer pulse = new Timer(60, e -> repaint());
    private String text = "";

    LiveDot() {
      setFont(Fonts.semibold(12));
    }

    void set(String t) {
      text = t == null ? "" : t;
      setVisible(t != null);
      getAccessibleContext().setAccessibleName(t == null ? null : "실시간: " + t);
      if (t == null) {
        pulse.stop();
      } else {
        pulse.start();
      }
    }

    @Override
    public AccessibleContext getAccessibleContext() {
      if (accessibleContext == null) {
        accessibleContext = new AccessibleLive();
      }
      return accessibleContext;
    }

    /** 화면 읽기 프로그램용: 글자 표시 역할입니다. */
    private final class AccessibleLive extends AccessibleJComponent {
      private static final long serialVersionUID = 1L;

      @Override
      public AccessibleRole getAccessibleRole() {
        return AccessibleRole.LABEL;
      }
    }

    @Override
    public void removeNotify() {
      pulse.stop();
      super.removeNotify();
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(getFontMetrics(getFont()).stringWidth(text) + 40, 28);
    }

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Color danger = Theme.tokens().danger();
        int h = getHeight();
        g.setColor(Theme.tokens().dangerSoft());
        g.fillRoundRect(0, 0, getWidth(), h, h, h);
        double phase = (System.currentTimeMillis() % 1600) / 1600.0;
        double ring = 4 + 6 * phase;
        g.setColor(
            new Color(
                danger.getRed(), danger.getGreen(), danger.getBlue(), (int) (110 * (1 - phase))));
        g.fill(new java.awt.geom.Ellipse2D.Double(16 - ring, h / 2.0 - ring, ring * 2, ring * 2));
        g.setColor(danger);
        g.fillOval(12, h / 2 - 4, 8, 8);
        g.setFont(getFont());
        var fm = g.getFontMetrics();
        g.drawString(text, 28, (h + fm.getAscent() - fm.getDescent()) / 2);
      } finally {
        g.dispose();
      }
    }
  }
}
