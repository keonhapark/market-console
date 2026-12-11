package market.dao.jdbc;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import market.dao.OrderDao;
import market.domain.Order;
import market.domain.OrderItem;
import market.domain.OrderQuery;
import market.domain.OrderStatus;

/**
 * 주문·주문 상세의 JDBC 구현입니다.
 *
 * <p>쓰기 트랜잭션(autoCommit이 꺼진 연결) 안에서 {@link #findById}를 부르면 주문 행을 {@code FOR UPDATE OF o}로 잠급니다. 그래서
 * 취소·상태 변경이 같은 주문을 동시에 처리해도 한쪽은 다른 쪽이 커밋한 최신 상태를 보고 판단합니다(재고 이중 복구 방지).
 */
public final class JdbcOrderDao implements OrderDao {
  private static final String SELECT_HEAD =
      "SELECT o.id, o.customer_id, cu.name AS customer_name, o.ordered_at, o.status,"
          + " o.total_amount FROM orders o JOIN customers cu ON cu.id = o.customer_id";

  private static final String SELECT_ITEMS =
      "SELECT oi.id, oi.order_id, oi.product_id, p.name AS product_name, oi.quantity,"
          + " oi.unit_price FROM order_items oi JOIN products p ON p.id = oi.product_id";

  /** IN 목록 하나에 넣는 최대 ID 수. 너무 긴 SQL을 만들지 않도록 나눠 조회합니다. */
  private static final int IN_CHUNK = 500;

  /** 주문 DAO를 만듭니다. */
  public JdbcOrderDao() {
    // 상태가 없는 DAO입니다.
  }

  @Override
  public int insertOrder(
      Connection c, int customerId, LocalDateTime at, OrderStatus s, BigDecimal total)
      throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "INSERT INTO orders(customer_id, ordered_at, status, total_amount) VALUES (?, ?, ?, ?)",
            Statement.RETURN_GENERATED_KEYS)) {
      ps.setInt(1, customerId);
      ps.setObject(2, at);
      ps.setString(3, s.name());
      ps.setBigDecimal(4, total);
      ps.executeUpdate();
      return generatedKey(ps);
    }
  }

  @Override
  public void insertItem(Connection c, int orderId, int productId, int qty, BigDecimal unitPrice)
      throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "INSERT INTO order_items(order_id, product_id, quantity, unit_price) VALUES (?, ?, ?,"
                + " ?)")) {
      ps.setInt(1, orderId);
      ps.setInt(2, productId);
      ps.setInt(3, qty);
      ps.setBigDecimal(4, unitPrice);
      ps.executeUpdate();
    }
  }

  @Override
  public Optional<Order> findById(Connection c, int id) throws SQLException {
    // 쓰기 트랜잭션에서만 주문 행 하나를 잠급니다. OF o로 고객·상품 행은 잠그지 않습니다.
    String lock = c.getAutoCommit() ? "" : " FOR UPDATE OF o";
    Order head;
    try (PreparedStatement ps = c.prepareStatement(SELECT_HEAD + " WHERE o.id = ?" + lock)) {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        if (!rs.next()) {
          return Optional.empty();
        }
        head = mapHead(rs, List.of());
      }
    }
    List<OrderItem> items = itemsOf(c, List.of(id)).getOrDefault(id, List.of());
    return Optional.of(withItems(head, items));
  }

  @Override
  public List<Order> search(Connection c, OrderQuery q) throws SQLException {
    StringBuilder sql = new StringBuilder(SELECT_HEAD).append(" WHERE 1 = 1");
    List<Object> params = new ArrayList<>();
    if (q.status() != null) {
      sql.append(" AND o.status = ?");
      params.add(q.status().name());
    }
    // 날짜 조건은 열을 함수로 감싸지 않고 반열린 구간으로 써서 idx_orders_ordered_at을 탑니다.
    if (q.from() != null) {
      sql.append(" AND o.ordered_at >= ?");
      params.add(q.from().atStartOfDay());
    }
    if (q.to() != null) {
      sql.append(" AND o.ordered_at < ?");
      params.add(q.to().plusDays(1).atStartOfDay());
    }
    if (q.customerId() != null) {
      sql.append(" AND o.customer_id = ?");
      params.add(q.customerId());
    }
    sql.append(" ORDER BY o.ordered_at DESC, o.id DESC LIMIT ?");
    params.add(q.limit());

    List<Order> heads = new ArrayList<>();
    try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
      for (int i = 0; i < params.size(); i++) {
        ps.setObject(i + 1, params.get(i));
      }
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          heads.add(mapHead(rs, List.of()));
        }
      }
    }
    if (heads.isEmpty()) {
      return heads;
    }
    Map<Integer, List<OrderItem>> items = itemsOf(c, heads.stream().map(Order::id).toList());
    List<Order> out = new ArrayList<>(heads.size());
    for (Order h : heads) {
      out.add(withItems(h, items.getOrDefault(h.id(), List.of())));
    }
    return out;
  }

  @Override
  public boolean updateStatus(Connection c, int id, OrderStatus s) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("UPDATE orders SET status = ? WHERE id = ?")) {
      ps.setString(1, s.name());
      ps.setInt(2, id);
      return ps.executeUpdate() == 1;
    }
  }

  /** 주문 ID 목록의 상세를 주문별로 묶어 돌려줍니다. 상세는 ID순입니다. */
  private static Map<Integer, List<OrderItem>> itemsOf(Connection c, List<Integer> orderIds)
      throws SQLException {
    Map<Integer, List<OrderItem>> out = new HashMap<>();
    for (int from = 0; from < orderIds.size(); from += IN_CHUNK) {
      List<Integer> chunk = orderIds.subList(from, Math.min(orderIds.size(), from + IN_CHUNK));
      String marks = String.join(", ", Collections.nCopies(chunk.size(), "?"));
      try (PreparedStatement ps =
          c.prepareStatement(
              SELECT_ITEMS + " WHERE oi.order_id IN (" + marks + ") ORDER BY oi.id")) {
        for (int i = 0; i < chunk.size(); i++) {
          ps.setInt(i + 1, chunk.get(i));
        }
        try (ResultSet rs = ps.executeQuery()) {
          while (rs.next()) {
            out.computeIfAbsent(rs.getInt("order_id"), k -> new ArrayList<>())
                .add(
                    new OrderItem(
                        rs.getInt("id"),
                        rs.getInt("product_id"),
                        rs.getString("product_name"),
                        rs.getInt("quantity"),
                        rs.getBigDecimal("unit_price")));
          }
        }
      }
    }
    return out;
  }

  private static Order mapHead(ResultSet rs, List<OrderItem> items) throws SQLException {
    return new Order(
        rs.getInt("id"),
        rs.getInt("customer_id"),
        rs.getString("customer_name"),
        rs.getObject("ordered_at", LocalDateTime.class),
        OrderStatus.valueOf(rs.getString("status")),
        rs.getBigDecimal("total_amount"),
        items);
  }

  private static Order withItems(Order h, List<OrderItem> items) {
    return new Order(
        h.id(),
        h.customerId(),
        h.customerName(),
        h.orderedAt(),
        h.status(),
        h.totalAmount(),
        items);
  }

  private static int generatedKey(PreparedStatement ps) throws SQLException {
    try (ResultSet rs = ps.getGeneratedKeys()) {
      if (!rs.next()) {
        throw new SQLException("생성된 키를 받지 못했습니다");
      }
      return rs.getInt(1);
    }
  }
}
