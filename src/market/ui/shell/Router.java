package market.ui.shell;

import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JPanel;
import market.ui.components.EmptyState;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;

/**
 * 화면 전환을 맡습니다. 이전 화면은 흐려지며 사라지고, 다음 화면은 8px 아래에서 스프링으로 올라옵니다. 동작 줄이기가 켜져 있으면 바로 바뀝니다({@link
 * Animator}가 처리).
 */
public final class Router {

  /** 다음 화면이 올라오기 시작하는 거리(px)입니다. */
  static final int ENTER_OFFSET = 8;

  private final PageRegistry registry;
  private final Stage stage = new Stage();
  private final List<Consumer<Page>> listeners = new ArrayList<>();
  private Page current;
  private boolean currentFailed;
  private Animation anim;

  /**
   * 라우터를 만듭니다.
   *
   * @param registry 화면 등록부
   */
  public Router(PageRegistry registry) {
    this.registry = registry;
  }

  /** 현재 화면을 담는 컴포넌트입니다. 셸이 스크롤 영역에 넣습니다. */
  public JComponent view() {
    return stage;
  }

  /** 지금 화면입니다. 아직 없으면 null입니다. */
  public Page current() {
    return current;
  }

  /** 화면이 바뀌면 새 화면을 받습니다. */
  public void addListener(Consumer<Page> l) {
    listeners.add(l);
  }

  /**
   * 화면을 바꿉니다. 이미 그 화면이면 아무것도 하지 않습니다. EDT에서 부릅니다.
   *
   * @param pageId 화면 id
   * @throws IllegalArgumentException 등록되지 않은 id면
   */
  public void navigate(String pageId) {
    Page next =
        registry
            .find(pageId)
            .orElseThrow(() -> new IllegalArgumentException("등록되지 않은 화면입니다: " + pageId));
    // 지난번에 이 화면을 여는 데 실패했다면 같은 id로 다시 시도할 수 있습니다.
    if (next == current && !currentFailed) {
      return;
    }
    boolean retry = next == current;
    Page prev = current;
    BufferedImage snapshot = prev == null ? null : stage.snapshot();
    if (prev != null && !retry) {
      runPageCallback(prev::onHide);
    }
    current = next;
    currentFailed = false;
    // 화면 코드(view, onShow)가 예외를 던져도 전환은 끝까지 진행합니다(오류는 전역 처리기로 알립니다).
    boolean animating = false;
    ShellFreeze.setRouter(true);
    try {
      JComponent view;
      try {
        view = next.view();
      } catch (RuntimeException e) { // NOPMD: 화면 코드의 어떤 예외도 셸을 멈추지 않게 합니다
        report(e);
        currentFailed = true;
        view = failedView(next);
      }
      stage.show(view, snapshot);
      if (!currentFailed && !runPageCallback(next::onShow)) {
        currentFailed = true;
      }
    } finally {
      try {
        for (Consumer<Page> l : listeners) {
          l.accept(next);
        }
        if (anim != null) {
          anim.cancel();
        }
        anim =
            Animator.animate(0, 1, SpringSpec.SNAPPY, stage::setProgress, this::finishTransition);
        animating = true;
      } finally {
        if (!animating) {
          ShellFreeze.setRouter(false);
        }
      }
    }
  }

  private void finishTransition() {
    try {
      stage.finish();
    } finally {
      ShellFreeze.setRouter(false);
    }
  }

  /**
   * 인자를 받는 화면의 {@link Page#onArgument}에 먼저 넘기고 화면을 바꿉니다. 이미 그 화면이면 onArgument만 불립니다.
   *
   * @param pageId 화면 id
   * @param arg 넘길 값(null이면 onArgument를 부르지 않음)
   * @throws IllegalArgumentException 등록되지 않은 id면
   */
  public void navigate(String pageId, Object arg) {
    Page next =
        registry
            .find(pageId)
            .orElseThrow(() -> new IllegalArgumentException("등록되지 않은 화면입니다: " + pageId));
    if (arg != null) {
      runPageCallback(() -> next.onArgument(arg));
    }
    navigate(pageId);
  }

