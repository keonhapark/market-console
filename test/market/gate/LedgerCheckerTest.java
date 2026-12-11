package market.gate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import market.TestDb;
import market.db.ConnectionProvider;
import market.db.SeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** LedgerChecker 자체 테스트. 장부를 일부러 깨뜨린 DB에서 위반이 잡히고, 맞는 DB에서는 잡히지 않는지 확인합니다. */
@Tag("db")
class LedgerCheckerTest {
  private ConnectionProvider p;
  private int pen;
  private int note;
  private int customer;

  @BeforeEach
  void setUp() throws SQLException {
    p = TestDb.fresh();
    pen = insert("INSERT INTO products(name, price, stock) VALUES ('펜', 1000.00, 20)");
    note = insert("INSERT INTO products(name, price, stock) VALUES ('공책', 2500.50, 10)");
    customer = insert("INSERT INTO customers(name, email) VALUES ('가상 고객', 'a@example.com')");
  }

  @Test
  void consistentHistoryHasNoViolations() throws SQLException {
    LedgerChecker.Baseline base = LedgerChecker.snapshot(p);
    int o1 = order(pen, 3, "1000.00", note, 2, "2500.50");
    order(pen, 1, "1000.00", note, 1, "2500.50");
    cancel(o1);
    int si = planStockIn(note, 7);
    receive(si);
    planStockIn(pen, 100); // 확정 전 입고 예정은 재고에 영향이 없습니다.

    assertEquals(List.of(), LedgerChecker.check(p, base));
    assertEquals(2, base.size());
  }

  @Test
  void emptyDbHasNoViolations() {
    ConnectionProvider empty = TestDb.fresh(); // setUp에서 넣은 행을 지운 빈 스키마
    LedgerChecker.Baseline base = LedgerChecker.snapshot(empty);
    assertEquals(0, base.size());
    assertEquals(List.of(), LedgerChecker.check(empty, base));
  }

  @Test
  void seededDbHasNoViolations() {
    ConnectionProvider seeded = TestDb.fresh();
    assertTrue(new SeedLoader(seeded).seedIfEmpty());
    LedgerChecker.Baseline base = LedgerChecker.snapshot(seeded);

    assertTrue(base.size() > 0);
    assertEquals(List.of(), LedgerChecker.check(seeded, base));
  }

  @Test
  void negativeStockIsCaught() throws SQLException {
    // CHECK 제약이 음수 재고를 막으므로, 검사기 확인을 위해 잠시 끕니다.
    exec("ALTER TABLE products ALTER CHECK chk_products_nonneg NOT ENFORCED");
    exec("UPDATE products SET stock = -2 WHERE id = " + pen);

    List<String> v = LedgerChecker.check(p);
    assertEquals(1, v.size(), v.toString());
    assertTrue(v.get(0).contains("재고가 음수입니다(-2)"), v.toString());
  }

  @Test
  void totalMismatchIsCaught() throws SQLException {
    int o = order(pen, 2, "1000.00", note, 1, "2500.50");
    exec("UPDATE orders SET total_amount = total_amount + 0.01 WHERE id = " + o);

    List<String> v = LedgerChecker.check(p);
    assertEquals(1, v.size(), v.toString());
    assertTrue(v.get(0).contains("주문 " + o + ": 총액 4500.51"), v.toString());
  }

  @Test
  void orderWithoutItemsButNonZeroTotalIsCaught() throws SQLException {
    int o = insert("INSERT INTO orders(customer_id, total_amount) VALUES (" + customer + ", 500)");

    List<String> v = LedgerChecker.check(p);
    assertEquals(1, v.size(), v.toString());
    assertTrue(v.get(0).contains("주문 " + o), v.toString());
  }

  @Test
  void stockEditedOutsideLedgerIsCaught() throws SQLException {
    LedgerChecker.Baseline base = LedgerChecker.snapshot(p);
    exec("UPDATE products SET stock = stock + 5 WHERE id = " + pen);

    List<String> v = LedgerChecker.check(p, base);
    assertEquals(1, v.size(), v.toString());
    assertTrue(
        v.get(0).contains("상품 " + pen + ": 장부 불일치") && v.get(0).contains("차이 5"), v.toString());
  }

