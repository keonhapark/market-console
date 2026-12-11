package market.domain;

import java.time.LocalDateTime;

/** 카테고리(A07). productCount는 소속 상품 수입니다. */
public record Category(int id, String name, int productCount, LocalDateTime createdAt) {}
