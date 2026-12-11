package market.ui.motion;

import javax.swing.Timer;

/** {@link Animator#animate}가 돌려주는 진행 중인 애니메이션의 손잡이입니다. */
public final class Animation {

  private final Timer timer;
  private boolean cancelled;

  Animation(Timer timer) {
    this.timer = timer;
  }

  /** 애니메이션을 멈춥니다. 이후 onFrame과 onDone은 호출되지 않습니다. EDT에서 호출합니다. */
  public void cancel() {
    cancelled = true;
    if (timer != null) {
      timer.stop();
    }
  }

  /** 아직 프레임을 그리는 중이면 true입니다. */
  public boolean isRunning() {
    return !cancelled && timer != null && timer.isRunning();
  }

  boolean isCancelled() {
    return cancelled;
  }
}
