package market.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 입고 내역(A09). */
public record StockIn(
    int id,
    int productId,
    String productName,
    int quantity,
    StockInStatus status,
    LocalDate expectedDate,
    LocalDateTime receivedAt,
    String memo,
    LocalDateTime createdAt) {}
