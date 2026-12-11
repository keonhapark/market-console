package market.ui.theme;

import java.awt.Color;

/**
 * 화면 전체가 공유하는 디자인 토큰입니다. 색은 {@link DynamicPalette}가 만들고, 반경과 간격(px)은 시안 A/B 값입니다.
 *
 * @param bg 창 배경
 * @param surface 카드와 패널 배경
 * @param surfaceAlt 표 머리글, 세그먼트 컨트롤 같은 약한 배경
 * @param border 카드와 입력창 테두리
 * @param text 본문 글자
 * @param textMuted 보조 글자
 * @param accent 강조색(주 버튼, 선택 상태)
 * @param onAccent 강조색 위의 글자
 * @param accentSoft 선택된 메뉴처럼 옅은 강조 배경
 * @param success 성공 글자·아이콘
 * @param warning 경고 글자·아이콘
 * @param danger 위험 글자·아이콘
 * @param successSoft 성공 배지 배경
 * @param warningSoft 경고 배지 배경
 * @param dangerSoft 위험 배지 배경
 * @param radiusSm 작은 반경(버튼 안 요소, 배지)
 * @param radiusMd 중간 반경(버튼, 입력창)
 * @param radiusLg 큰 반경(카드)
 * @param space1 4px
 * @param space2 8px
 * @param space3 12px
 * @param space4 16px
 * @param space5 20px
 * @param space6 24px
 * @param space7 32px
 * @param space8 40px
 */
public record Tokens(
    Color bg,
    Color surface,
    Color surfaceAlt,
    Color border,
    Color text,
    Color textMuted,
    Color accent,
    Color onAccent,
    Color accentSoft,
    Color success,
    Color warning,
    Color danger,
    Color successSoft,
    Color warningSoft,
    Color dangerSoft,
    int radiusSm,
    int radiusMd,
    int radiusLg,
    int space1,
    int space2,
    int space3,
    int space4,
    int space5,
    int space6,
    int space7,
    int space8) {}
