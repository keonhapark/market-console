package market.ui.motion;

import java.util.function.DoubleConsumer;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** 앱의 모든 움직임에 쓰는 스프링 애니메이터입니다. 프레임 콜백은 항상 EDT에서 호출됩니다. */
public final class Animator {

  /** 프레임 간격(밀리초)입니다. 약 60Hz입니다. */
  private static final int FRAME_MS = 16;

  private static volatile boolean reducedMotion;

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
   * @return 취소에 쓰는 손잡이
   */
  public static Animation animate(
      double from, double to, SpringSpec s, DoubleConsumer onFrame, Runnable onDone) {
    if (reducedMotion) {
      Animation finished = new Animation(null);
      runOnEdt(() -> {
        if (!finished.isCancelled()) {
          finish(to, onFrame, onDone);
        }
      });
      return finished;
    }
    Spring spring = new Spring(s, from);
    spring.target(to);
    Timer timer = new Timer(FRAME_MS, null);
    Animation animation = new Animation(timer);
    long[] last = {System.nanoTime()};
    timer.addActionListener(e -> {
      if (animation.isCancelled()) {
        return;
      }
      long now = System.nanoTime();
      double dt = (now - last[0]) / 1e9;
      last[0] = now;
      if (spring.step(dt)) {
        onFrame.accept(spring.value());
      } else {
        timer.stop();
        finish(to, onFrame, onDone);
      }
    });
    timer.setCoalesce(true);
    runOnEdt(() -> {
      if (!animation.isCancelled()) {
        last[0] = System.nanoTime();
        onFrame.accept(from);
        timer.start();
      }
    });
    return animation;
  }

  private static void finish(double to, DoubleConsumer onFrame, Runnable onDone) {
    onFrame.accept(to);
    if (onDone != null) {
      onDone.run();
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
