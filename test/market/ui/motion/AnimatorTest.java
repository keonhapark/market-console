package market.ui.motion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AnimatorTest {

  @BeforeEach
  void motionOn() {
    Animator.reducedMotion(false);
  }

  @Test
  void retargetKeepsVelocityAndEndsAtNewTarget() throws Exception {
    List<Double> frames = new ArrayList<>();
    CountDownLatch done = new CountDownLatch(1);
    AtomicReference<Animation> ref = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> ref.set(Animator.animate(0, 100, SpringSpec.SNAPPY, frames::add, done::countDown)));
    Thread.sleep(80);
    SwingUtilities.invokeAndWait(() -> ref.get().retarget(-50));
    assertTrue(done.await(3, TimeUnit.SECONDS));
    SwingUtilities.invokeAndWait(() -> {
      assertEquals(-50, frames.get(frames.size() - 1), 1e-9);
      assertEquals(-50, ref.get().value(), 1e-9);
      // 방향을 틀 때 값이 튀지 않습니다(프레임 사이 변화가 작음).
      for (int i = 1; i < frames.size(); i++) {
        assertTrue(Math.abs(frames.get(i) - frames.get(i - 1)) < 40, "프레임 " + i);
      }
      assertFalse(ref.get().isRunning());
    });
  }

  @Test
  void retargetAfterFinishRunsAgain() throws Exception {
    Animator.reducedMotion(false);
    AtomicInteger doneCount = new AtomicInteger();
    CountDownLatch first = new CountDownLatch(1);
    CountDownLatch second = new CountDownLatch(2);
    AtomicReference<Animation> ref = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() ->
        ref.set(
            Animator.animate(
                0,
                1,
                SpringSpec.SNAPPY,
                v -> {},
                () -> {
                  doneCount.incrementAndGet();
                  first.countDown();
                  second.countDown();
                })));
    assertTrue(first.await(3, TimeUnit.SECONDS));
    SwingUtilities.invokeAndWait(() -> ref.get().retarget(2));
    assertTrue(second.await(3, TimeUnit.SECONDS));
    assertEquals(2, doneCount.get());
    SwingUtilities.invokeAndWait(() -> assertEquals(2, ref.get().value(), 1e-9));
  }

  @Test
  void cancelInLastFrameSkipsOnDone() throws Exception {
    AtomicInteger doneCount = new AtomicInteger();
    AtomicReference<Animation> ref = new AtomicReference<>();
    CountDownLatch last = new CountDownLatch(1);
    SwingUtilities.invokeAndWait(() ->
        ref.set(
            Animator.animate(
                0,
                1,
                SpringSpec.SNAPPY,
                v -> {
                  if (v == 1.0) {
                    ref.get().cancel();
                    last.countDown();
                  }
                },
                doneCount::incrementAndGet)));
    assertTrue(last.await(3, TimeUnit.SECONDS));
    SwingUtilities.invokeAndWait(() -> {});
    assertEquals(0, doneCount.get());
  }

  @Test
  void nonFiniteRejected() {
    assertThrows(
        IllegalArgumentException.class,
        () -> Animator.animate(Double.NaN, 1, SpringSpec.GENTLE, v -> {}, null));
    assertThrows(
        IllegalArgumentException.class,
        () -> Animator.animate(0, Double.POSITIVE_INFINITY, SpringSpec.GENTLE, v -> {}, null));
  }

  @Test
  void oneSharedTimerDrivesManyAnimations() throws Exception {
    CountDownLatch done = new CountDownLatch(20);
    AtomicInteger peak = new AtomicInteger();
    SwingUtilities.invokeAndWait(() -> {
      for (int i = 0; i < 20; i++) {
        Animator.animate(0, i + 1, SpringSpec.GENTLE, v -> {}, done::countDown);
      }
      peak.set(Animator.activeCount());
    });
    assertEquals(20, peak.get());
    assertTrue(done.await(5, TimeUnit.SECONDS));
    int[] left = {-1};
    SwingUtilities.invokeAndWait(() -> left[0] = Animator.activeCount());
    assertEquals(0, left[0]);
  }
}
