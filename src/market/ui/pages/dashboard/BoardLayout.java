package market.ui.pages.dashboard;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/**
 * 대시보드 카드 네 장의 자리 계산입니다. 넓으면 두 줄이고 줄마다 앞 카드가 3분의 2, 뒤 카드가 3분의 1입니다. 그래서 점수가 가장 높은 카드(순서의 첫 번째)가
 * 가장 크게 보입니다. 좁으면 한 줄에 한 장씩 쌓습니다.
 */
final class BoardLayout {
  /** 이 너비보다 좁으면 한 열로 쌓습니다. */
  static final int SINGLE_BELOW = 760;

  static final int GAP = 20;

  private BoardLayout() {}

  /**
   * 카드 자리를 계산합니다.
   *
   * @param width 보드 너비
   * @param heights 표시 순서대로의 카드 선호 높이
   * @return 같은 순서의 자리
   */
  static List<Rectangle> slots(int width, List<Integer> heights) {
    List<Rectangle> out = new ArrayList<>(heights.size());
    boolean single = width < SINGLE_BELOW;
    int y = 0;
    int i = 0;
    while (i < heights.size()) {
      if (single || i == heights.size() - 1) {
        out.add(new Rectangle(0, y, width, heights.get(i)));
        y += heights.get(i) + GAP;
        i++;
        continue;
      }
      int wide = (width - GAP) * 2 / 3;
      int h = Math.max(heights.get(i), heights.get(i + 1));
      out.add(new Rectangle(0, y, wide, h));
      out.add(new Rectangle(wide + GAP, y, width - GAP - wide, h));
      y += h + GAP;
      i += 2;
    }
    return out;
  }

  /** 자리 전체의 높이입니다. */
  static int height(List<Rectangle> slots) {
    return slots.stream().mapToInt(r -> r.y + r.height).max().orElse(0);
  }
}
