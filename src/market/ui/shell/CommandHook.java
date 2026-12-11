package market.ui.shell;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import market.ui.glass.Backdrop;
import market.ui.glass.GlassStyle;
import market.ui.glass.GlassSurface;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Theme;

/**
 * 명령 팔레트를 붙이는 지점입니다. 셸이 Ctrl+K(맥은 ⌘K)를 바인딩하고, 누르면 팩토리가 만든 컴포넌트를 화면 위쪽 가운데의 유리 패널에 띄웁니다. 뒤는 어둡게 덮고,
 * 그 부분을 누르거나 Esc를 누르면 닫힙니다.
 *
 * <p>팔레트는 항목을 고른 뒤 {@link #closeFrom(Component)}로 스스로 닫습니다. 열릴 때 팔레트 컴포넌트에 초점을 줍니다. 검색칸에 바로 입력되게
 * 하려면 팔레트가 {@code requestFocusInWindow}를 재정의해 검색칸으로 넘기면 됩니다.
 */
public final class CommandHook {

  private static final String OPEN = "market.commandPalette.open";
  private static final String CLOSE = "market.commandPalette.close";
  private static final int MAX_WIDTH = 640;
  private static final int SIDE_GAP = 24;
  private static final int ENTER_OFFSET = 10;

  private final JLayeredPane stage;
  private final Backdrop backdrop;
  private Supplier<JComponent> factory;
  private Component focusBefore;
  private Scrim scrim;
  private GlassSurface panel;
  private double offset;
  private Animation anim;

  /**
   * 지점을 만듭니다.
   *
   * @param stage 오버레이를 올릴 레이어드 패널
   * @param keyRoot 단축키를 걸 컴포넌트(창 안 어디에 초점이 있어도 동작)
   * @param backdrop 팔레트 유리 뒤에 비칠 내용
   */
  CommandHook(JLayeredPane stage, JComponent keyRoot, Backdrop backdrop) {
    this.stage = stage;
    this.backdrop = backdrop;
    InputMap im = keyRoot.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
    // 메뉴 단축키(맥 ⌘, 그 밖 Ctrl). 화면이 없는 환경에서는 툴킷이 알려 주지 않으므로 Ctrl을 씁니다.
    int menu =
        GraphicsEnvironment.isHeadless()
            ? KeyEvent.CTRL_DOWN_MASK
            : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    im.put(KeyStroke.getKeyStroke(KeyEvent.VK_K, menu), OPEN);
    im.put(KeyStroke.getKeyStroke(KeyEvent.VK_K, KeyEvent.CTRL_DOWN_MASK), OPEN);
    im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CLOSE);
    // 해당 없을 때는 꺼진 액션이라 키를 가로채지 않습니다(같은 창의 다른 Esc 동작이 그대로 동작).
    keyRoot.getActionMap().put(OPEN, action(this::toggle, this::hasFactory));
    keyRoot.getActionMap().put(CLOSE, action(this::close, this::isOpen));
  }

  private static AbstractAction action(Runnable r, BooleanSupplier when) {
    return new AbstractAction() {
      private static final long serialVersionUID = 1L;

      @Override
      public boolean isEnabled() {
        return when.getAsBoolean();
      }

      @Override
      public void actionPerformed(java.awt.event.ActionEvent e) {
        r.run();
      }
    };
  }

  /** 팔레트 팩토리를 정합니다. null이면 단축키가 아무것도 하지 않습니다. */
  void setFactory(Supplier<JComponent> f) {
    this.factory = f;
  }

  /** 팩토리가 있으면 true입니다. */
  boolean hasFactory() {
    return factory != null;
  }

  /** 열려 있으면 true입니다. */
  public boolean isOpen() {
    return panel != null;
  }

  /** 열려 있으면 닫고, 닫혀 있으면 엽니다. */
  void toggle() {
    if (isOpen()) {
      close();
    } else {
      open();
    }
  }

  /** 팔레트를 엽니다. 팩토리가 없거나 이미 열려 있으면 아무것도 하지 않습니다. */
  public void open() {
    if (factory == null || isOpen()) {
      return;
    }
    JComponent content = factory.get();
    scrim = new Scrim();
    scrim.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent e) {
            close();
          }
        });
    focusBefore = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
    panel = new GlassSurface(backdrop, GlassStyle.PANEL, 18);
    // Tab이 팔레트 밖(덮개 뒤 화면)으로 빠져나가지 않게 합니다.
    panel.setFocusCycleRoot(true);
    panel.setLayout(new BorderLayout());
    panel.add(content, BorderLayout.CENTER);
    panel.putClientProperty(CommandHook.class, this);
    stage.add(scrim, JLayeredPane.MODAL_LAYER, 0);
    stage.add(panel, JLayeredPane.MODAL_LAYER, 0);
    offset = -ENTER_OFFSET;
    layout();
    animateTo(0, null);
    SwingUtilities.invokeLater(content::requestFocusInWindow);
  }

  /** 팔레트를 닫습니다. */
  public void close() {
    if (!isOpen()) {
      return;
    }
    GlassSurface closing = panel;
    Scrim closingScrim = scrim;
    panel = null;
    scrim = null;
    stage.remove(closing);
    stage.remove(closingScrim);
    stage.repaint();
    if (anim != null) {
      anim.cancel();
    }
    // 열기 전 초점 자리로 돌려줍니다.
    Component back = focusBefore;
    focusBefore = null;
    if (back != null && back.isShowing()) {
      back.requestFocusInWindow();
    }
  }

  /** 팔레트 안의 컴포넌트에서 부르면 그 팔레트를 닫습니다. 팔레트 밖이면 아무것도 하지 않습니다. */
  public static void closeFrom(Component inside) {
    for (Component c = inside; c != null; c = c.getParent()) {
      if (c instanceof JComponent jc && jc.getClientProperty(CommandHook.class) != null) {
        ((CommandHook) jc.getClientProperty(CommandHook.class)).close();
        return;
      }
    }
  }

  /** 레이어드 패널 크기에 맞춰 덮개와 패널 위치를 다시 잡습니다. 셸이 배치할 때 부릅니다. */
  void layout() {
    if (!isOpen()) {
      return;
    }
    scrim.setBounds(0, 0, stage.getWidth(), stage.getHeight());
    int pad = panel.getInsets().top; // 테두리가 없으므로 그림자 여백과 같습니다
    Dimension pref = panel.getPreferredSize();
    int w = Math.min(MAX_WIDTH, stage.getWidth() - SIDE_GAP * 2) + pad * 2;
    int maxH = stage.getHeight() * 7 / 10;
    int h = Math.min(pref.height, maxH);
    int x = (stage.getWidth() - w) / 2;
    int y = stage.getHeight() / 7 - pad + (int) Math.round(offset);
    panel.setBounds(x, y, w, h);
    panel.revalidate();
  }

  private void animateTo(double target, Runnable done) {
    if (anim != null) {
      anim.cancel();
    }
    anim =
        Animator.animate(
            offset,
            target,
            SpringSpec.SNAPPY,
            v -> {
              offset = v;
              layout();
            },
            done);
  }

  /** 팔레트 뒤를 옅게 덮는 막입니다. */
  private static final class Scrim extends JComponent {
    private static final long serialVersionUID = 1L;

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setColor(new Color(0, 0, 0, Theme.isDark() ? 110 : 56));
        g.fillRect(0, 0, getWidth(), getHeight());
      } finally {
        g.dispose();
      }
    }
  }
}
