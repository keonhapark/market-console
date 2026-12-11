package market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import market.app.AppContext;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("db")
class MainFlowTest {
  @Test
  void bootstrapsFreshDb() throws Exception {
    TestDb.drop();
    AppContext ctx = Main.bootstrap(TestDb.config());
    try (Connection c = ctx.connections().get();
        Statement s = c.createStatement()) {
      assertTrue(count(s, "SELECT COUNT(*) FROM orders") >= 2000);
      assertEquals(1, count(s, "SELECT COUNT(*) FROM admins"));
    }
  }

  @Test
  void bootstrapTwiceKeepsData() throws Exception {
    TestDb.drop();
    Main.bootstrap(TestDb.config());
    AppContext ctx = Main.bootstrap(TestDb.config());
    try (Connection c = ctx.connections().get();
        Statement s = c.createStatement()) {
      long orders = count(s, "SELECT COUNT(*) FROM orders");
      assertTrue(orders >= 2000);
      assertEquals(1, count(s, "SELECT COUNT(*) FROM admins"));
    }
  }

  private static long count(Statement s, String sql) throws Exception {
    try (ResultSet rs = s.executeQuery(sql)) {
      return rs.next() ? rs.getLong(1) : -1;
    }
  }
}
