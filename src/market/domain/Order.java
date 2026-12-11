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
    List<OrderItem> items) {}