  @Test
  void orderWithoutStockDecrementIsCaught() throws SQLException {
    LedgerChecker.Baseline base = LedgerChecker.snapshot(p);
    int o = insert("INSERT INTO orders(customer_id, total_amount) VALUES (" + customer + ", 3000)");
    exec(
        "INSERT INTO order_items(order_id, product_id, quantity, unit_price) VALUES ("
            + o
            + ", "
            + pen
            + ", 3, 1000)");

    List<String> v = LedgerChecker.check(p, base);
    assertEquals(1, v.size(), v.toString());
    assertTrue(v.get(0).contains("상품 " + pen) && v.get(0).contains("차이 3"), v.toString());
  }

  @Test
  void cancelWithoutRestoreIsCaught() throws SQLException {
    int o = order(pen, 4, "1000.00", note, 1, "2500.50");
    LedgerChecker.Baseline base = LedgerChecker.snapshot(p);
    exec("UPDATE orders SET status = 'CANCELLED' WHERE id = " + o);

    List<String> v = LedgerChecker.check(p, base);
    assertEquals(2, v.size(), v.toString());
  }

  @Test
  void receiveWithoutIncrementIsCaught() throws SQLException {
    int si = planStockIn(note, 7);
    LedgerChecker.Baseline base = LedgerChecker.snapshot(p);
    exec("UPDATE stock_ins SET status = 'RECEIVED', received_at = NOW() WHERE id = " + si);

    List<String> v = LedgerChecker.check(p, base);
    assertEquals(1, v.size(), v.toString());
    assertTrue(v.get(0).contains("상품 " + note) && v.get(0).contains("차이 -7"), v.toString());
  }

  @Test
  void productAddedAfterSnapshotIsIgnoredByLedger() throws SQLException {
    LedgerChecker.Baseline base = LedgerChecker.snapshot(p);
    insert("INSERT INTO products(name, price, stock) VALUES ('지우개', 500, 9)");

    assertEquals(List.of(), LedgerChecker.check(p, base));
  }

  // ---- 장부를 지키는 정상 동작을 SQL로 흉내 내는 도우미 ----

  /** 두 상품을 담은 주문을 만들고 재고를 줄입니다. */
  private int order(int a, int qa, String pa, int b, int qb, String pb) throws SQLException {
    try (Connection c = p.get()) {
      c.setAutoCommit(false);
      int o =
          insert(
              c,
              "INSERT INTO orders(customer_id, total_amount) VALUES ("
                  + customer
                  + ", "
                  + pa
                  + " * "
                  + qa
                  + " + "
                  + pb
                  + " * "
                  + qb
                  + ")");
      item(c, o, a, qa, pa);
      item(c, o, b, qb, pb);
      c.commit();
      return o;
    }
  }

  private static void item(Connection c, int order, int product, int qty, String price)
      throws SQLException {
    try (Statement s = c.createStatement()) {
      s.executeUpdate(
          "INSERT INTO order_items(order_id, product_id, quantity, unit_price) VALUES ("
              + order
              + ", "
              + product
              + ", "
              + qty
              + ", "
              + price
              + ")");
      s.executeUpdate("UPDATE products SET stock = stock - " + qty + " WHERE id = " + product);
    }
  }

  /** 주문을 취소하고 재고를 되돌립니다. */
  private void cancel(int order) throws SQLException {
    exec("UPDATE orders SET status = 'CANCELLED' WHERE id = " + order);
    exec(
        "UPDATE products p JOIN order_items i ON i.product_id = p.id"
            + " SET p.stock = p.stock + i.quantity WHERE i.order_id = "
            + order);
  }

  private int planStockIn(int product, int qty) throws SQLException {
    return insert(
        "INSERT INTO stock_ins(product_id, quantity) VALUES (" + product + ", " + qty + ")");
  }

  /** 입고를 확정하고 재고를 늘립니다. */
  private void receive(int stockIn) throws SQLException {
    exec(
        "UPDATE products p JOIN stock_ins s ON s.product_id = p.id"
            + " SET p.stock = p.stock + s.quantity WHERE s.id = "
            + stockIn);
    exec("UPDATE stock_ins SET status = 'RECEIVED', received_at = NOW() WHERE id = " + stockIn);
  }

  private void exec(String sql) throws SQLException {
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      s.executeUpdate(sql);
    }
  }

  private int insert(String sql) throws SQLException {
    try (Connection c = p.get()) {
      return insert(c, sql);
    }
  }

  private static int insert(Connection c, String sql) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
      ps.executeUpdate();
      try (ResultSet rs = ps.getGeneratedKeys()) {
        rs.next();
        return rs.getInt(1);
      }
    }
  }
}
