package market.service;

import java.util.List;
import market.domain.CategoryStats;
import market.domain.ProductStats;

/** 상품 통계(A05). */
public interface StatsService {
  /** 전체 상품 통계를 돌려줍니다. */
  ProductStats productStats();

  /** 카테고리별 통계를 돌려줍니다. */
  List<CategoryStats> categoryStats();
}
