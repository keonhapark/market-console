package market.service.impl;

import java.util.List;
import market.dao.ProductDao;
import market.db.Tx;
import market.domain.CategoryStats;
import market.domain.ProductStats;
import market.service.StatsService;

/** 상품 통계 서비스 구현입니다. 읽기만 하므로 이벤트 버스를 받지 않습니다. 상품이 없으면 0으로 채운 값을 돌려줍니다. */
public final class StatsServiceImpl implements StatsService {
  private final Tx tx;
  private final ProductDao products;

  /**
   * 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param products 상품 DAO
   */
  public StatsServiceImpl(Tx tx, ProductDao products) {
    this.tx = tx;
    this.products = products;
  }

  @Override
  public ProductStats productStats() {
    return tx.read(products::stats);
  }

  @Override
  public List<CategoryStats> categoryStats() {
    return tx.read(products::statsByCategory);
  }
}
