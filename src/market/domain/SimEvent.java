package market.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 주문 시뮬레이터 이벤트(C2). accepted가 false면 reason에 거절 이유가 있습니다. */
public record SimEvent(
    LocalDateTime at,
    String customerName,
    String summary,
    BigDecimal amount,
    boolean accepted,
    String reason) {}
