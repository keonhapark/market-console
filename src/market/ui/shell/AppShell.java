package market.ui.shell;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import market.app.AppContext;
import market.ui.components.Toast;
import market.ui.glass.Backdrop;

/**
 * 앱 창의 뼈대입니다. 왼쪽 사이드바, 오른쪽 콘텐츠, 콘텐츠 위에 떠 있는 유리 상단바로 되어 있습니다.
 *
 * <ul>
 *   <li>콘텐츠는 상단바 아래로 스크롤됩니다. 콘텐츠 층이 {@link Backdrop}이고 그 아래에 {@link AmbientBackground}가 깔립니다.
 *   <li>창 너비가 {@value #COLLAPSE_BELOW}px 미만이면 사이드바가 저절로 접히고, 다시 넓어지면 펼쳐집니다(사용자가 직접 접은 경우는 그대로).
 *   <li>Ctrl+K(맥은 ⌘K)는 {@link #setCommandPalette}로 붙인 명령 팔레트를 띄웁니다.
 * </ul>
 *
 * <p>창({@link #frame()})은 처음 필요할 때 만듭니다. 그래서 화면이 없는 환경(테스트)에서도 셸을 만들고 화면 전환을 시험할 수 있습니다.
 */
public final class AppShell {

  /** 이 너비(px) 미만이면 사이드바를 접습니다. */
  public static final int COLLAPSE_BELOW = 1100;

  private static final int BAR_MARGIN = 16;
  private static final int CONTENT_PAD = 28;

  private final AppContext ctx;
  private final PageRegistry registry;
  private final Router router;
  private final Sidebar sidebar;
  private final Root root = new Root();
  private final JLayeredPane stage = new JLayeredPane();
  private final ContentLayer content = new ContentLayer();
  private final AmbientBackground ambient = new AmbientBackground();
  private final JScrollPane scroll;
  private final TopBar topBar;
  private final CommandHook commandHook;
  private final Timer glassRefresh;
  private JFrame frame;
  private boolean autoCollapsed;

  /**
   * 셸을 만듭니다. 창은 아직 만들지 않습니다. EDT에서 부릅니다.
   *
   * @param ctx 서비스 조립(화면들이 씁니다). 테스트에서는 null이어도 됩니다
   * @param registry 화면 등록부
   */
  public AppShell(AppContext ctx, PageRegistry registry) {
    this.ctx = ctx;
    this.registry = registry;
    this.router = new Router(registry);
    this.sidebar = new Sidebar(registry.ordered(), this::navigate);
    this.topBar = new TopBar(content, this::openCommandPalette);
    ViewHolder holder = new ViewHolder(router.view());
    holder.setBorder(
        BorderFactory.createEmptyBorder(
            BAR_MARGIN + TopBar.HEIGHT + CONTENT_PAD - 8, CONTENT_PAD, CONTENT_PAD, CONTENT_PAD));
    scroll = new JScrollPane(holder);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    scroll.setOpaque(false);
    scroll.getViewport().setOpaque(false);
    scroll.getVerticalScrollBar().setUnitIncrement(24);
    content.setLayout(null);
    content.add(scroll);
    content.add(ambient);
    stage.add(content, JLayeredPane.DEFAULT_LAYER);
    stage.add(topBar, JLayeredPane.PALETTE_LAYER);
    root.add(sidebar, BorderLayout.WEST);
    root.add(stage, BorderLayout.CENTER);
    commandHook = new CommandHook(stage, root, content);
    sidebar.addWidthListener(root::revalidate);
    router.addListener(this::pageShown);
    // 스크롤하면 상단바 유리 뒤가 바뀝니다. 스크롤된 동안에는 데이터 갱신도 비치도록 가끔 다시 그립니다.
    scroll.getViewport().addChangeListener(e -> topBar.setDirty());
    glassRefresh =
        new Timer(
            500,
            e -> {
              if (scroll.getViewport().getViewPosition().y > 0) {
                topBar.setDirty();
              }
            });
    glassRefresh.start();
    Toast.setHost(stage);
  }

  /** 서비스 조립입니다. */
  public AppContext ctx() {
    return ctx;
  }

  /** 화면 등록부입니다. */
  public PageRegistry registry() {
    return registry;
  }

  /**
   * 창을 띄웁니다. 아직 화면이 없으면 사이드바 첫 화면으로 갑니다. EDT에서 부릅니다.
   *
   * @throws java.awt.HeadlessException 화면이 없는 환경이면
   */
  public void open() {
    JFrame f = frame();
    if (router.current() == null && !registry.ordered().isEmpty()) {
      navigate(registry.ordered().get(0).id());
    }
    f.setVisible(true);
  }

  /**
   * 앱 창입니다. 처음 부를 때 만듭니다(1440×900, 최소 960×640, 화면 가운데).
   *
   * @throws java.awt.HeadlessException 화면이 없는 환경이면
   */
  public JFrame frame() {
    if (frame == null) {
      frame = new JFrame("마켓 콘솔");
      frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
      frame.setContentPane(root);
      frame.setMinimumSize(new Dimension(960, 640));
      Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
      frame.setSize(Math.min(1440, screen.width - 40), Math.min(900, screen.height - 40));
      frame.setLocationRelativeTo(null);
    }
    return frame;
  }

