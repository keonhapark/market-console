package market.ui.components;

import java.util.function.Function;
import javax.swing.JComponent;
import market.domain.ProductSort;

/**
 * {@link DataTable}의 열 정의입니다.
 *
 * @param header 머리글
 * @param value 행에서 값을 꺼내는 함수. 기본 표시는 {@link DataTable}의 설명을 따릅니다
 * @param widthPct 표 폭 중 이 열이 차지하는 비율(%)
 * @param align 가로 정렬
 * @param sortKeyOrNull 머리글을 눌렀을 때 서버 정렬에 넘길 키. null이면 정렬하지 않는 열입니다
 * @param rendererOrNull 칸을 직접 그릴 컴포넌트를 만드는 함수(예: 배지). null이면 글자로 표시합니다
 * @param <T> 행 타입
 */
public record Column<T>(
    String header,
    Function<T, Object> value,
    int widthPct,
    Align align,
    ProductSort sortKeyOrNull,
    Function<T, JComponent> rendererOrNull) {

  /** 정렬·렌더러 없는 글자 열을 만듭니다. */
  public static <T> Column<T> text(String header, Function<T, Object> value, int widthPct) {
    return new Column<>(header, value, widthPct, Align.LEFT, null, null);
  }

  /** 오른쪽 정렬 숫자 열을 만듭니다. */
  public static <T> Column<T> number(String header, Function<T, Object> value, int widthPct) {
    return new Column<>(header, value, widthPct, Align.RIGHT, null, null);
  }

  /** 서버 정렬 키를 붙인 같은 열을 돌려줍니다. */
  public Column<T> sortable(ProductSort key) {
    return new Column<>(header, value, widthPct, align, key, rendererOrNull);
  }

  /** 칸 렌더러를 붙인 같은 열을 돌려줍니다. */
  public Column<T> rendered(Function<T, JComponent> renderer) {
    return new Column<>(header, value, widthPct, align, sortKeyOrNull, renderer);
  }
}
