package market.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import market.domain.StockIn;
import market.domain.StockInStatus;

/** 입고 테이블 접근(A09). 모든 메서드는 호출자가 준 연결을 쓰고 닫지 않습니다. */
public interface StockInDao {
  /**
   * 입고 내역을 추가하고 새 ID를 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  int insert(Connection c, int productId, int qty, StockInStatus s, LocalDate expected, String memo)
      throws SQLException;

  /**
   * 예정 입고를 입고 완료로 바꿉니다. 예정 상태가 아니거나 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean markReceived(Connection c, int id, LocalDateTime at) throws SQLException;

  /**
   * ID로 입고 내역을 찾습니다.
   *
   * @throws SQLException DB 오류
   */
  Optional<StockIn> findById(Connection c, int id) throws SQLException;

  /**
   * 입고 내역을 최근순으로 돌려줍니다. 상태가 null이면 전부입니다.
   *
   * @throws SQLException DB 오류
   */
  List<StockIn> findAll(Connection c, StockInStatus filterOrNull) throws SQLException;
}
