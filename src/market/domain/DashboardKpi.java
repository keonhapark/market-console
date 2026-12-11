package market.domain;

import java.math.BigDecimal;

/** 대시보드 핵심 지표. */
public record DashboardKpi(
    BigDecimal todaySales,
    BigDecimal yesterdaySales,
    int todayOrders,
    int yesterdayOrders,
    BigDecimal averageOrderValue,
    int lowStockCount) {}
