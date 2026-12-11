package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.time.LocalDateTime;
import market.domain.Segment;
import market.service.impl.SegmentRules;
import org.junit.jupiter.api.Test;

/** 등급 규칙(설계 6.3 C4) 단위 테스트. 계획 W3 입력 사례 표와 경계 사례를 확인합니다. */
class SegmentRulesTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);

  private static LocalDateTime daysAgo(int days) {
    return TODAY.minusDays(days).atTime(10, 0);
  }

  // ---- 계획 입력 사례 표 ----

  @Test
  void vip() {
    assertEquals(Segment.VIP, SegmentRules.classify(5, 4, 5, 12, daysAgo(170), TODAY));
  }

  @Test
  void atRiskBeatsLoyal() {
    assertEquals(Segment.AT_RISK, SegmentRules.classify(2, 3, 3, 6, daysAgo(150), TODAY));
  }

  @Test
  void newCustomer() {
    assertEquals(Segment.NEW, SegmentRules.classify(5, 1, 1, 1, daysAgo(10), TODAY));
  }

  @Test
  void loyal() {
    assertEquals(Segment.LOYAL, SegmentRules.classify(3, 3, 2, 5, daysAgo(120), TODAY));
  }

  @Test
  void regular() {
    assertEquals(Segment.REGULAR, SegmentRules.classify(3, 1, 1, 1, daysAgo(60), TODAY));
  }

  // ---- 경계 사례 ----

  @Test
  void vipNeedsAllThreeAtLeastFour() {
    assertEquals(Segment.LOYAL, SegmentRules.classify(4, 4, 3, 8, daysAgo(100), TODAY));
    assertEquals(Segment.VIP, SegmentRules.classify(4, 4, 4, 8, daysAgo(100), TODAY));
  }

  @Test
  void atRiskBoundaryIsRecencyTwo() {
    assertEquals(Segment.LOYAL, SegmentRules.classify(3, 3, 1, 4, daysAgo(100), TODAY));
    assertEquals(Segment.AT_RISK, SegmentRules.classify(1, 5, 5, 9, daysAgo(170), TODAY));
  }

  @Test
  void newBoundaryIsThirtyDaysInclusive() {
    assertEquals(Segment.NEW, SegmentRules.classify(4, 1, 2, 1, daysAgo(30), TODAY));
    assertEquals(Segment.REGULAR, SegmentRules.classify(4, 1, 2, 1, daysAgo(31), TODAY));
  }

  @Test
  void newNeedsExactlyOneOrder() {
    assertEquals(Segment.REGULAR, SegmentRules.classify(5, 2, 2, 2, daysAgo(5), TODAY));
  }

  @Test
  void newBeatsLoyalWhenSingleRecentOrder() {
    // 고객이 적으면 주문 1건으로도 F가 3 이상일 수 있습니다. 규칙 순서상 신규가 단골보다 먼저입니다.
    assertEquals(Segment.NEW, SegmentRules.classify(3, 3, 3, 1, daysAgo(3), TODAY));
  }

  @Test
  void scoreOutOfRangeIsRejected() {
    assertThrows(
        IllegalArgumentException.class, () -> SegmentRules.classify(0, 3, 3, 1, daysAgo(3), TODAY));
    assertThrows(
        IllegalArgumentException.class, () -> SegmentRules.classify(3, 6, 3, 1, daysAgo(3), TODAY));
  }

  @Test
  void missingFirstOrderIsNotNew() {
    assertEquals(Segment.REGULAR, SegmentRules.classify(5, 1, 1, 1, null, TODAY));
  }

  @Test
  void vipAndAtRiskBeatNewForSingleRecentOrder() {
    // 고객이 적으면 큰 단건 주문 하나로도 점수가 높게 나옵니다. VIP·이탈 위험이 신규보다 먼저입니다.
    assertEquals(Segment.VIP, SegmentRules.classify(5, 4, 5, 1, daysAgo(3), TODAY));
    assertEquals(Segment.AT_RISK, SegmentRules.classify(2, 3, 3, 1, daysAgo(3), TODAY));
  }

  @Test
  void vipNeedsRecencyAndFrequencyAtLeastFour() {
    assertEquals(Segment.LOYAL, SegmentRules.classify(3, 4, 4, 8, daysAgo(100), TODAY));
    assertEquals(Segment.LOYAL, SegmentRules.classify(4, 3, 4, 8, daysAgo(100), TODAY));
  }
}
