package market.ui.shell;

import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;

/**
 * 화면에서 다른 화면으로 넘어갈 때 쓰는 전역 입구입니다. {@link AppShell}을 만들면 그 셸이 등록됩니다.
 *
 * <pre>{@code
 * // 상품 화면에서 "이 상품의 주문 보기"
 * Navigator.navigate("orders", new OrderFilter(productId));
 * }</pre>
 *
 * <p>인자는 받는 화면의 {@link Page#onArgument}로 먼저 전달되고, 그다음 화면이 바뀝니다(그래서 {@code onShow}에서 인자를 쓸 수 있습니다).
 * 이미 그 화면에 있으면 {@code onArgument}만 불리므로, 받는 화면이 직접 다시 불러옵니다.
 */
public final class Navigator {

  private static volatile BiConsumer<String, Object> target;

  private Navigator() {}

  /** 셸이 자신을 등록합니다. 마지막에 만든 셸이 받습니다. */
  static void install(BiConsumer<String, Object> t) {
    target = t;
  }

  /**
   * 화면을 바꿉니다. EDT가 아닌 스레드에서 부르면 EDT로 넘겨 실행합니다.
   *
   * @param pageId 화면 id
   * @throws IllegalArgumentException 등록되지 않은 id면(EDT에서 부른 경우)
   * @throws IllegalStateException 아직 셸이 없으면
   */
  public static void navigate(String pageId) {
    navigate(pageId, null);
  }

  /**
   * 인자와 함께 화면을 바꿉니다. 인자는 받는 화면의 {@link Page#onArgument}로 전달됩니다.
   *
   * @param pageId 화면 id
   * @param arg 받는 화면에 넘길 값(null이면 {@code onArgument}를 부르지 않음)
   * @throws IllegalArgumentException 등록되지 않은 id면(EDT에서 부른 경우)
   * @throws IllegalStateException 아직 셸이 없으면
   */
  public static void navigate(String pageId, Object arg) {
    BiConsumer<String, Object> t = target;
    if (t == null) {
      throw new IllegalStateException("셸(AppShell)이 아직 만들어지지 않았습니다");
    }
    if (SwingUtilities.isEventDispatchThread()) {
      t.accept(pageId, arg);
    } else {
      SwingUtilities.invokeLater(() -> t.accept(pageId, arg));
    }
  }
}
