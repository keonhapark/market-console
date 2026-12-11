package market.domain;

/** 주문 요청의 한 줄(상품과 수량). */
public record OrderLine(int productId, int quantity) {}
