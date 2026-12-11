package market.db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import market.TestDb;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class SchemaInitializerTest {
  private static final Set<String> TABLES =
      Set.of("products", "categories", "customers", "orders", "order_items", "stock_ins", "admins");

  private static List<String> column(Connection c, String sql) throws SQLException {
    List<String> out = new ArrayList<>();
    try (Statement s = c.createStatement();
        ResultSet rs = s.executeQuery(sql)) {
      while (rs.next()) {
        out.add(rs.getString(1));
      }
    }
    return out;
  }

  private static int count(Connection c, String sql) throws SQLException {
    try (Statement s = c.createStatement();
        ResultSet rs = s.executeQuery(sql)) {
      rs.next();
      return rs.getInt(1);
    }
  }

  @Test
  @Tag("db")
  void createsAllTablesOnEmptyServer() throws SQLException {
    TestDb.drop();
    new SchemaInitializer(TestDb.config()).initialize();
    try (Connection c = TestDb.provider().get()) {
      List<String> tables =
          column(
              c,
              "SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()");
      assertEquals(TABLES, Set.copyOf(tables));
      int fks =
          count(
              c,
              "SELECT COUNT(*) FROM information_schema.REFERENTIAL_CONSTRAINTS"
                  + " WHERE CONSTRAINT_SCHEMA = DATABASE()");
      assertEquals(5, fks);
    }
  }

  @Test
  @Tag("db")
  void migratesLegacyProductsKeepingRows() throws SQLException {
    ConnectionProvider p = TestDb.empty();
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      // 과제로 받은 원본 코드의 DDL 그대로입니다.
      s.executeUpdate(
          "CREATE TABLE IF NOT EXISTS products (id INT AUTO_INCREMENT PRIMARY KEY, "
              + "name VARCHAR(100) NOT NULL, description TEXT, price DECIMAL(10,2) NOT NULL, "
              + "stock INT NOT NULL)");
      s.executeUpdate(
          "INSERT INTO products(name, description, price, stock) VALUES"
              + " ('노트북', '원본 행', 1200000, 5), ('마우스', NULL, 25000, -2)");
    }
    new SchemaInitializer(TestDb.config()).initialize();
    try (Connection c = p.get()) {
      assertEquals(2, count(c, "SELECT COUNT(*) FROM products"));
      List<String> cols =
          column(
              c,
              "SELECT COLUMN_NAME FROM information_schema.COLUMNS"
                  + " WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'products'");
      assertTrue(
          cols.containsAll(
              List.of("category_id", "safety_stock", "lead_time_days", "created_at", "updated_at")),
          cols.toString());
      assertEquals(
          1,
          count(
              c,
              "SELECT COUNT(*) FROM products WHERE safety_stock = 10 AND lead_time_days = 3 AND"
                  + " name = '노트북' AND description = '원본 행' AND price = 1200000 AND stock = 5"));
      // 원본 코드가 막지 않던 음수 재고는 CHECK 제약 전에 0으로 맞춰집니다.
      assertEquals(0, count(c, "SELECT stock FROM products WHERE name = '마우스'"));
    }
  }

  private static void createLegacyProducts(ConnectionProvider p) throws SQLException {
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      s.executeUpdate(
          "CREATE TABLE products (id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(100) NOT NULL,"
              + " description TEXT, price DECIMAL(10,2) NOT NULL, stock INT NOT NULL)");
      s.executeUpdate("INSERT INTO products(name, price, stock) VALUES ('pen', 1000, 3)");
    }
  }

  @Test
  @Tag("db")
  void migratedProductsGetConstraintsAndRerunIsSafe() throws SQLException {
    ConnectionProvider p = TestDb.empty();
    createLegacyProducts(p);
    SchemaInitializer init = new SchemaInitializer(TestDb.config());
    init.initialize();
    init.initialize();
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      assertThrows(SQLException.class, () -> s.executeUpdate("UPDATE products SET stock = -1"));
      assertThrows(
          SQLIntegrityConstraintViolationException.class,
          () -> s.executeUpdate("UPDATE products SET category_id = 999"));
    }
  }

  @Test
  @Tag("db")
  void convertsLatin1DatabaseToUtf8mb4() throws SQLException {
    TestDb.empty();
    try (Connection c = TestDb.provider().get();
        Statement s = c.createStatement()) {
      s.executeUpdate(
          "ALTER DATABASE " + TestDb.NAME + " CHARACTER SET latin1 COLLATE latin1_swedish_ci");
    }
    ConnectionProvider p = TestDb.provider();
    createLegacyProducts(p);
    new SchemaInitializer(TestDb.config()).initialize();
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      s.executeUpdate("INSERT INTO categories(name) VALUES ('문구')");
      s.executeUpdate("UPDATE products SET name = '연필'");
      assertEquals(
          0,
          count(
              c,
              "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()"
                  + " AND TABLE_COLLATION NOT LIKE 'utf8mb4%'"));
    }
  }

  @Test
  @Tag("db")
  void scriptRunsWithSafeUpdatesOn() throws SQLException, IOException {
    ConnectionProvider p = TestDb.empty();
    createLegacyProducts(p);
    String script =
        new String(Files.readAllBytes(Path.of("sql/schema.sql")), StandardCharsets.UTF_8);
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      // MySQL Workbench의 기본값(Safe Updates)을 흉내 냅니다.
      s.execute("SET sql_safe_updates = 1");
      for (String sql : SchemaInitializer.statements(script)) {
        s.execute(sql);
      }
      assertEquals(1, count(c, "SELECT @@sql_safe_updates"));
    }
  }

  @Test
  @Tag("db")
  void sessionUsesKoreanTime() throws SQLException {
    try (Connection c = TestDb.fresh().get();
        Statement s = c.createStatement();
        ResultSet rs = s.executeQuery("SELECT TIMESTAMPDIFF(MINUTE, UTC_TIMESTAMP(), NOW())")) {
      rs.next();
      assertEquals(540, rs.getInt(1));
    }
  }

  @Test
  void unclosedStandaloneBlockFails() {
    assertThrows(
        IllegalStateException.class,
        () ->
            SchemaInitializer.statements("-- >>> standalone\nUSE x;\nCREATE TABLE a (id INT);\n"));
  }

  @Test
  @Tag("db")
  void idempotent() {
    TestDb.fresh();
    SchemaInitializer init = new SchemaInitializer(TestDb.config());
    assertDoesNotThrow(init::initialize);
    assertDoesNotThrow(init::initialize);
  }

  @Test
  @Tag("db")
  void rejectsNegativeStock() throws SQLException {
    ConnectionProvider p = TestDb.fresh();
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      s.executeUpdate("INSERT INTO products(name, price, stock) VALUES ('펜', 1000, 3)");
      assertThrows(SQLException.class, () -> s.executeUpdate("UPDATE products SET stock = -1"));
      assertThrows(SQLException.class, () -> s.executeUpdate("UPDATE products SET price = -1"));
    }
  }

  @Test
  @Tag("db")
  void restrictsReferencedDelete() throws SQLException {
    ConnectionProvider p = TestDb.fresh();
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      s.executeUpdate("INSERT INTO categories(id, name) VALUES (1, '문구')");
      s.executeUpdate(
          "INSERT INTO products(id, name, price, stock, category_id) VALUES (1, '펜', 1000, 3, 1)");
      s.executeUpdate("INSERT INTO customers(id, name, email) VALUES (1, '김가상', 'a@example.com')");
      s.executeUpdate("INSERT INTO orders(id, customer_id, total_amount) VALUES (1, 1, 1000)");
      s.executeUpdate(
          "INSERT INTO order_items(order_id, product_id, quantity, unit_price) VALUES (1, 1, 1,"
              + " 1000)");
      assertThrows(
          SQLIntegrityConstraintViolationException.class,
          () -> s.executeUpdate("DELETE FROM products WHERE id = 1"));
      assertThrows(
          SQLIntegrityConstraintViolationException.class,
          () -> s.executeUpdate("DELETE FROM categories WHERE id = 1"));
      assertThrows(
          SQLIntegrityConstraintViolationException.class,
          () -> s.executeUpdate("DELETE FROM customers WHERE id = 1"));
    }
  }

  @Test
  void splitsStatementsAndSkipsStandaloneBlock() {
    String script =
        "-- 주석\n-- >>> standalone\nCREATE DATABASE x;\nUSE x;\n-- <<< standalone\n"
            + "CREATE TABLE a (\n  id INT\n);\nSET @s = 1;\n";
    List<String> st = SchemaInitializer.statements(script);
    assertEquals(List.of("CREATE TABLE a (\n  id INT\n)", "SET @s = 1"), st);
    assertFalse(st.stream().anyMatch(x -> x.startsWith("USE")));
  }

  @Test
  void submittedSqlMatchesBundledScript() throws IOException {
    assertArrayEquals(
        Files.readAllBytes(Path.of("res/schema.sql")),
        Files.readAllBytes(Path.of("sql/schema.sql")),
        "sql/schema.sql은 res/schema.sql과 같아야 합니다");
  }
}
