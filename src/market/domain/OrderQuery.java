package market.domain;

import java.time.LocalDate;

/** 주문 검색 조건. null인 조건은 적용하지 않습니다. */
public record OrderQuery(
    OrderStatus status, LocalDate from, LocalDate to, Integer customerId, int limit) {}
