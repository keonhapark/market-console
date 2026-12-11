package market.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import market.TestDb;
import market.error.DataAccessException;
import market.error.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("db")
class TxTest {
  private ConnectionProvider provider;
  private Tx tx;

  @BeforeEach
  void setUp() {
    provider = TestDb.fresh();
    tx = new Tx(provider);
  }

  private int countProducts() throws SQLException {
    try (Connection c = provider.get();
        Statement s = c.createStatement();
        ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM products")) {
      rs.next();
      return rs.getInt(1);
    }
  }

  private static int insertOne(Connection c) throws SQLException {
    try (Statement s = c.createStatement()) {
      return s.executeUpdate("INSERT INTO products(name, price, stock) VALUES ('펜', 1000, 3)");
    }
  }

  @Test
  void commitsOnSuccess() throws SQLException {
    tx.write(TxTest::insertOne);
    assertEquals(1, countProducts());
  }

  @Test
  void rollsBackOnAppException() throws SQLException {
    ValidationException boom = new ValidationException("name", "테스트 오류");
    ValidationException thrown =
        assertThrows(
            ValidationException.class,
            () ->
                tx.write(c -> {
                  insertOne(c);
                  throw boom;
                }));
    assertSame(boom, thrown);
    assertEquals(0, countProducts());
  }

  @Test
  void rollsBackAndWrapsSqlExceptionOnWrite() throws SQLException {
    assertThrows(
        DataAccessException.class,
        () ->
            tx.write(c -> {
              insertOne(c);
              try (Statement s = c.createStatement()) {
                return s.executeUpdate("SELEKT 1");
              }
            }));
    assertEquals(0, countProducts());
  }

  @Test
  void rollsBackOnRuntimeException() throws SQLException {
    IllegalStateException boom = new IllegalStateException("테스트");
    assertSame(
        boom,
        assertThrows(
            IllegalStateException.class,
            () ->
                tx.write(c -> {
                  insertOne(c);
                  throw boom;
                })));
    assertEquals(0, countProducts());
  }

  @Test
  void nestedTxIsRejected() throws SQLException {
    assertThrows(IllegalStateException.class, () -> tx.write(c -> tx.read(c2 -> 1)));
    assertEquals(1, (int) tx.read(c -> 1), "중첩 거부 뒤에도 같은 스레드에서 다시 쓸 수 있어야 합니다");
    assertEquals(0, countProducts());
  }

  @Test
  void wrapsSqlException() {
    assertThrows(
        DataAccessException.class,
        () ->
            tx.read(c -> {
              try (Statement s = c.createStatement()) {
                return s.executeQuery("SELEKT 1");
              }
            }));
  }
}
