package market.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import market.domain.Customer;
import market.domain.CustomerDraft;

/** 고객 테이블 접근(A11). 모든 메서드는 호출자가 준 연결을 쓰고 닫지 않습니다. */
public interface CustomerDao {
  /**
   * 고객을 추가하고 새 ID를 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  int insert(Connection c, CustomerDraft d) throws SQLException;

  /**
   * 고객 정보를 바꿉니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean update(Connection c, int id, CustomerDraft d) throws SQLException;

  /**
   * 고객을 삭제합니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean delete(Connection c, int id) throws SQLException;

  /**
   * ID로 고객을 찾습니다.
   *
   * @throws SQLException DB 오류
   */
  Optional<Customer> findById(Connection c, int id) throws SQLException;

  /**
   * 이름·이메일·전화번호에 keyword가 들어간 고객을 최대 limit명 찾습니다.
   *
   * @throws SQLException DB 오류
   */
  List<Customer> search(Connection c, String keyword, int limit) throws SQLException;

  /**
   * 주문 이력이 있는지 확인합니다.
   *
   * @throws SQLException DB 오류
   */
  boolean hasOrders(Connection c, int id) throws SQLException;

  /**
   * 모든 고객을 ID순으로 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  List<Customer> findAll(Connection c) throws SQLException;
}
