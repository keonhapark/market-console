package market.error;

import java.util.List;
import java.util.stream.Collectors;

/** 주문 수량이 재고보다 많을 때 던집니다. 부족한 상품을 모두 담습니다. */
public class InsufficientStockException extends AppException {
  private static final long serialVersionUID = 1L;
  private final transient List<Shortage> shortages;

  /**
   * 재고 부족 예외를 만듭니다.
   *
   * @param shortages 부족한 상품 목록(비어 있으면 안 됩니다)
   */
  public InsufficientStockException(List<Shortage> shortages) {
    super(message(shortages));
    this.shortages = List.copyOf(shortages);
  }

  private static String message(List<Shortage> shortages) {
    return "재고가 부족합니다: "
        + shortages.stream()
            .map(s -> s.productName() + "(요청 " + s.requested() + ", 재고 " + s.available() + ")")
            .collect(Collectors.joining(", "));
  }

  /**
   * 부족한 상품 목록을 돌려줍니다.
   *
   * @return 변경할 수 없는 목록
   */
  public List<Shortage> shortages() {
    return shortages;
  }
}
