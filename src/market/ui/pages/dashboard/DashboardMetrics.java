package market.ui.pages.dashboard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import market.domain.DailySales;
import market.ui.components.Tone;

/** 대시보드 숫자를 화면에 맞게 바꾸는 계산입니다. Swing에 기대지 않아 단위 테스트합니다. */
final class DashboardMetrics {
  private DashboardMetrics() {}

  /** 증감 문구와 색입니다. */
  record Delta(String text, Tone tone) {}

  /**
   * 어제 대비 증감입니다. 어제 값이 0이면 비율을 계산할 수 없어 따로 알립니다(0으로 나누지 않음).
   *
   * @param today 오늘 값
   * @param yesterday 어제 값
   * @return 증감 문구와 색
   */
  static Delta delta(BigDecimal today, BigDecimal yesterday) {
    if (yesterday.signum() == 0) {
      return new Delta("어제 기록 없음", Tone.NEUTRAL);
    }
    BigDecimal pct =
        today
            .subtract(yesterday)
            .multiply(BigDecimal.valueOf(100))
            .divide(yesterday, 1, RoundingMode.HALF_UP);
    if (pct.signum() == 0) {
      return new Delta("변동 없음 어제 대비", Tone.NEUTRAL);
    }
    String arrow = pct.signum() > 0 ? "▲ " : "▼ ";
    return new Delta(
        arrow + String.format(Locale.KOREA, "%,.1f%%", pct.abs()) + " 어제 대비",
        pct.signum() > 0 ? Tone.SUCCESS : Tone.DANGER);
  }

  /** 어제 평균 객단가입니다. 어제 주문이 없으면 0입니다. */
  static BigDecimal average(BigDecimal sales, int orders) {
    return orders == 0
        ? BigDecimal.ZERO
        : sales.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP);
  }

  /** 매출 추이 차트 계열입니다. previous는 직전 같은 길이 기간(비교선)입니다. */
  record Trend(List<LocalDate> dates, List<Double> current, List<Double> previous, boolean empty) {}

  /**
   * 2 × days일의 일별 매출을 앞(직전 기간)과 뒤(이번 기간)로 나눕니다.
   *
   * @param daily 오래된 날부터 2 × days개
   * @param days 보여 줄 일수
   * @return 차트 계열. 두 기간 모두 매출이 없으면 empty
   */
  static Trend trend(List<DailySales> daily, int days) {
    int from = Math.max(0, daily.size() - days);
    List<DailySales> now = daily.subList(from, daily.size());
    List<DailySales> before = daily.subList(Math.max(0, from - days), from);
    boolean empty = daily.stream().allMatch(d -> d.orderCount() == 0);
    return new Trend(
        now.stream().map(DailySales::date).toList(),
        now.stream().map(d -> d.amount().doubleValue()).toList(),
        before.size() == now.size()
            ? before.stream().map(d -> d.amount().doubleValue()).toList()
            : null,
        empty);
  }
}
