package market.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import market.domain.Order;
import market.domain.OrderQuery;
import market.domain.OrderStatus;

/** 주문·주문 상세 테이블 접근(A08, A12). 모든 메서드는 호출자가 준 연결을 쓰고 닫지 않습니다. */
public interface OrderDao {
  /**
   * 주문 머리를 추가하고 새 ID를 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  int insertOrder(Connection c, int customerId, LocalDateTime at, OrderStatus s, BigDecimal total)
      throws SQLException;

  /**
   * 주문 상세 한 줄을 추가합니다.
   *
   * @throws SQLException DB 오류
   */
  void insertItem(Connection c, int orderId, int productId, int qty, BigDecimal unitPrice)
      throws SQLException;

  /**
   * ID로 주문을 상세와 함께 찾습니다.
   *
   * @throws SQLException DB 오류
   */
  Optional<Order> findById(Connection c, int id) throws SQLException;

  /**
   * 조건으로 주문을 최근순으로 검색합니다. items는 채웁니다.
   *
   * @throws SQLException DB 오류
   */
  List<Order> search(Connection c, OrderQuery q) throws SQLException;

  /**
   * 주문 상태를 바꿉니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean updateStatus(Connection c, int id, OrderStatus s) throws SQLException;
}
