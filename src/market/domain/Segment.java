package market.domain;

/** 고객 등급(C4). */
public enum Segment {
  VIP("VIP"),
  AT_RISK("이탈 위험"),
  NEW("신규"),
  LOYAL("단골"),
  REGULAR("일반");

  private final String label;

  Segment(String label) {
    this.label = label;
  }

  /**
   * 화면에 보여 줄 한국어 이름을 돌려줍니다.
   *
   * @return 한국어 이름
   */
  public String label() {
    return label;
  }
}
