package market.dao.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import market.dao.SalesDao;
import market.domain.SaleRecord;

/** 판매 이력(주문 상세 조회)의 JDBC 구현입니다. 판매를 따로 저장하지 않고 취소되지 않은 주문 상세에서 읽습니다. */
public final class JdbcSalesDao implements SalesDao {
  private static final String SELECT =
      "SELECT o.ordered_at, o.id AS order_id, oi.product_id, p.name AS product_name, oi.quantity,"
          + " oi.quantity * oi.unit_price AS amount"
          + " FROM orders o"
          + " JOIN order_items oi ON oi.order_id = o.id"
          + " JOIN products p ON p.id = oi.product_id"
          + " WHERE o.status <> 'CANCELLED' AND o.ordered_at >= ? AND o.ordered_at < ?";

  /** 판매 이력 DAO를 만듭니다. */
  public JdbcSalesDao() {
    // 상태가 없는 DAO입니다.
  }

  @Override
  public List<SaleRecord> history(
      Connection c, LocalDate from, LocalDate to, Integer productIdOrNull) throws SQLException {
    // 끝 날짜를 포함하도록 [from 0시, to+1일 0시) 반열린 구간으로 씁니다.
    String sql =
        SELECT
            + (productIdOrNull == null ? "" : " AND oi.product_id = ?")
            + " ORDER BY o.ordered_at DESC, o.id DESC, oi.id";
    List<SaleRecord> out = new ArrayList<>();
    try (PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setObject(1, from.atStartOfDay());
      ps.setObject(2, to.plusDays(1).atStartOfDay());
      if (productIdOrNull != null) {
        ps.setInt(3, productIdOrNull);
      }
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          out.add(
              new SaleRecord(
                  rs.getObject("ordered_at", LocalDateTime.class),
                  rs.getInt("order_id"),
                  rs.getInt("product_id"),
                  rs.getString("product_name"),
                  rs.getInt("quantity"),
                  rs.getBigDecimal("amount")));
        }
      }
    }
    return out;
  }
}
