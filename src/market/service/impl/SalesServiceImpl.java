package market.service.impl;

import java.time.LocalDate;
import java.util.List;
import market.dao.SalesDao;
import market.db.Tx;
import market.domain.SaleRecord;
import market.error.ValidationException;
import market.service.SalesService;

/** 판매 이력 구현입니다(A10). 읽기만 하므로 이벤트 버스와 시계를 받지 않습니다. */
public final class SalesServiceImpl implements SalesService {
  private final Tx tx;
  private final SalesDao sales;

  /**
   * 판매 이력 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param sales 판매 이력 DAO
   */
  public SalesServiceImpl(Tx tx, SalesDao sales) {
    this.tx = tx;
    this.sales = sales;
  }

  @Override
  public List<SaleRecord> history(LocalDate from, LocalDate to, Integer productIdOrNull) {
    if (from == null) {
      throw new ValidationException("from", "시작일을 입력해 주세요");
    }
    if (to == null) {
      throw new ValidationException("to", "종료일을 입력해 주세요");
    }
    if (from.isAfter(to)) {
      throw new ValidationException("from", "시작일이 종료일보다 늦습니다");
    }
    if (productIdOrNull != null && productIdOrNull < 1) {
      throw new ValidationException("productId", "상품 ID는 1 이상이어야 합니다");
    }
    return tx.read(c -> sales.history(c, from, to, productIdOrNull));
  }
}
