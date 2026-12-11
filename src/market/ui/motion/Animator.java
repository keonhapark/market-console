package market.ui.motion;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** 앱의 모든 움직임에 쓰는 스프링 애니메이터입니다. 프레임 콜백은 항상 EDT에서 호출됩니다. */
public final class Animator {

  /** 프레임 간격(밀리초)입니다. 약 60Hz입니다. */
  private static final int FRAME_MS = 16;

  private static volatile boolean reducedMotion;

  /** 움직이는 애니메이션들입니다. EDT에서만 다룹니다. */
  private static final List<Animation> ACTIVE = new ArrayList<>();

  private static final Timer TICKER = new Timer(FRAME_MS, e -> tick());

  private static long lastTick;

  static {
    TICKER.setCoalesce(true);
  }

  private Animator() {}

  /**
   * 모션 줄이기를 켜거나 끕니다. 켜면 새 애니메이션은 움직임 없이 바로 끝 값으로 이동합니다.
   *
   * @param on 모션 줄이기 여부
   */
  public static void reducedMotion(boolean on) {
    reducedMotion = on;
  }

  /** 모션 줄이기가 켜져 있으면 true입니다. */
  public static boolean isReducedMotion() {
    return reducedMotion;
  }

  /**
   * from에서 to까지 스프링으로 움직입니다.
   *
   * @param from 시작 값
   * @param to 끝 값
   * @param s 스프링 특성
   * @param onFrame 프레임마다 현재 값을 받는 콜백(EDT)
   * @param onDone 멈췄을 때 한 번 호출되는 콜백(EDT, null 가능)
   * @return 취소·목표 변경에 쓰는 손잡이
   * @throws IllegalArgumentException from이나 to가 유한한 수가 아니면
   */
  public static Animation animate(
      double from, double to, SpringSpec s, DoubleConsumer onFrame, Runnable onDone) {
    requireFinite(from, "from");
    requireFinite(to, "to");
    if (reducedMotion) {
      Animation finished = new Animation(null, to, onFrame, onDone);
      runOnEdt(() -> {
        if (!finished.isCancelled()) {
          finished.finish();
        }
      });
      return finished;
    }
    Spring spring = new Spring(s, from);
    spring.target(to);
    Animation animation = new Animation(spring, to, onFrame, onDone);
    runOnEdt(() -> {
      if (!animation.isCancelled()) {
        animation.start(from);
        schedule(animation);
      }
    });
    return animation;
  }

  /** 공용 타이머에 올립니다(EDT). 타이머 하나가 살아 있는 애니메이션 전체를 한 틱에 돌립니다. */
  static void schedule(Animation a) {
    if (!ACTIVE.contains(a)) {
      ACTIVE.add(a);
    }
    if (!TICKER.isRunning()) {
      lastTick = System.nanoTime();
      TICKER.start();
    }
  }

  static boolean isActive(Animation a) {
    return ACTIVE.contains(a);
  }

  /** 지금 움직이는 애니메이션 수입니다(테스트용). */
  static int activeCount() {
    return ACTIVE.size();
  }

  private static void tick() {
    long now = System.nanoTime();
    double dt = (now - lastTick) / 1e9;
    lastTick = now;
    // 콜백 안에서 새 애니메이션이 생기거나 취소될 수 있으므로 복사본으로 돕니다.
    for (Animation a : new ArrayList<>(ACTIVE)) {
      if (a.isCancelled() || !a.step(dt)) {
        ACTIVE.remove(a);
      }
    }
    if (ACTIVE.isEmpty()) {
      TICKER.stop();
    }
  }

  static void requireFinite(double v, String name) {
    if (!Double.isFinite(v)) {
      throw new IllegalArgumentException(name + "은(는) 유한한 수여야 합니다: " + v);
    }
  }

  private static void runOnEdt(Runnable r) {
    if (SwingUtilities.isEventDispatchThread()) {
      r.run();
    } else {
      SwingUtilities.invokeLater(r);
    }
  }
}
