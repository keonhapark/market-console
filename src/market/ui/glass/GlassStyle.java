package market.ui.glass;

import java.awt.Color;

/**
 * 유리 한 장의 모양새입니다. 길이는 논리 px입니다.
 *
 * @param blurRadius 박스 블러 반경(2회 적용해 가우시안에 가깝게 만듭니다)
 * @param refraction 가장자리 굴절 세기(최대 변위 px). 0이면 굴절하지 않습니다
 * @param chroma 색수차 폭. 0.10이면 빨강 1.10배, 초록 1.00배, 파랑 0.90배로 변위합니다
 * @param tint 유리 위에 덮는 색. null이면 현재 테마의 기본 틴트를 씁니다
 * @param reduced true이면 블러만 하고 굴절·색수차를 하지 않습니다(유리 효과 줄이기)
 */
public record GlassStyle(
    double blurRadius, double refraction, double chroma, Color tint, boolean reduced) {

  /** 상단바용입니다. 굴절 없이 블러만 씁니다(그림자·테두리 광택은 GlassSurface가 그립니다). */
  public static final GlassStyle BAR = new GlassStyle(12, 0, 0, null, false);

  /** 명령 팔레트, 모달, 토스트처럼 떠 있는 패널용입니다. */
  public static final GlassStyle PANEL = new GlassStyle(14, 0, 0, null, false);

  /** 알약 모양 버튼·일괄 작업 바용입니다. */
  public static final GlassStyle PILL = new GlassStyle(10, 0, 0, null, false);

  /** 블러만 쓰는 가벼운 유리입니다. 느린 환경이나 "유리 효과 줄이기"에서 씁니다. */
  public static final GlassStyle REDUCED = new GlassStyle(8, 0, 0, null, true);

  /** 반경과 세기는 0 이상이어야 합니다. */
  public GlassStyle {
    if (blurRadius < 0 || refraction < 0 || chroma < 0) {
      throw new IllegalArgumentException("유리 스타일 값은 0 이상이어야 합니다");
    }
  }

  /** 굴절을 실제로 계산해야 하면 true입니다. */
  boolean refracts() {
    return !reduced && refraction > 0;
  }
}
