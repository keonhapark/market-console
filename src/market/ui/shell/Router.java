package market.ui.shell;

import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JPanel;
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
    if (next == current) {
      return;
    }
    Page prev = current;
    BufferedImage snapshot = prev == null ? null : stage.snapshot();
    if (prev != null) {
      prev.onHide();
    }
    current = next;
    stage.show(next.view(), snapshot);
    next.onShow();
    for (Consumer<Page> l : listeners) {
      l.accept(next);
    }
    if (anim != null) {
      anim.cancel();
    }
    anim = Animator.animate(0, 1, SpringSpec.SNAPPY, stage::setProgress, () -> stage.finish());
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

    BufferedImage snapshot() {
      if (getWidth() <= 0 || getHeight() <= 0) {
        return null;
      }
      BufferedImage img = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = img.createGraphics();
      try {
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
          g.drawImage(leaving, 0, 0, null);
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
