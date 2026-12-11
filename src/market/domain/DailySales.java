package market.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 일별 매출 합계. */
public record DailySales(LocalDate date, BigDecimal amount, int orderCount) {}
