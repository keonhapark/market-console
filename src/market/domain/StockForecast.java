package market.domain;

/** 재고 소진 예측(C1). daysLeft는 판매가 없으면 null입니다. */
public record StockForecast(
    int productId,
    String productName,
    int stock,
    double avgDailySales,
    Double daysLeft,
    int incoming,
    int recommendedQty,
    Risk risk) {}
