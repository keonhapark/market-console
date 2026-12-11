package market.app;

import market.config.DbConfig;
import market.dao.AnalyticsDao;
import market.dao.CategoryDao;
import market.dao.CustomerDao;
import market.dao.ProductDao;
import market.dao.jdbc.JdbcAdminDao;
import market.dao.jdbc.JdbcAnalyticsDao;
import market.dao.jdbc.JdbcCategoryDao;
import market.dao.jdbc.JdbcCustomerDao;
import market.dao.jdbc.JdbcOrderDao;
import market.dao.jdbc.JdbcProductDao;
import market.dao.jdbc.JdbcSalesDao;
import market.dao.jdbc.JdbcStockInDao;
import market.db.ConnectionProvider;
import market.db.DriverManagerConnectionProvider;
import market.db.SeedLoader;
import market.db.Tx;
import market.error.ConflictException;
import market.event.CategoriesChanged;
import market.event.CustomersChanged;
import market.event.EventBus;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.service.AnalyticsService;
import market.service.AuthService;
import market.service.CategoryService;
import market.service.CustomerService;
import market.service.ForecastService;
import market.service.OrderService;
import market.service.ProductService;
import market.service.SalesService;
import market.service.SegmentService;
import market.service.SimulatorService;
import market.service.StatsService;
import market.service.StockInService;
import market.service.impl.AnalyticsServiceImpl;
import market.service.impl.AuthServiceImpl;
import market.service.impl.CategoryServiceImpl;
import market.service.impl.CustomerServiceImpl;
import market.service.impl.ForecastServiceImpl;
import market.service.impl.OrderServiceImpl;
import market.service.impl.PasswordHasher;
import market.service.impl.ProductServiceImpl;
import market.service.impl.SalesServiceImpl;
import market.service.impl.SegmentServiceImpl;
import market.service.impl.SimulatorServiceImpl;
import market.service.impl.StatsServiceImpl;
import market.service.impl.StockInServiceImpl;
import market.util.Clock;

/**
 * 객체 조립 지점(컴포지션 루트)입니다. DAO 구현과 서비스 구현을 여기서만 new 하고, 화면과 콘솔은 인터페이스만 받습니다.
 *
 * <p>워커는 서비스 구현을 추가할 때 해당 필드의 Placeholder 한 줄만 실제 구현으로 바꿉니다.
 */
public final class AppContext {
  private final ConnectionProvider connections;
  private final Tx tx;
  private final EventBus events = new EventBus();
  private final Clock clock;

  private final ProductService products;
  private final CategoryService categories;
  private final StatsService stats;
  private final CustomerService customers;
  private final OrderService orders;
  private final StockInService stockIns;
  private final SalesService sales;
  private final AnalyticsService analytics;
  private final ForecastService forecast;
  private final SegmentService segments;
  private final SimulatorService simulator;
  private final AuthService auth;

  /**
   * 설정으로 앱 객체를 조립합니다.
   *
   * @param cfg DB 접속 정보
   */
  public AppContext(DbConfig cfg) {
    this(new DriverManagerConnectionProvider(cfg), Clock.system());
  }

  /**
   * 연결 공급자와 시계를 직접 받아 조립합니다. 테스트에서 씁니다.
   *
   * @param connections 연결 공급자
   * @param clock 시계
   */
  public AppContext(ConnectionProvider connections, Clock clock) {
    this.connections = connections;
    this.clock = clock;
    this.tx = new Tx(connections);
    // W1: 상품·카테고리·통계
    ProductDao productDao = new JdbcProductDao(clock);
    CategoryDao categoryDao = new JdbcCategoryDao(clock);
    this.products = new ProductServiceImpl(tx, productDao, categoryDao, events);
    this.categories = new CategoryServiceImpl(tx, categoryDao, events);
    this.stats = new StatsServiceImpl(tx, productDao);
    // W3: 고객·등급
    AnalyticsDao analyticsDao = new JdbcAnalyticsDao();
    this.customers = new CustomerServiceImpl(tx, new JdbcCustomerDao(clock), events);
    this.segments = new SegmentServiceImpl(tx, analyticsDao, clock);
    // W2: 주문·입고·판매·시뮬레이터
    CustomerDao customerDao = new JdbcCustomerDao(clock);
    this.orders =
        new OrderServiceImpl(tx, new JdbcOrderDao(), productDao, customerDao, events, clock);
    this.stockIns =
        new StockInServiceImpl(tx, new JdbcStockInDao(clock), productDao, events, clock);
    this.sales = new SalesServiceImpl(tx, new JdbcSalesDao());
    // 앱에서는 실행할 때마다 다른 주문이 나오도록 시드를 시각에서 가져옵니다. 테스트는 고정 시드를 넘깁니다.
    this.simulator =
        new SimulatorServiceImpl(orders, customerDao, productDao, tx, clock, System.nanoTime());
    // W4: 분석·예측(상품 목록은 W1의 상품 DAO를 함께 씀)
    this.analytics = new AnalyticsServiceImpl(tx, analyticsDao, events, clock);
    this.forecast = new ForecastServiceImpl(tx, analyticsDao, productDao, events, clock);
    // W5: 로그인
    this.auth =
        new AuthServiceImpl(
            tx,
            new JdbcAdminDao(clock),
            new PasswordHasher(PasswordHasher.PRODUCTION_ITERATIONS),
            clock);
  }

