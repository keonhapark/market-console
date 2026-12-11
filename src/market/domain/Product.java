package market.domain;

import java.math.BigDecimal;

/** 상품. categoryId·categoryName은 카테고리가 없으면 null입니다. */
public record Product(
    int id,
    String name,
    String description,
    BigDecimal price,
    int stock,
    Integer categoryId,
    String categoryName,
    int safetyStock,
    int leadTimeDays) {}
