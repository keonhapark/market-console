package market.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import market.db.ConnectionProvider;

/** 분석·예측 테스트용 데이터를 SQL로 바로 넣는 도우미입니다. 주문 서비스(W2)에 기대지 않고 원하는 시각의 주문을 만듭니다. */
final class SalesFixture {
  private final ConnectionProvider provider;
  private int customerSeq;

  SalesFixture(ConnectionProvider provider) {
    this.provider = provider;
  }

  /** 상품을 넣고 id를 돌려줍니다. */
  int product(String name, int price, int stock, int safetyStock, int leadTimeDays)
      throws SQLException {
    return insert(
        "INSERT INTO products(name, price, stock, safety_stock, lead_time_days) VALUES (?,?,?,?,?)",
        name,
        price,
        stock,
        safetyStock,
        leadTimeDays);
  }

  /** 가상 고객을 넣고 id를 돌려줍니다. */
  int customer(String name) throws SQLException {
    customerSeq++;
    return insert(
        "INSERT INTO customers(name, email, created_at) VALUES (?,?,?)",
        name,
        "test.c" + customerSeq + "@example.com",
        LocalDateTime.of(2026, 1, 1, 0, 0));
  }

  /** 상품 한 줄짜리 주문을 넣습니다. 합계는 단가 × 수량입니다. */
  int order(int customerId, LocalDateTime at, String status, int productId, int qty, int unitPrice)
      throws SQLException {
    int orderId =
        insert(
            "INSERT INTO orders(customer_id, ordered_at, status, total_amount) VALUES (?,?,?,?)",
            customerId,
            at,
            status,
            BigDecimal.valueOf((long) unitPrice * qty));
    insert(
        "INSERT INTO order_items(order_id, product_id, quantity, unit_price) VALUES (?,?,?,?)",
        orderId,
        productId,
        qty,
        unitPrice);
    return orderId;
  }

  /** 결제 완료 주문을 넣습니다. */
  int paid(int customerId, LocalDateTime at, int productId, int qty, int unitPrice)
      throws SQLException {
    return order(customerId, at, "PAID", productId, qty, unitPrice);
  }

  /** 입고 예정을 넣습니다. */
  void plannedStockIn(int productId, int qty) throws SQLException {
    insert(
        "INSERT INTO stock_ins(product_id, quantity, status, created_at) VALUES (?,?,'PLANNED',?)",
        productId,
        qty,
        LocalDateTime.of(2026, 1, 1, 0, 0));
  }

  /** 이미 입고된 기록을 넣습니다(입고 예정 합계에 들어가면 안 됨). */
  void receivedStockIn(int productId, int qty) throws SQLException {
    LocalDateTime at = LocalDateTime.of(2026, 1, 1, 0, 0);
    insert(
        "INSERT INTO stock_ins(product_id, quantity, status, received_at, created_at)"
            + " VALUES (?,?,'RECEIVED',?,?)",
        productId,
        qty,
        at,
        at);
  }

  private int insert(String sql, Object... args) throws SQLException {
    try (Connection c = provider.get();
        PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
      for (int i = 0; i < args.length; i++) {
        ps.setObject(i + 1, args[i]);
      }
      ps.executeUpdate();
      try (ResultSet rs = ps.getGeneratedKeys()) {
        return rs.next() ? rs.getInt(1) : 0;
      }
    }
  }
}
