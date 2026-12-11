package market.testsupport;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import market.TestDb;
import market.dao.jdbc.JdbcCategoryDao;
import market.dao.jdbc.JdbcCustomerDao;
import market.dao.jdbc.JdbcOrderDao;
import market.dao.jdbc.JdbcProductDao;
import market.dao.jdbc.JdbcSalesDao;
import market.dao.jdbc.JdbcStockInDao;
import market.db.ConnectionProvider;
import market.db.Tx;
import market.domain.CustomerDraft;
import market.domain.ProductDraft;
import market.event.AppEvent;
import market.event.CategoriesChanged;
import market.event.CustomersChanged;
import market.event.EventBus;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.service.OrderService;
import market.service.ProductService;
import market.service.SalesService;
import market.service.StockInService;
import market.service.impl.OrderServiceImpl;
import market.service.impl.ProductServiceImpl;
import market.service.impl.SalesServiceImpl;
import market.service.impl.StockInServiceImpl;

/** W2 서비스 테스트의 공용 준비물입니다. 만들 때마다 테스트 DB를 새로 만들고, 실제 DAO·서비스 구현(W1 상품, W3 고객 포함)을 조립합니다. */
public final class W2Fixture {
  /** 테스트 시계의 시작 시각(한국 시각). */
  public static final LocalDateTime START = LocalDateTime.of(2026, 12, 11, 10, 0);

  public final ConnectionProvider db = TestDb.fresh();
  public final Tx tx = new Tx(db);
  public final EventBus bus = new EventBus();
  public final MutableClock clock = new MutableClock(START);
  public final JdbcProductDao productDao = new JdbcProductDao(clock);
  public final JdbcCustomerDao customerDao = new JdbcCustomerDao(clock);
  public final JdbcOrderDao orderDao = new JdbcOrderDao();
  public final JdbcStockInDao stockInDao = new JdbcStockInDao(clock);
  public final JdbcSalesDao salesDao = new JdbcSalesDao();
  public final OrderService orders =
      new OrderServiceImpl(tx, orderDao, productDao, customerDao, bus, clock);
  public final StockInService stockIns =
      new StockInServiceImpl(tx, stockInDao, productDao, bus, clock);
  public final SalesService sales = new SalesServiceImpl(tx, salesDao);
  public final ProductService products =
      new ProductServiceImpl(tx, productDao, new JdbcCategoryDao(clock), bus);

  /** 발행된 이벤트를 순서대로 모읍니다. */
  public final List<AppEvent> events = new CopyOnWriteArrayList<>();

  /** 픽스처를 만들고 모든 이벤트 종류를 구독합니다. */
  public W2Fixture() {
    bus.subscribe(ProductsChanged.class, events::add);
    bus.subscribe(CategoriesChanged.class, events::add);
    bus.subscribe(CustomersChanged.class, events::add);
    bus.subscribe(OrdersChanged.class, events::add);
    bus.subscribe(StockInsChanged.class, events::add);
  }

  /**
   * 상품을 하나 넣고 ID를 돌려줍니다.
   *
   * @param name 이름
   * @param price 가격 문자열
   * @param stock 재고
   * @return 새 ID
   */
  public int product(String name, String price, int stock) {
    return productWithLeadTime(name, price, stock, 3);
  }

  /**
   * 리드타임을 정해 상품을 넣습니다.
   *
   * @param name 이름
   * @param price 가격 문자열
   * @param stock 재고
   * @param leadTimeDays 리드타임(일)
   * @return 새 ID
   */
  public int productWithLeadTime(String name, String price, int stock, int leadTimeDays) {
    ProductDraft d =
        new ProductDraft(name, null, new BigDecimal(price), stock, null, 10, leadTimeDays);
    return tx.write(c -> productDao.insert(c, d));
  }

  /**
   * 고객을 하나 넣고 ID를 돌려줍니다.
   *
   * @param name 이름
   * @return 새 ID
   */
  public int customer(String name) {
    String email = "c" + System.nanoTime() + "@example.test";
    return tx.write(c -> customerDao.insert(c, new CustomerDraft(name, email, null, null)));
  }

  /**
   * 상품의 현재 재고를 읽습니다.
   *
   * @param productId 상품 ID
   * @return 재고
   */
  public int stock(int productId) {
    return tx.read(c -> productDao.findById(c, productId).orElseThrow().stock());
  }

  /**
   * 테이블의 행 수를 셉니다.
   *
   * @param table 테이블 이름(테스트 코드의 상수만 넘깁니다)
   * @return 행 수
   */
  public int count(String table) {
    return tx.read(c -> countRows(c, table));
  }

  /**
   * 상품 가격을 바꿉니다(주문 단가 고정 확인용).
   *
   * @param productId 상품 ID
   * @param price 새 가격 문자열
   */
  public void setPrice(int productId, String price) {
    tx.write(c -> {
      try (PreparedStatement ps =
          c.prepareStatement("UPDATE products SET price = ? WHERE id = ?")) {
        ps.setBigDecimal(1, new BigDecimal(price));
        ps.setInt(2, productId);
        return ps.executeUpdate();
      }
    });
  }

  /**
   * 주문 상태를 서비스를 거치지 않고 바꿉니다(배송 완료 상태를 빠르게 만들 때).
   *
   * @param orderId 주문 ID
   * @param status 상태 이름
   */
  public void forceStatus(int orderId, String status) {
    tx.write(c -> {
      try (PreparedStatement ps = c.prepareStatement("UPDATE orders SET status = ? WHERE id = ?")) {
        ps.setString(1, status);
        ps.setInt(2, orderId);
        return ps.executeUpdate();
      }
    });
  }

  /**
   * 해당 종류의 이벤트가 몇 번 발행됐는지 셉니다.
   *
   * @param type 이벤트 종류
   * @return 횟수
   */
  public long eventCount(Class<? extends AppEvent> type) {
    return events.stream().filter(type::isInstance).count();
  }

  private static int countRows(Connection c, String table) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM " + table);
        ResultSet rs = ps.executeQuery()) {
      rs.next();
      return rs.getInt(1);
    }
  }
}
