package market.error;

/** 재고 부족 한 건: 요청 수량과 실제 재고. */
public record Shortage(int productId, String productName, int requested, int available) {}
