package market.ui.pages.forecast;

import java.util.List;
import java.util.Locale;
import market.domain.Risk;
import market.domain.StockForecast;
import market.ui.components.Tone;
import market.util.CsvColumn;

/** 재고 예측 화면과 대시보드 미리보기가 함께 쓰는 표시 규칙입니다. Swing에 기대지 않아 단위 테스트합니다. */
public final class ForecastRows {
  /** 위험 필터 항목입니다. 0번은 전체이고, 그 뒤는 {@link Risk} 선언 순서와 같습니다. */
  public static final List<String> FILTERS = List.of("전체", "긴급", "주의", "여유", "판매 없음");

  /** 남은 일수 막대의 끝(일)입니다. 14일 이상은 가득 찹니다. */
  public static final double RUNWAY_MAX_DAYS = 14;

  private ForecastRows() {}

  /**
   * 위험도의 화면 이름입니다.
   *
   * @param r 위험도
   * @return 긴급, 주의, 여유, 판매 없음
   */
  public static String label(Risk r) {
    return FILTERS.get(r.ordinal() + 1);
  }

  /**
   * 위험도의 배지 색입니다.
   *
   * @param r 위험도
   * @return 배지 색 계열
   */
  public static Tone tone(Risk r) {
    return switch (r) {
      case CRITICAL -> Tone.DANGER;
      case WARNING -> Tone.WARNING;
      case OK -> Tone.SUCCESS;
      case NO_SALES -> Tone.NEUTRAL;
    };
  }

  /**
   * 필터를 적용합니다. 순서는 서비스가 준 위험도순을 그대로 둡니다.
   *
   * @param all 전체 예측
   * @param filterIndex {@link #FILTERS}의 위치(0은 전체)
   * @return 보여 줄 행
   */
  public static List<StockForecast> filter(List<StockForecast> all, int filterIndex) {
    if (filterIndex <= 0 || filterIndex >= FILTERS.size()) {
      return all;
    }
    Risk wanted = Risk.values()[filterIndex - 1];
    return all.stream().filter(f -> f.risk() == wanted).toList();
  }

  /** 위험도별 상품 수입니다. */
  public static int count(List<StockForecast> all, Risk r) {
    return (int) all.stream().filter(f -> f.risk() == r).count();
  }

  /** 추천 수량이 있는(입고 예정으로 등록할 수 있는) 행만 남깁니다. */
  public static List<StockForecast> orderable(List<StockForecast> rows) {
    return rows.stream().filter(f -> f.recommendedQty() > 0).toList();
  }

  /** 대시보드 미리보기에 보일 상위 항목입니다. 판매가 없는 상품은 남은 일수가 없어 뺍니다. */
  public static List<StockForecast> preview(List<StockForecast> all, int limit) {
    return all.stream().filter(f -> f.risk() != Risk.NO_SALES).limit(limit).toList();
  }

  /** 남은 일수 문구입니다. 판매가 없으면 {@code —}입니다. 소수 첫째 자리까지 보이고 버림으로 처리해 경계(3일, 7일)를 넘어 보이지 않게 합니다. */
  public static String daysText(Double daysLeft) {
    if (daysLeft == null) {
      return "—";
    }
    return String.format(Locale.KOREA, "%.1f일", Math.floor(daysLeft * 10 + 1e-9) / 10);
  }

  /** 하루 평균 판매량 문구입니다. */
  public static String avgText(double avg) {
    return String.format(Locale.KOREA, "%.1f", avg);
  }

  /** CSV 내보내기 열입니다. */
  public static List<CsvColumn<StockForecast>> csvColumns() {
    return List.of(
        new CsvColumn<>("상품", StockForecast::productName),
        new CsvColumn<>("재고", f -> Integer.toString(f.stock())),
        new CsvColumn<>("일평균 판매량", f -> avgText(f.avgDailySales())),
        new CsvColumn<>("남은 일수", f -> f.daysLeft() == null ? "" : daysText(f.daysLeft())),
        new CsvColumn<>("위험", f -> label(f.risk())),
        new CsvColumn<>("입고 예정", f -> Integer.toString(f.incoming())),
        new CsvColumn<>("추천 수량", f -> Integer.toString(f.recommendedQty())));
  }
}
