package market.db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import market.TestDb;
import market.error.DataAccessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class SeedLoaderTest {
  private ConnectionProvider p;

  @BeforeEach
  void setUp() {
    p = TestDb.fresh();
  }

  private int count(String sql) throws SQLException {
    try (Connection c = p.get();
        Statement s = c.createStatement();
        ResultSet rs = s.executeQuery(sql)) {
      rs.next();
      return rs.getInt(1);
    }
  }

  private void exec(String sql) throws SQLException {
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      s.executeUpdate(sql);
    }
  }

  @Test
  @Tag("db")
  void seedsWhenEmpty() throws SQLException {
    assertTrue(new SeedLoader(p).seedIfEmpty());
    assertEquals(6, count("SELECT COUNT(*) FROM categories"));
    assertTrue(count("SELECT COUNT(*) FROM products") >= 40);
    assertTrue(count("SELECT COUNT(*) FROM customers") >= 120);
    assertTrue(count("SELECT COUNT(*) FROM orders") >= 2000);
    assertEquals(
        0,
        count(
            "SELECT COUNT(*) FROM orders WHERE ordered_at < CURDATE() - INTERVAL 90 DAY"
                + " OR ordered_at > NOW()"),
        "모든 주문은 최근 90일 안에 있어야 합니다");
    assertTrue(
        count("SELECT COUNT(*) FROM orders WHERE ordered_at >= CURDATE() - INTERVAL 1 DAY") > 0);
    assertTrue(count("SELECT COUNT(*) FROM stock_ins WHERE status = 'PLANNED'") > 0);
    assertEquals(0, count("SELECT COUNT(*) FROM admins"), "관리자는 W5가 만듭니다");
  }

  @Test
  @Tag("db")
  void keepsExistingProducts() throws SQLException {
    exec("INSERT INTO products(name, price, stock) VALUES ('기존상품', 5000, 7)");
    new SeedLoader(p).seedIfEmpty();
    assertEquals(1, count("SELECT COUNT(*) FROM products WHERE name = '기존상품' AND stock = 7"));
    assertEquals(41, count("SELECT COUNT(*) FROM products"));
  }

  @Test
  @Tag("db")
  void noopWhenOrdersExist() throws SQLException {
    SeedLoader loader = new SeedLoader(p);
    assertTrue(loader.seedIfEmpty());
    int orders = count("SELECT COUNT(*) FROM orders");
    assertFalse(loader.seedIfEmpty());
    assertEquals(orders, count("SELECT COUNT(*) FROM orders"));
  }

  @Test
  @Tag("db")
  void hasCriticalStock() throws SQLException {
    new SeedLoader(p).seedIfEmpty();
    // 오늘을 뺀 최근 14일, 취소 제외 일평균 판매량으로 남은 일수를 계산합니다(W4 예측과 같은 정의).
    int critical =
        count(
            "SELECT COUNT(*) FROM products p JOIN ("
                + " SELECT oi.product_id, SUM(oi.quantity) / 14 AS avg_daily FROM order_items oi"
                + " JOIN orders o ON o.id = oi.order_id WHERE o.status <> 'CANCELLED'"
                + " AND o.ordered_at >= CURDATE() - INTERVAL 14 DAY AND o.ordered_at < CURDATE()"
                + " GROUP BY oi.product_id) s ON s.product_id = p.id"
                + " WHERE p.stock / s.avg_daily <= 3");
    assertTrue(critical >= 3, "남은 일수 3일 이하 상품 수: " + critical);
  }

  @Test
  @Tag("db")
  void ledgerConsistent() throws SQLException {
    new SeedLoader(p).seedIfEmpty();
    assertEquals(0, count("SELECT COUNT(*) FROM products WHERE stock < 0"));
    assertEquals(
        0,
        count(
            "SELECT COUNT(*) FROM orders o JOIN (SELECT order_id, SUM(quantity * unit_price) AS s"
                + " FROM order_items GROUP BY order_id) t ON t.order_id = o.id"
                + " WHERE t.s <> o.total_amount"));
    assertEquals(
        0,
        count(
            "SELECT COUNT(*) FROM orders o WHERE NOT EXISTS"
                + " (SELECT 1 FROM order_items i WHERE i.order_id = o.id)"),
        "상세 없는 주문이 없어야 합니다");
    assertEquals(
        0,
        count(
            "SELECT COUNT(*) FROM orders o JOIN customers c ON c.id = o.customer_id"
                + " WHERE o.ordered_at < c.created_at"),
        "가입 전에 주문한 고객이 없어야 합니다");
  }

  @Test
  @Tag("db")
  void reseedKeepsUserProductsAndRebuilds() throws SQLException {
    SeedLoader loader = new SeedLoader(p);
    loader.seedIfEmpty();
    int orders = count("SELECT COUNT(*) FROM orders");
    exec(
        "INSERT INTO products(name, price, stock, category_id)"
            + " SELECT '내 상품', 1000, 3, id FROM categories WHERE name = '식품'");
    loader.reseed();
    assertEquals(1, count("SELECT COUNT(*) FROM products WHERE name = '내 상품'"));
    assertEquals(41, count("SELECT COUNT(*) FROM products"));
    assertEquals(6, count("SELECT COUNT(*) FROM categories"));
    assertEquals(orders, count("SELECT COUNT(*) FROM orders"));
  }

  /** 연결마다 DB 시각을 고정합니다(SET TIMESTAMP). 자정 직후·직전에 불러오는 경우를 흉내 냅니다. */
  private ConnectionProvider at(String time) {
    return () -> {
      Connection c = p.get();
      try (Statement s = c.createStatement()) {
        s.execute("SET TIMESTAMP = UNIX_TIMESTAMP(CONCAT(CURDATE(), ' " + time + "'))");
      }
      return c;
    };
  }

  private int countAt(ConnectionProvider cp, String sql) throws SQLException {
    try (Connection c = cp.get();
        Statement s = c.createStatement();
        ResultSet rs = s.executeQuery(sql)) {
      rs.next();
      return rs.getInt(1);
    }
  }

  @Test
  @Tag("db")
  void loadsJustAfterMidnightWithTodayOrdersAndNoFuture() throws SQLException {
    for (String time : new String[] {"00:05:00", "23:59:00"}) {
      p = TestDb.fresh();
      ConnectionProvider cp = at(time);
      assertTrue(new SeedLoader(cp).seedIfEmpty());
      assertEquals(0, countAt(cp, "SELECT COUNT(*) FROM orders WHERE ordered_at > NOW()"), time);
      assertTrue(
          countAt(cp, "SELECT COUNT(*) FROM orders WHERE ordered_at >= CURDATE()") > 0,
          time + "에 불러와도 오늘 주문이 있어야 합니다");
      assertEquals(
          0,
          countAt(cp, "SELECT COUNT(*) FROM orders WHERE ordered_at < CURDATE() - INTERVAL 90 DAY"),
          time);
    }
  }

  @Test
  @Tag("db")
  void appendsAfterExistingIdsWithoutTouchingThem() throws SQLException {
    exec("INSERT INTO products(id, name, price, stock) VALUES (100, '기존상품', 5000, 7)");
    exec("INSERT INTO customers(id, name, email) VALUES (50, '기존고객', 'USER001@example.com')");
    assertTrue(new SeedLoader(p).seedIfEmpty(), "기존 고객 이메일과 겹치지 않아야 합니다");
    assertEquals(0, count("SELECT COUNT(*) FROM order_items WHERE product_id = 100"));
    assertEquals(0, count("SELECT COUNT(*) FROM orders WHERE customer_id = 50"));
    assertEquals(0, count("SELECT COUNT(*) FROM products WHERE id BETWEEN 1 AND 99"));
    assertEquals(7, count("SELECT stock FROM products WHERE id = 100"));
  }

  @Test
  @Tag("db")
  void reseedKeepsUserProductWithSeedName() throws SQLException {
    SeedLoader loader = new SeedLoader(p);
    loader.seedIfEmpty();
    exec("INSERT INTO products(name, description, price, stock) VALUES ('볼캡', '내가 만든 모자', 1, 1)");
    loader.reseed();
    assertEquals(1, count("SELECT COUNT(*) FROM products WHERE description = '내가 만든 모자'"));
    assertEquals(
        1, count("SELECT COUNT(*) FROM products WHERE name = '볼캡' AND description <> '내가 만든 모자'"));
  }

  @Test
  @Tag("db")
  void reseedFailureLeavesEverythingAsBefore() throws SQLException {
    SeedLoader loader = new SeedLoader(p);
    loader.seedIfEmpty();
    String snapshot =
        "SELECT (SELECT COUNT(*) FROM orders) * 100000 + (SELECT COUNT(*) FROM customers) * 100"
            + " + (SELECT COUNT(*) FROM products)";
    int before = count(snapshot);
    exec(
        "CREATE TRIGGER fail_items BEFORE INSERT ON order_items FOR EACH ROW"
            + " SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test'");
    assertThrows(DataAccessException.class, loader::reseed);
    assertEquals(before, count(snapshot));
  }

  @Test
  @Tag("db")
  void statusesSpreadByRecency() throws SQLException {
    new SeedLoader(p).seedIfEmpty();
    int total = count("SELECT COUNT(*) FROM orders");
    int cancelled = count("SELECT COUNT(*) FROM orders WHERE status = 'CANCELLED'");
    assertTrue(cancelled * 100 >= total * 6 && cancelled * 100 <= total * 10, "취소 6~10%");
    assertTrue(count("SELECT COUNT(*) FROM orders WHERE status = 'PAID'") >= 40);
    assertTrue(count("SELECT COUNT(*) FROM orders WHERE status = 'SHIPPED'") >= 80);
    assertEquals(
        0,
        count(
            "SELECT COUNT(*) FROM orders WHERE status IN ('PAID', 'SHIPPED')"
                + " AND ordered_at < CURDATE() - INTERVAL 10 DAY"),
        "오래된 주문이 결제 완료·배송 중으로 남지 않아야 합니다");
  }

  @Test
  @Tag("db")
  void newCustomersOrderOnce() throws SQLException {
    new SeedLoader(p).seedIfEmpty();
    int oneOrderRecent =
        count(
            "SELECT COUNT(*) FROM (SELECT customer_id FROM orders GROUP BY customer_id"
                + " HAVING COUNT(*) = 1 AND MIN(ordered_at) >= CURDATE() - INTERVAL 30 DAY) t");
    assertTrue(oneOrderRecent >= 5, "최근 첫 주문 1건인 신규 고객 수: " + oneOrderRecent);
  }

  @Test
  void submittedSeedMatchesBundled() throws IOException {
    assertArrayEquals(
        Files.readAllBytes(Path.of("res/seed.sql")),
        Files.readAllBytes(Path.of("sql/seed.sql")),
        "sql/seed.sql은 res/seed.sql과 같아야 합니다");
  }
}