  /** 지금 화면을 여는 중 예외가 났으면 true입니다. 이때는 같은 id로 navigate하면 다시 시도합니다. */
  public boolean currentFailed() {
    return currentFailed;
  }

  /** view()가 실패한 화면 대신 보여 줄 안내입니다. 다시 시도 단추가 같은 화면을 다시 엽니다. */
  private JComponent failedView(Page page) {
    String id = page.id();
    return new EmptyState("triangle-alert", "화면을 열지 못했습니다", "잠시 후 다시 시도해 보세요")
        .withAction("다시 시도", () -> navigate(id));
  }

  /** 화면 콜백을 실행하고, 예외가 나면 전역 예외 처리기(오류 토스트)로 넘깁니다. 정상이면 true입니다. */
  private static boolean runPageCallback(Runnable r) {
    try {
      r.run();
      return true;
    } catch (RuntimeException e) { // NOPMD: 화면 코드의 어떤 예외도 화면 전환을 막지 않게 합니다
      report(e);
      return false;
    }
  }

  /** 전역 예외 처리기(오류 토스트·로그)로 넘깁니다. 처리기가 없으면 표준 오류에 남깁니다. */
  private static void report(RuntimeException e) {
    Thread.UncaughtExceptionHandler h = Thread.getDefaultUncaughtExceptionHandler();
    if (h != null) {
      h.uncaughtException(Thread.currentThread(), e);
    } else {
      Thread.currentThread().getThreadGroup().uncaughtException(Thread.currentThread(), e);
    }
  }

  /** 현재 화면과, 전환 중이면 사라지는 이전 화면의 그림을 겹쳐 그립니다. */
  private static final class Stage extends JPanel {
    private static final long serialVersionUID = 1L;
    private transient BufferedImage leaving;
    private double progress = 1;

    Stage() {
      super(new BorderLayout());
      setOpaque(false);
    }

    void show(JComponent view, BufferedImage prevSnapshot) {
      removeAll();
      add(view, BorderLayout.CENTER);
      leaving = prevSnapshot;
      progress = 0;
      revalidate();
      repaint();
    }

    void setProgress(double p) {
      progress = p;
      repaint();
    }

    void finish() {
      leaving = null;
      progress = 1;
      repaint();
    }

    /** 지금 보이는 부분만 장치 배율로 찍습니다(긴 화면에서도 작고, 고해상도 화면에서도 선명). */
    BufferedImage snapshot() {
      Rectangle vis = getVisibleRect();
      if (vis.width <= 0 || vis.height <= 0) {
        return null;
      }
      double scale =
          getGraphicsConfiguration() == null
              ? 1
              : getGraphicsConfiguration().getDefaultTransform().getScaleX();
      BufferedImage img =
          new BufferedImage(
              (int) Math.ceil(vis.width * scale),
              (int) Math.ceil(vis.height * scale),
              BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = img.createGraphics();
      try {
        g.scale(scale, scale);
        g.translate(-vis.x, -vis.y);
        g.setClip(vis);
        paintChildren(g);
      } finally {
        g.dispose();
      }
      return img;
    }

    @Override
    protected void paintChildren(Graphics g0) {
      double p = Math.max(0, Math.min(1, progress));
      if (p >= 1 && leaving == null) {
        super.paintChildren(g0);
        return;
      }
      Graphics2D g = (Graphics2D) g0.create();
      try {
        if (leaving != null) {
          // 이전 화면은 진행의 앞쪽 절반 동안 흐려집니다.
          float out = (float) Math.max(0, 1 - p * 2);
          g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, out));
          // 이전 화면 그림은 지금 보이는 자리에 놓습니다(새 화면은 맨 위부터 보이므로).
          Rectangle vis = getVisibleRect();
          g.drawImage(leaving, vis.x, vis.y, vis.width, vis.height, null);
        }
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) p));
        g.translate(0, (1 - p) * ENTER_OFFSET);
        super.paintChildren(g);
      } finally {
        g.dispose();
      }
    }
  }
}
