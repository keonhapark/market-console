package market.service;

import java.util.List;
import market.domain.StockForecast;

/** 재고 소진 예측과 발주 제안(C1). */
public interface ForecastService {
  /** 평균 판매량을 계산하는 기간(일). */
  int WINDOW_DAYS = 14;

  /** 발주로 채울 기간(일). */
  int COVER_DAYS = 14;

  /** 모든 상품의 예측을 위험도순으로 돌려줍니다. */
  List<StockForecast> forecast();
}
