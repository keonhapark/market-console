package market.domain;

import java.math.BigDecimal;

/** 상품 통계(A05). */
public record ProductStats(
    int productCount, BigDecimal averagePrice, long totalStock, BigDecimal inventoryValue) {}
