package market.ui.motion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 스프링 물리와 애니메이터의 동작을 검사합니다. */
class SpringTest {

  private static final double FRAME = 1.0 / 60;

  @AfterEach
  void resetReducedMotion() {
    Animator.reducedMotion(false);
  }

  @Test
  void settlesNearTarget() {
    Spring s = new Spring(SpringSpec.SNAPPY, 0);
    s.target(1);
    double t = 0;
    while (t < 1.0) {
      s.step(FRAME);
      t += FRAME;
    }
    assertTrue(Math.abs(s.value() - 1) < 0.001, "값: " + s.value());
    assertTrue(s.atRest());
  }

  @Test
  void bouncyOvershoots() {
    Spring s = new Spring(SpringSpec.BOUNCY, 0);
    s.target(1);
    double max = 0;
    for (int i = 0; i < 120; i++) {
      s.step(FRAME);
      max = Math.max(max, s.value());
    }
    assertTrue(max > 1.05, "최댓값: " + max);
  }

  @Test
  void retargetIsContinuous() {
    Spring s = new Spring(SpringSpec.SNAPPY, 0);
    s.target(1);
    double prev = s.value();
    for (int i = 0; i < 120; i++) {
      if (i == 5) {
        // 움직이는 도중 반대 방향으로 목표를 바꿉니다.
        s.target(0);
      }
      s.step(FRAME);
      assertTrue(Math.abs(s.value() - prev) < 0.2, i + "번째 프레임 변화가 큽니다");
      prev = s.value();
    }
    assertTrue(s.atRest());
    assertEquals(0, s.value(), 0.001);
  }

  @Test
  void reducedMotionJumps() throws Exception {
    Animator.reducedMotion(true);
    List<Double> frames = new ArrayList<>();
    CountDownLatch done = new CountDownLatch(1);
    SwingUtilities.invokeAndWait(
        () -> Animator.animate(0, 1, SpringSpec.GENTLE, frames::add, done::countDown));
    assertTrue(done.await(1, TimeUnit.SECONDS));
    SwingUtilities.invokeAndWait(() -> assertEquals(List.of(1.0), frames));
  }
}
