package market.ui.motion;

/**
 * 스프링의 강성과 감쇠비입니다. 질량은 1로 둡니다.
 *
 * @param stiffness 강성 k (클수록 빠르게 목표에 다가갑니다)
 * @param damping 감쇠비 ζ (1이면 임계 감쇠, 1보다 작으면 목표를 지나쳤다가 돌아옵니다)
 */
public record SpringSpec(double stiffness, double damping) {

  /** 빠르고 거의 튀지 않는 기본 움직임입니다. 사이드바, 화면 전환에 씁니다. */
  public static final SpringSpec SNAPPY = new SpringSpec(700, 0.8);

  /** 느긋하게 자리 잡는 움직임입니다. 색 전환, 카드 재배치에 씁니다. */
  public static final SpringSpec GENTLE = new SpringSpec(300, 0.9);

  /** 목표를 살짝 지나쳤다가 돌아오는 움직임입니다. 토스트 등장, 강조에 씁니다. */
  public static final SpringSpec BOUNCY = new SpringSpec(500, 0.55);

  /** 강성과 감쇠비는 양수여야 합니다. */
  public SpringSpec {
    if (Double.isNaN(stiffness) || stiffness <= 0 || Double.isNaN(damping) || damping <= 0) {
      throw new IllegalArgumentException("강성과 감쇠비는 0보다 커야 합니다");
    }
  }
}
