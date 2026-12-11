package market.ui.components;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import market.ui.glass.Backdrop;
import market.ui.glass.GlassStyle;
import market.ui.glass.GlassSurface;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Icons;
import market.ui.theme.Theme;

/**
 * 화면 아래쪽에 잠깐 뜨는 유리 알림입니다. 스프링으로 올라오고 3초 뒤 사라집니다. 여러 개면 위로 쌓입니다.
 *
 * <p>알림은 anchor가 속한 {@link JLayeredPane}(창의 레이어드 패널 또는 셸이 {@link #setHost}로 정한 패널)의 POPUP 층에 붙습니다.
 * 창이 없어도(헤드리스 테스트) 레이어드 패널만 있으면 동작합니다.
 */
public final class Toast extends GlassSurface {

  private static final long serialVersionUID = 1L;

  /** 표시 시간(밀리초)입니다. */
  static final int SHOW_MS = 3000;

  private static final int BOTTOM_GAP = 24;
  private static final int STACK_GAP = 8;
  private static final int ENTER_OFFSET = 24;
  private static final int MAX_TEXT_WIDTH = 420;

  private static WeakReference<JLayeredPane> defaultHost = new WeakReference<>(null);

  private final transient JLayeredPane host;
  private double offset = ENTER_OFFSET;
  private transient Animation anim;

  private Toast(JLayeredPane host, String message, String iconName, Color iconColor) {
    super(backdropOf(host), GlassStyle.PILL, 14);
    this.host = host;
    setLayout(new BorderLayout(10, 0));
    setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 16));
    JLabel icon = new JLabel(Icons.get(iconName, 18, iconColor));
    JLabel text = new JLabel(message);
    text.setFont(Fonts.semibold(13));
    text.setForeground(Theme.tokens().text());
    add(icon, BorderLayout.WEST);
    add(text, BorderLayout.CENTER);
    Dimension d = getPreferredSize();
    setSize(Math.min(d.width, MAX_TEXT_WIDTH + 80), d.height);
  }

  /** 성공 알림을 띄웁니다. anchor가 null이면 기본 호스트나 활성 창에 띄웁니다. */
  public static void success(Component anchor, String msg) {
    show(anchor, msg, "circle-check", Theme.tokens().success());
  }

  /** 오류 알림을 띄웁니다. anchor가 null이면 기본 호스트나 활성 창에 띄웁니다. */
  public static void error(Component anchor, String msg) {
    show(anchor, msg, "circle-x", Theme.tokens().danger());
  }

  /** 안내 알림을 띄웁니다. anchor가 null이면 기본 호스트나 활성 창에 띄웁니다. */
  public static void info(Component anchor, String msg) {
    show(anchor, msg, "info", Theme.tokens().accent());
  }

  /** anchor 없이 띄울 때 쓸 레이어드 패널을 정합니다. 앱 셸이 부릅니다. 약한 참조로 들고 있어 창을 붙잡아 두지 않습니다. */
  public static void setHost(JLayeredPane host) {
    defaultHost = new WeakReference<>(host);
  }

  /** 지금 host에 떠 있는 알림 수입니다. */
  public static int showing(JLayeredPane host) {
    return toasts(host).size();
  }

  private static void show(Component anchor, String msg, String icon, Color color) {
    Ui.onEdt(() -> {
      JLayeredPane host = hostFor(anchor);
      if (host == null) {
        // 붙일 곳이 없으면(창이 아직 없음) 조용히 넘어가지 않고 표준 오류로 남깁니다.
        System.err.println("[알림] " + msg);
        return;
      }
      Toast t = new Toast(host, msg, icon, color);
      host.add(t, JLayeredPane.POPUP_LAYER);
      layout(host);
      t.enter();
    });
  }

  private void enter() {
    anim =
        Animator.animate(
            ENTER_OFFSET,
            0,
            SpringSpec.BOUNCY,
            v -> {
              offset = v;
              layout(host);
            },
            null);
    Timer hide = new Timer(SHOW_MS, e -> leave());
    hide.setRepeats(false);
    hide.start();
  }

  private void leave() {
    if (anim != null) {
      anim.cancel();
    }
    anim =
        Animator.animate(
            offset,
            ENTER_OFFSET * 3,
            SpringSpec.GENTLE,
            v -> {
              offset = v;
              layout(host);
            },
            () -> {
              host.remove(this);
              layout(host);
              host.repaint();
            });
  }

  /** 알림들을 아래 가운데부터 위로 쌓습니다. */
  private static void layout(JLayeredPane host) {
    int y = host.getHeight() - BOTTOM_GAP;
    for (Toast t : toasts(host)) {
      int w = t.getWidth();
      y -= t.getHeight();
      t.setLocation((host.getWidth() - w) / 2, y + (int) Math.round(t.offset));
      y -= STACK_GAP;
    }
    host.repaint();
  }

  private static List<Toast> toasts(JLayeredPane host) {
    List<Toast> list = new ArrayList<>();
    for (Component c : host.getComponentsInLayer(JLayeredPane.POPUP_LAYER)) {
      if (c instanceof Toast t) {
        list.add(t);
      }
    }
    return list;
  }

  private static JLayeredPane hostFor(Component anchor) {
    if (anchor instanceof JLayeredPane lp) {
      return lp;
    }
    if (anchor != null) {
      JRootPane root = SwingUtilities.getRootPane(anchor);
      if (root != null) {
        return root.getLayeredPane();
      }
      Component lp = SwingUtilities.getAncestorOfClass(JLayeredPane.class, anchor);
      if (lp != null) {
        return (JLayeredPane) lp;
      }
    }
    // 순서: 보이는 기본 호스트 → 보이는 창 → (화면이 없는 테스트 등) 보이지 않아도 기본 호스트.
    JLayeredPane fallback = defaultHost.get();
    if (fallback != null && fallback.isShowing()) {
      return fallback;
    }
    Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
    if (active instanceof RootPaneContainer rpc && active.isShowing()) {
      return rpc.getLayeredPane();
    }
    for (Frame f : Frame.getFrames()) {
      if (f.isShowing() && f instanceof RootPaneContainer rpc) {
        return rpc.getLayeredPane();
      }
    }
    return fallback;
  }

  /** 알림 아래의 배경: 레이어드 패널의 기본 층(콘텐츠)을 그립니다. */
  private static Backdrop backdropOf(JLayeredPane host) {
    return (g, area) -> {
      for (Component c : host.getComponentsInLayer(JLayeredPane.DEFAULT_LAYER)) {
        paintChild(g, c);
      }
      for (Component c : host.getComponentsInLayer(JLayeredPane.FRAME_CONTENT_LAYER)) {
        paintChild(g, c);
      }
    };
  }

  private static void paintChild(Graphics2D g, Component c) {
    Graphics2D cg = (Graphics2D) g.create(c.getX(), c.getY(), c.getWidth(), c.getHeight());
    try {
      c.paint(cg);
    } finally {
      cg.dispose();
    }
  }
}
