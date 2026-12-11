package market.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 판매 이력 한 줄(A10). amount는 수량×단가입니다. */
public record SaleRecord(
    LocalDateTime orderedAt,
    int orderId,
    int productId,
    String productName,
    int quantity,
    BigDecimal amount) {}
