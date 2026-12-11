package market.app;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import market.TestDb;
import market.db.ConnectionProvider;
import market.domain.SimEvent;
import market.error.ConflictException;
import market.event.CategoriesChanged;
import market.event.CustomersChanged;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.service.SimulatorService;
import market.util.Clock;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 설정 화면의 "가상 데이터 다시 만들기" 경로를 확인합니다. */
@Tag("db")
class AppContextReseedTest {

  private static int count(ConnectionProvider p, String table) throws SQLException {
    try (Connection c = p.get();
        Statement s = c.createStatement();
        ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
      rs.next();
      return rs.getInt(1);
    }
  }

  private static SimulatorService simulator(boolean running) {
    return new SimulatorService() {
      @Override
      public void start(int ordersPerMinute) {
        throw new UnsupportedOperationException();
      }

      @Override
      public void stop() {
        throw new UnsupportedOperationException();
      }

      @Override
      public boolean isRunning() {
        return running;
      }

      @Override
      public void setRate(int ordersPerMinute) {
        throw new UnsupportedOperationException();
      }

      @Override
      public Runnable addListener(Consumer<SimEvent> l) {
        throw new UnsupportedOperationException();
      }
    };
  }

  @Test
  void reseedFillsDataKeepsAdminsAndPublishesEvents() throws SQLException {
    ConnectionProvider p = TestDb.fresh();
    AppContext ctx = new AppContext(p, Clock.system());
    ctx.auth().ensureDefaultAdmin();
    List<String> events = new ArrayList<>();
    ctx.events().subscribe(ProductsChanged.class, e -> events.add("products"));
    ctx.events().subscribe(CategoriesChanged.class, e -> events.add("categories"));
    ctx.events().subscribe(CustomersChanged.class, e -> events.add("customers"));
    ctx.events().subscribe(OrdersChanged.class, e -> events.add("orders"));
    ctx.events().subscribe(StockInsChanged.class, e -> events.add("stockIns"));

    ctx.reseedDemoData();

    assertTrue(count(p, "orders") > 0);
    assertTrue(count(p, "products") > 0);
    assertEquals(1, count(p, "admins"));
    assertEquals(List.of("products", "categories", "customers", "orders", "stockIns"), events);
  }

  @Test
  void runningSimulatorBlocksReseed() {
    assertThrows(
        ConflictException.class, () -> AppContext.requireSimulatorStopped(simulator(true)));
    assertDoesNotThrow(() -> AppContext.requireSimulatorStopped(simulator(false)));
  }
}
