package market.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import market.domain.Segment;

/**
 * 고객 등급 규칙(설계 6.3 C4)입니다. 규칙을 우선순위 순서로 늘어놓고 처음 맞는 규칙의 등급을 고르는 전략 목록입니다.
 *
 * <p>순서: VIP(R≥4, F≥4, M≥4) → 이탈 위험(R≤2, F≥3) → 신규(첫 주문 30일 이내, 주문 1건) → 단골(F≥3) → 일반.
 */
public final class SegmentRules {
  /** 신규로 보는 첫 주문 후 기간(일, 오늘 포함 경계). */
  static final int NEW_DAYS = 30;

  /** 규칙 하나. 조건이 맞으면 segment를 고릅니다. */
  @FunctionalInterface
  private interface Condition {
    boolean test(Input in);
  }

  /** 규칙 판정에 쓰는 값 묶음입니다. */
  private record Input(
      int r, int f, int m, int orderCount, LocalDateTime firstOrderAt, LocalDate today) {}

  /** 우선순위 순서의 규칙과 등급입니다. */
  private record Rule(Segment segment, Condition condition) {}

  private static final List<Rule> RULES =
      List.of(
          new Rule(Segment.VIP, in -> in.r() >= 4 && in.f() >= 4 && in.m() >= 4),
          new Rule(Segment.AT_RISK, in -> in.r() <= 2 && in.f() >= 3),
          new Rule(Segment.NEW, SegmentRules::isNew),
          new Rule(Segment.LOYAL, in -> in.f() >= 3));

  private SegmentRules() {}

  /**
   * RFM 점수와 주문 이력으로 등급을 고릅니다.
   *
   * @param r 최근성 점수(1~5, 클수록 최근)
   * @param f 빈도 점수(1~5)
   * @param m 금액 점수(1~5)
   * @param orderCount 기간 안의 주문 수
   * @param firstOrderAt 기간 안의 첫 주문 시각(없으면 null)
   * @param today 기준일
   * @return 등급
   * @throws IllegalArgumentException 점수가 1~5 밖일 때
   */
  public static Segment classify(
      int r, int f, int m, int orderCount, LocalDateTime firstOrderAt, LocalDate today) {
    requireScore("R", r);
    requireScore("F", f);
    requireScore("M", m);
    Input in = new Input(r, f, m, orderCount, firstOrderAt, today);
    for (Rule rule : RULES) {
      if (rule.condition().test(in)) {
        return rule.segment();
      }
    }
    return Segment.REGULAR;
  }

  /** 첫 주문이 오늘 기준 30일 이내(30일 전 포함)이고 주문이 1건이면 신규입니다. */
  private static boolean isNew(Input in) {
    if (in.orderCount() != 1 || in.firstOrderAt() == null) {
      return false;
    }
    return !in.firstOrderAt().toLocalDate().isBefore(in.today().minusDays(NEW_DAYS));
  }

  private static void requireScore(String name, int score) {
    if (score < 1 || score > 5) {
      throw new IllegalArgumentException(name + " 점수는 1~5여야 합니다: " + score);
    }
  }
}