  /**
   * 가상 데이터를 지우고 다시 넣은 뒤 화면이 새로 고치도록 이벤트를 발행합니다. 오래 걸리므로 EDT 밖에서 부릅니다.
   *
   * @throws ConflictException 주문 시뮬레이터가 실행 중일 때
   */
  public void reseedDemoData() {
    requireSimulatorStopped(simulator);
    new SeedLoader(connections).reseed();
    events.publish(new ProductsChanged());
    events.publish(new CategoriesChanged());
    events.publish(new CustomersChanged());
    events.publish(new OrdersChanged());
    events.publish(new StockInsChanged());
  }

  /** 시뮬레이터가 도는 중에 다시 만들면 들고 있는 상품·고객 ID가 사라지므로 거절합니다. */
  static void requireSimulatorStopped(SimulatorService simulator) {
    boolean running;
    try {
      running = simulator.isRunning();
    } catch (UnsupportedOperationException e) {
      // 아직 구현이 없는 자리표시자는 실행 중일 수 없습니다.
      running = false;
    }
    if (running) {
      throw new ConflictException("주문 시뮬레이터가 실행 중입니다. 정지한 뒤 다시 시도해 주세요");
    }
  }

  /**
   * 연결 공급자를 돌려줍니다.
   *
   * @return 연결 공급자
   */
  public ConnectionProvider connections() {
    return connections;
  }

  /**
   * 트랜잭션 템플릿을 돌려줍니다.
   *
   * @return Tx
   */
  public Tx tx() {
    return tx;
  }

  /**
   * 상품 서비스를 돌려줍니다.
   *
   * @return 상품 서비스
   */
  public ProductService products() {
    return products;
  }

  /**
   * 카테고리 서비스를 돌려줍니다.
   *
   * @return 카테고리 서비스
   */
  public CategoryService categories() {
    return categories;
  }

  /**
   * 통계 서비스를 돌려줍니다.
   *
   * @return 통계 서비스
   */
  public StatsService stats() {
    return stats;
  }

  /**
   * 고객 서비스를 돌려줍니다.
   *
   * @return 고객 서비스
   */
  public CustomerService customers() {
    return customers;
  }

  /**
   * 주문 서비스를 돌려줍니다.
   *
   * @return 주문 서비스
   */
  public OrderService orders() {
    return orders;
  }

  /**
   * 입고 서비스를 돌려줍니다.
   *
   * @return 입고 서비스
   */
  public StockInService stockIns() {
    return stockIns;
  }

  /**
   * 판매 이력 서비스를 돌려줍니다.
   *
   * @return 판매 이력 서비스
   */
  public SalesService sales() {
    return sales;
  }

  /**
   * 대시보드 지표 서비스를 돌려줍니다.
   *
   * @return 대시보드 지표 서비스
   */
  public AnalyticsService analytics() {
    return analytics;
  }

  /**
   * 재고 예측 서비스를 돌려줍니다.
   *
   * @return 재고 예측 서비스
   */
  public ForecastService forecast() {
    return forecast;
  }

  /**
   * 고객 등급 서비스를 돌려줍니다.
   *
   * @return 고객 등급 서비스
   */
  public SegmentService segments() {
    return segments;
  }

  /**
   * 주문 시뮬레이터를 돌려줍니다.
   *
   * @return 주문 시뮬레이터
   */
  public SimulatorService simulator() {
    return simulator;
  }

  /**
   * 로그인 서비스를 돌려줍니다.
   *
   * @return 로그인 서비스
   */
  public AuthService auth() {
    return auth;
  }

  /**
   * 이벤트 버스를 돌려줍니다.
   *
   * @return 이벤트 버스
   */
  public EventBus events() {
    return events;
  }

  /**
   * 시계를 돌려줍니다.
   *
   * @return 시계
   */
  public Clock clock() {
    return clock;
  }
}
