package market.service;

import java.time.LocalDate;
import java.util.List;
import market.domain.StockForecast;
import market.domain.StockIn;
import market.domain.StockInStatus;

/** 입고 관리(A09). */
public interface StockInService {
  /** 입고를 예정으로 등록합니다. */
  StockIn plan(int productId, int qty, LocalDate expected, String memo);

  /** 예정 입고를 완료 처리하고 재고를 늘립니다. */
  StockIn receive(int id);

  /** 입고 내역을 돌려줍니다. */
  List<StockIn> list(StockInStatus filterOrNull);

  /** 예측의 권장 수량이 0보다 큰 상품을 모두 예정 입고로 등록하고 건수를 돌려줍니다(C1). */
  int planAll(List<StockForecast> forecasts);
}
