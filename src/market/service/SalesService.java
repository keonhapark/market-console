package market.service;

import java.time.LocalDate;
import java.util.List;
import market.domain.SaleRecord;

/** 판매 이력(A10). */
public interface SalesService {
  /** 기간의 판매 이력을 돌려줍니다. */
  List<SaleRecord> history(LocalDate from, LocalDate to, Integer productIdOrNull);
}
