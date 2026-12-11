package market.ui.palette;

import java.util.Objects;

/**
 * 명령 팔레트에 뜨는 명령 하나입니다(C3).
 *
 * @param id 고유 ID(예: "go.dashboard")
 * @param title 화면에 보이는 제목
 * @param keywords 제목 외에 검색에 쓰는 낱말(영문 별칭 등, 공백으로 구분)
 * @param icon 아이콘 이름
 * @param action 고르면 실행할 동작(EDT에서 실행)
 */
public record Command(String id, String title, String keywords, String icon, Runnable action) {
  /** id, title, action은 필수이고 keywords가 null이면 빈 문자열로 둡니다. */
  public Command {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(action, "action");
    keywords = keywords == null ? "" : keywords;
  }
}
