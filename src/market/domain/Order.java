package market.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 주문(A12). */
public record Order(
    int id,
    int customerId,
    String customerName,
    LocalDateTime orderedAt,
    OrderStatus status,
    BigDecimal totalAmount,
    List<OrderItem> items) {
  /** 상세 목록은 바꿀 수 없는 복사본으로 보관합니다. */
  public Order {
    items = items == null ? List.of() : List.copyOf(items);
  }
}
