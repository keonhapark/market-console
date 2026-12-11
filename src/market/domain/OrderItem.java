package market.domain;

import java.math.BigDecimal;

/** 저장된 주문 상세. unitPrice는 주문 당시 가격입니다. */
public record OrderItem(
    int id, int productId, String productName, int quantity, BigDecimal unitPrice) {}
