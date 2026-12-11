package market.ui.motion;

/**
 * 감쇠 스프링 하나의 상태입니다. EDT 한 곳에서만 다루는 것을 전제로 하며 스레드 안전하지 않습니다.
 *
 * <p>반암시적 오일러(속도를 먼저 갱신하고 그 속도로 위치를 갱신)로 적분하고, 프레임 간격이 들쭉날쭉해도 결과가 같도록 1/120초 고정 하위 스텝으로 나눕니다.
 */
public final class Spring {

  /** 하위 스텝 길이(초)입니다. */
  private static final double SUB_STEP = 1.0 / 120;

  /** 한 번의 step에서 처리하는 최대 시간입니다. 창이 멈췄다 돌아와도 한꺼번에 튀지 않게 합니다. */
  private static final double MAX_DT = 0.25;

  /** 목표와의 거리가 이보다 작고 속도도 충분히 작으면 멈춘 것으로 봅니다. */
  private static final double REST_DISTANCE = 0.0005;

  private static final double REST_VELOCITY = 0.005;

  private final double stiffness;
  private final double dampingCoeff;
  private double value;
  private double velocity;
  private double target;
  private double leftover;

  /**
   * 주어진 값에 멈춰 있는 스프링을 만듭니다.
   *
   * @param s 강성과 감쇠비
   * @param value 시작 값(목표도 같은 값)
   */
  public Spring(SpringSpec s, double value) {
    this.stiffness = s.stiffness();
    // 감쇠비 ζ에서 감쇠 계수 c = 2ζ√(km), m = 1
    this.dampingCoeff = 2 * s.damping() * Math.sqrt(s.stiffness());
    this.value = value;
    this.target = value;
  }

  /** 목표 값을 바꿉니다. 현재 값과 속도는 그대로 이어지므로 움직임이 끊기지 않습니다. */
  public void target(double t) {
    this.target = t;
  }

  /**
   * 시간을 진행합니다.
   *
   * @param dtSeconds 지난 시간(초)
   * @return 아직 움직이는 중이면 true, 멈췄으면 false
   */
  public boolean step(double dtSeconds) {
    if (atRest()) {
      return false;
    }
    leftover += Math.min(Math.max(dtSeconds, 0), MAX_DT);
    while (leftover >= SUB_STEP) {
      double accel = -stiffness * (value - target) - dampingCoeff * velocity;
      velocity += accel * SUB_STEP;
      value += velocity * SUB_STEP;
      leftover -= SUB_STEP;
    }
    if (Math.abs(value - target) < REST_DISTANCE && Math.abs(velocity) < REST_VELOCITY) {
      // 충분히 가까우면 목표에 정확히 붙여 미세한 떨림을 없앱니다.
      value = target;
      velocity = 0;
      leftover = 0;
      return false;
    }
    return true;
  }

  /** 현재 값을 돌려줍니다. */
  public double value() {
    return value;
  }

  /** 목표에 도달해 멈춰 있으면 true입니다. */
  public boolean atRest() {
    return value == target && velocity == 0;
  }
}
