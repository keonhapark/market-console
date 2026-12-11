package market.domain;

import java.math.BigDecimal;

/** 상품 등록·수정 입력값. */
public record ProductDraft(
    String name,
    String description,
    BigDecimal price,
    int stock,
    Integer categoryId,
    int safetyStock,
    int leadTimeDays) {}
