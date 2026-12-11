package market.domain;

import java.math.BigDecimal;

/** 카테고리별 통계(A05). */
public record CategoryStats(
    String categoryName, int productCount, long totalStock, BigDecimal inventoryValue) {}
