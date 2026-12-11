package market.ui.motion;

import java.util.function.DoubleConsumer;

/**
 * {@link Animator#animate}가 돌려주는 진행 중인 애니메이션의 손잡이입니다. {@link #retarget}으로 목표를 바꾸면 지금 속도를 이어받아 자연스럽게
 * 방향을 틉니다(연타, 연속 갱신). 이 손잡이의 메서드는 EDT에서 부릅니다({@link #cancel()}은 어느 스레드에서나 됩니다).
 */
public final class Animation {

  private final Spring spring;
  private final DoubleConsumer onFrame;
  private final Runnable onDone;
  private double target;
  private volatile boolean cancelled;
  private boolean finished;

  /** spring이 null이면 움직임 없이 끝 값으로 바로 가는 애니메이션(모션 줄이기)입니다. */
  Animation(Spring spring, double target, DoubleConsumer onFrame, Runnable onDone) {
    this.spring = spring;
    this.target = target;
    this.onFrame = onFrame;
    this.onDone = onDone;
  }

  /** 애니메이션을 멈춥니다. 이후 onFrame과 onDone은 호출되지 않습니다. */
  public void cancel() {
    cancelled = true;
  }

  /** 아직 프레임을 그리는 중이면 true입니다. */
  public boolean isRunning() {
    return !cancelled && !finished && spring != null && Animator.isActive(this);
  }

  /** 지금 값입니다. 모션 줄이기 중이면 목표 값입니다. */
  public double value() {
    return spring == null ? target : spring.value();
  }

  /**
   * 목표를 바꿉니다. 움직이는 중이면 지금 위치와 속도에서 새 목표로 이어 가고, 이미 멈췄으면 지금 값에서 다시 움직입니다(멈추면 onDone이 다시 불립니다). 취소한
   * 애니메이션에는 효과가 없습니다.
   *
   * @param to 새 목표
   * @throws IllegalArgumentException 유한한 수가 아니면
   */
  public void retarget(double to) {
    Animator.requireFinite(to, "to");
    if (cancelled) {
      return;
    }
    target = to;
    if (spring == null) {
      finished = false;
      finish();
      return;
    }
    spring.target(to);
    if (finished) {
      finished = false;
      Animator.schedule(this);
    }
  }

  boolean isCancelled() {
    return cancelled;
  }

  /** 한 프레임 진행합니다. 계속 움직이면 true입니다. */
  boolean step(double dt) {
    if (spring.step(dt)) {
      onFrame.accept(spring.value());
      return true;
    }
    finish();
    return false;
  }

  void start(double from) {
    onFrame.accept(from);
  }

  /** 끝 값을 알리고, 그 사이 취소되지 않았으면 onDone을 부릅니다. */
  void finish() {
    finished = true;
    onFrame.accept(target);
    if (!cancelled && onDone != null) {
      onDone.run();
    }
  }
}