  /**
   * 화면을 바꿉니다. EDT에서 부릅니다.
   *
   * @param pageId 화면 id
   * @throws IllegalArgumentException 등록되지 않은 id면
   */
  public void navigate(String pageId) {
    router.navigate(pageId);
  }

  /** 지금 화면입니다. 아직 없으면 null입니다. */
  public Page currentPage() {
    return router.current();
  }

  /**
   * 명령 팔레트를 붙입니다. Ctrl+K(맥은 ⌘K)를 누르거나 상단바 단추를 누르면 팩토리로 새 팔레트를 만들어 유리 오버레이로 띄웁니다. 팔레트는 항목을 고른 뒤
   * {@link CommandHook#closeFrom(Component)}로 닫습니다.
   *
   * @param paletteFactory 팔레트 컴포넌트를 만드는 함수. null이면 떼어 냅니다
   */
  public void setCommandPalette(Supplier<JComponent> paletteFactory) {
    commandHook.setFactory(paletteFactory);
    topBar.setCommandVisible(paletteFactory != null);
  }

  /** 명령 팔레트를 엽니다(붙어 있을 때). */
  public void openCommandPalette() {
    commandHook.open();
  }

  /** 명령 팔레트가 열려 있으면 닫습니다. */
  public void closeCommandPalette() {
    commandHook.close();
  }

  /**
   * 상단바 오른쪽의 LIVE 표시를 바꿉니다. 시뮬레이터가 씁니다.
   *
   * @param textOrNull 표시할 글자(예: "LIVE · 2배속"). null이면 숨깁니다
   */
  public void setLiveIndicator(String textOrNull) {
    topBar.setLive(textOrNull);
  }

  /** 토스트를 띄울 레이어드 패널입니다. */
  public JLayeredPane toastHost() {
    return stage;
  }

  // ---- 테스트·내부용 ----

  JComponent root() {
    return root;
  }

  Sidebar sidebar() {
    return sidebar;
  }

  TopBar topBar() {
    return topBar;
  }

  CommandHook commandHook() {
    return commandHook;
  }

  private void pageShown(Page p) {
    sidebar.setActive(p.id());
    topBar.setTitle(p.title());
    scroll.getViewport().setViewPosition(new java.awt.Point(0, 0));
    topBar.setDirty();
  }

  /** 창 너비에 따라 사이드바를 접거나 폅니다. 사용자가 직접 접었다면 넓어져도 그대로 둡니다. */
  void applyResponsive(int width) {
    if (width <= 0) {
      return;
    }
    if (width < COLLAPSE_BELOW && !sidebar.isCollapsed()) {
      autoCollapsed = true;
      sidebar.setCollapsed(true);
    } else if (width >= COLLAPSE_BELOW && autoCollapsed) {
      autoCollapsed = false;
      sidebar.setCollapsed(false);
    }
  }

  private void layoutStage() {
    int w = stage.getWidth();
    int h = stage.getHeight();
    content.setBounds(0, 0, w, h);
    ambient.setBounds(0, 0, w, h);
    scroll.setBounds(0, 0, w, h);
    int pad = topBar.getInsets().top; // 상단바는 테두리가 없으므로 그림자 여백과 같습니다
    topBar.setBounds(
        BAR_MARGIN - pad, BAR_MARGIN - pad, w - BAR_MARGIN * 2 + pad * 2, TopBar.HEIGHT + pad * 2);
    commandHook.layout();
  }

  /** 창의 내용 패널입니다. 배치할 때마다 너비에 맞춰 사이드바를 접거나 폅니다. */
  private final class Root extends JPanel {
    private static final long serialVersionUID = 1L;

    Root() {
      super(new BorderLayout());
    }

    @Override
    public void doLayout() {
      applyResponsive(getWidth());
      super.doLayout();
      layoutStage();
    }
  }

  /** 콘텐츠 층(배경 + 스크롤 영역)입니다. 유리 뒤를 그릴 때 이 층만 그립니다. */
  private static final class ContentLayer extends JPanel implements Backdrop {
    private static final long serialVersionUID = 1L;

    ContentLayer() {
      setOpaque(true);
    }

    @Override
    public boolean isOptimizedDrawingEnabled() {
      return false; // 배경과 스크롤 영역이 겹칩니다
    }

    @Override
    public void paintBackdrop(Graphics2D g, Rectangle area) {
      Graphics2D cg = (Graphics2D) g.create();
      try {
        cg.clip(area);
        paint(cg);
      } finally {
        cg.dispose();
      }
    }
  }

  /** 화면을 뷰포트 너비에 맞추고, 높이가 넘치면 세로로만 스크롤하게 하는 감싸개입니다. */
  private static final class ViewHolder extends JPanel implements Scrollable {
    private static final long serialVersionUID = 1L;

    ViewHolder(JComponent view) {
      super(new BorderLayout());
      setOpaque(false);
      add(view, BorderLayout.CENTER);
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
      return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) {
      return 24;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
      return orientation == SwingConstants.VERTICAL ? r.height - 80 : r.width;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
      return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
      return getParent() instanceof JViewport vp && vp.getHeight() > getPreferredSize().height;
    }
  }
}
