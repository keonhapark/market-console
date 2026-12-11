package market.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 고객 RFM 점수와 등급(C4). 점수는 1~5입니다. */
public record CustomerSegment(
    int customerId,
    String customerName,
    int recency,
    int frequency,
    int monetary,
    int orderCount,
    BigDecimal totalAmount,
    LocalDateTime firstOrderAt,
    LocalDateTime lastOrderAt,
    Segment segment) {}
