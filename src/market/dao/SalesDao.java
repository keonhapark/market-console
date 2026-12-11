package market.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import market.domain.SaleRecord;

/** 판매 이력 조회(A10). 모든 메서드는 호출자가 준 연결을 쓰고 닫지 않습니다. */
public interface SalesDao {
  /**
   * 기간(양 끝 포함)의 취소되지 않은 판매를 최근순으로 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  List<SaleRecord> history(Connection c, LocalDate from, LocalDate to, Integer productIdOrNull)
      throws SQLException;
}
