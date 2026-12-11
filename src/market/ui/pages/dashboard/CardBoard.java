package market.ui.pages.dashboard;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JPanel;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;

/** 상황 점수 순서대로 카드를 놓고, 순서가 바뀌면 지금 자리에서 새 자리까지 스프링으로 옮깁니다. */
final class CardBoard extends JPanel {
  private static final long serialVersionUID = 1L;

  private final transient Map<String, JComponent> cards = new LinkedHashMap<>();
  private transient List<String> order = new ArrayList<>();

  /** 움직이는 동안의 출발 자리입니다. 비어 있으면 움직이지 않습니다. */
  private final transient Map<String, Rectangle> from = new LinkedHashMap<>();

  private double progress = 1;
  private transient Animation anim;

  CardBoard() {
    super(null);
    setOpaque(false);
  }

  /** 카드를 더합니다. 처음에는 더한 순서가 표시 순서입니다. */
  void addCard(String id, JComponent card) {
    cards.put(id, card);
    order.add(id);
    add(card);
  }

  /** 지금 표시 순서입니다. */
  List<String> order() {
    return List.copyOf(order);
  }

  /** 표시 순서를 바꿉니다. 같은 순서면 아무것도 하지 않습니다. */
  void reorder(List<String> next) {
    List<String> known = next.stream().filter(cards::containsKey).toList();
    if (known.size() != cards.size() || known.equals(order)) {
      return;
    }
    from.clear();
    cards.forEach((id, c) -> from.put(id, c.getBounds()));
    order = new ArrayList<>(known);
    if (anim != null) {
      anim.cancel();
    }
    progress = 0;
    revalidate();
    anim =
        Animator.animate(
            0,
            1,
            SpringSpec.GENTLE,
            v -> {
              progress = v;
              doLayout();
              repaint();
            },
            () -> {
              progress = 1;
              from.clear();
              doLayout();
            });
  }

  private List<Rectangle> slots(int width) {
    return BoardLayout.slots(
        width, order.stream().map(id -> cards.get(id).getPreferredSize().height).toList());
  }

  @Override
  public void doLayout() {
    List<Rectangle> targets = slots(getWidth());
    for (int i = 0; i < order.size(); i++) {
      Component c = cards.get(order.get(i));
      Rectangle to = targets.get(i);
      Rectangle start = from.get(order.get(i));
      if (start == null || start.width == 0) {
        c.setBounds(to);
      } else {
        c.setBounds(
            lerp(start.x, to.x),
            lerp(start.y, to.y),
            lerp(start.width, to.width),
            lerp(start.height, to.height));
      }
      c.validate();
    }
  }

  private int lerp(int a, int b) {
    return (int) Math.round(a + (b - a) * progress);
  }

  @Override
  public Dimension getPreferredSize() {
    // 뷰포트 너비에 맞춰 늘어나므로 아직 너비가 없으면 넓은 배치로 높이를 잡습니다.
    int width = getWidth() > 0 ? getWidth() : BoardLayout.SINGLE_BELOW;
    return new Dimension(BoardLayout.SINGLE_BELOW / 2, BoardLayout.height(slots(width)));
  }

  @Override
  public void setBounds(int x, int y, int width, int height) {
    boolean widthChanged = width != getWidth();
    super.setBounds(x, y, width, height);
    if (widthChanged) {
      // 너비에 따라 높이가 달라지므로 부모에게 다시 재게 합니다.
      revalidate();
    }
  }
}
