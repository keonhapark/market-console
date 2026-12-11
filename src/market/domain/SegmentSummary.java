package market.domain;

import java.math.BigDecimal;

/** 등급별 요약(C4). revenueShare는 0~1입니다. */
public record SegmentSummary(
    Segment segment, int customerCount, BigDecimal revenue, double revenueShare) {}
