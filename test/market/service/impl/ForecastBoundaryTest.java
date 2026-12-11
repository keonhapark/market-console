package market.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import market.domain.Product;
import market.domain.Risk;
import market.domain.StockForecast;
import org.junit.jupiter.api.Test;

/** 위험도 경계와 추천 수량을 DB 없이 정수 산술로 확인합니다(QA: 7.000000000000001일이 OK가 되던 문제). */
class ForecastBoundaryTest {
  /** 자정 기준 14일 창(오늘 경과 0초)입니다. */
  private static final long WINDOW = 14 * ForecastServiceImpl.DAY_SECONDS;

  private static Product product(int stock, int safety, int lead) {
    return new Product(1, "펜", null, BigDecimal.ONE, stock, null, null, safety, lead);
  }

  @Test
  void stock17Sold34IsExactlySevenDaysWarning() {
    StockForecast f = ForecastServiceImpl.of(product(17, 0, 0), 34, WINDOW, 0);
    assertEquals(Risk.WARNING, f.risk(), "17 ÷ (34 ÷ 14) = 정확히 7일");
  }

  @Test
  void warningBoundaryHoldsForStock1To199() {
    for (int stock = 1; stock <= 199; stock++) {
      // 14일에 2 × stock개 팔리면 남은 일수는 정확히 7일입니다.
      long sold = 2L * stock;
      assertEquals(Risk.WARNING, ForecastServiceImpl.risk(stock, sold, WINDOW), "7일, 재고 " + stock);
      assertEquals(
          Risk.OK, ForecastServiceImpl.risk(stock, sold - 1, WINDOW), "7일 초과, 재고 " + stock);
    }
  }

  @Test
  void criticalBoundaryHoldsForStock1To199() {
    for (int stock = 3; stock <= 199; stock += 3) {
      // 14일에 14 × stock ÷ 3개 팔리면 남은 일수는 정확히 3일입니다.
      long sold = 14L * stock / 3;
      assertEquals(Risk.CRITICAL, ForecastServiceImpl.risk(stock, sold, WINDOW), "3일, 재고 " + stock);
      assertEquals(
          Risk.WARNING, ForecastServiceImpl.risk(stock, sold - 1, WINDOW), "3일 초과, 재고 " + stock);
    }
  }

  @Test
  void riskMatchesExactRationalForAllSmallCases() {
    // 남은 일수 = stock × 14 ÷ sold 를 BigDecimal로 정확히 계산해 위험도와 맞춰 봅니다(double 계산은 쓰지 않음).
    for (int stock = 1; stock <= 199; stock++) {
      for (long sold = 1; sold <= 200; sold++) {
        BigDecimal days = BigDecimal.valueOf(stock * 14L);
        BigDecimal limitCritical = BigDecimal.valueOf(3 * sold);
        BigDecimal limitWarning = BigDecimal.valueOf(7 * sold);
        Risk expected =
            days.compareTo(limitCritical) <= 0
                ? Risk.CRITICAL
                : days.compareTo(limitWarning) <= 0 ? Risk.WARNING : Risk.OK;
        assertEquals(expected, ForecastServiceImpl.risk(stock, sold, WINDOW), stock + "/" + sold);
      }
    }
  }

  @Test
  void zeroStockWithSalesIsCriticalAndNoSalesIsNoSales() {
    assertEquals(Risk.CRITICAL, ForecastServiceImpl.risk(0, 1, WINDOW));
    assertEquals(Risk.NO_SALES, ForecastServiceImpl.risk(10, 0, WINDOW));
  }

  @Test
  void recommendedCeilIsExact() {
    // 14일 1개, 리드타임 0: ceil(1/14 × 14) = 1
    assertEquals(1, ForecastServiceImpl.of(product(0, 0, 0), 1, WINDOW, 0).recommendedQty());
    // 정오(창 14.5일)에 29개: 일평균 2.0, ceil(2 × 17) + 10 − 4 = 40
    long noon = WINDOW + ForecastServiceImpl.DAY_SECONDS / 2;
    StockForecast f = ForecastServiceImpl.of(product(4, 10, 3), 29, noon, 0);
    assertEquals(2.0, f.avgDailySales(), 1e-12);
    assertEquals(40, f.recommendedQty());
  }

  @Test
  void hugeValuesDoNotOverflow() {
    StockForecast f =
        ForecastServiceImpl.of(
            product(0, Integer.MAX_VALUE, Integer.MAX_VALUE), 1_000_000, WINDOW, 0);
    assertEquals(Integer.MAX_VALUE, f.recommendedQty());
  }
}
