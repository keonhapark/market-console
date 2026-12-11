package market.ui.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import market.domain.Customer;
import market.domain.CustomerDraft;
import market.domain.Order;
import market.domain.OrderLine;
import market.domain.OrderQuery;
import market.domain.OrderStatus;
import market.domain.Product;
import market.domain.ProductDraft;
import market.domain.ProductQuery;
import market.error.NotFoundException;
import market.service.CustomerService;
import market.service.OrderService;
import market.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 명령 팔레트 검색 로직 테스트. 서비스는 호출 횟수를 세는 가짜를 씁니다. */
class PaletteSearchTest {
  private static final LocalDateTime T = LocalDateTime.of(2026, 12, 11, 9, 0);

  /** 상품 검색만 흉내 내는 가짜 서비스입니다. */
  private static final class FakeProducts implements ProductService {
    int calls;
    final List<Product> data = new ArrayList<>();

    @Override
    public List<Product> searchByName(String keyword) {
      calls++;
      return data.stream().filter(p -> p.name().contains(keyword)).toList();
    }

    @Override
    public Product create(ProductDraft d) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Product updatePriceAndStock(int id, BigDecimal price, int stock) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Product updateDetails(int id, String name, String description) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Product updatePriceAndStock(int id, BigDecimal price, int expectedStock, int stock) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Product update(int id, ProductDraft d) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Product update(int id, int expectedStock, ProductDraft d) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void delete(int id) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Product get(int id) {
      calls++;
      throw new UnsupportedOperationException();
    }

    @Override
    public List<Product> search(ProductQuery q) {
      calls++;
      throw new UnsupportedOperationException();
    }
  }

  /** 고객 검색만 흉내 내는 가짜 서비스입니다. */
  private static final class FakeCustomers implements CustomerService {
    int calls;
    final List<Customer> data = new ArrayList<>();

    @Override
    public List<Customer> search(String keyword) {
      calls++;
      return data.stream()
          .filter(c -> c.name().contains(keyword) || c.email().contains(keyword))
          .toList();
    }

    @Override
    public Customer create(CustomerDraft d) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Customer update(int id, CustomerDraft d) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void delete(int id) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Customer get(int id) {
      calls++;
      throw new UnsupportedOperationException();
    }

    @Override
    public List<Customer> list() {
      calls++;
      throw new UnsupportedOperationException();
    }
  }

  /** 주문 조회만 흉내 내는 가짜 서비스입니다. */
  private static final class FakeOrders implements OrderService {
    int calls;
    final List<Order> data = new ArrayList<>();

    @Override
    public Order get(int id) {
      calls++;
      return data.stream()
          .filter(o -> o.id() == id)
          .findFirst()
          .orElseThrow(() -> new NotFoundException("주문", id));
    }

    @Override
    public Order place(int customerId, List<OrderLine> lines) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Order cancel(int orderId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Order changeStatus(int orderId, OrderStatus next) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<Order> search(OrderQuery q) {
      calls++;
      throw new UnsupportedOperationException();
    }
  }

  private CommandRegistry registry;
  private FakeProducts products;
  private FakeCustomers customers;
  private FakeOrders orders;
  private PaletteSearch search;

  private static Command cmd(String id, String title, String keywords) {
    return new Command(id, title, keywords, "icon", () -> {});
  }

  private static Product product(int id, String name) {
    return new Product(id, name, "", new BigDecimal("1000.00"), 5, null, null, 0, 3);
  }

  private static Order order(int id) {
    return new Order(id, 1, "김가상", T, OrderStatus.PAID, new BigDecimal("5000.00"), List.of());
  }

  @BeforeEach
  void setUp() {
    registry = new CommandRegistry();
    registry.add(cmd("go.dashboard", "이동: 대시보드", "dashboard home"));
    registry.add(cmd("sim.start", "시뮬레이터 시작", "simulator start"));
    registry.add(cmd("theme.toggle", "테마 전환", "theme dark light"));
    registry.add(cmd("product.new", "새 상품", "new product"));
    products = new FakeProducts();
    customers = new FakeCustomers();
    orders = new FakeOrders();
    search = new PaletteSearch(registry, products, customers, orders);
  }

  private static List<String> titles(List<PaletteItem> items) {
    return items.stream().map(PaletteItem::title).toList();
  }

  @Test
  void matchesCommandFuzzy() {
    assertTrue(titles(search.search("ㅅㅁㄹ")).contains("시뮬레이터 시작"));
    assertTrue(titles(search.search("simul")).contains("시뮬레이터 시작"));
  }

  @Test
  void ordersByHash() {
    orders.data.add(order(12));
    List<PaletteItem> items = search.search("#12");
    PaletteItem.OrderHit hit =
        items.stream()
            .filter(PaletteItem.OrderHit.class::isInstance)
            .map(PaletteItem.OrderHit.class::cast)
            .findFirst()
            .orElseThrow();
    assertEquals(12, hit.order().id());
  }

  @Test
  void shortQueryNoDb() {
    search.search("a");
    assertEquals(0, products.calls + customers.calls + orders.calls);
  }

  // ---- 표 밖의 경계 사례 ----

  @Test
  void commandsNeverTouchServices() {
    assertTrue(titles(search.commands("테마")).contains("테마 전환"));
    assertEquals(0, products.calls + customers.calls + orders.calls);
  }

  @Test
  void emptyQueryListsCommandsWithoutDb() {
    List<PaletteItem> items = search.search("   ");
    assertEquals(4, items.size());
    assertTrue(items.stream().allMatch(PaletteItem.CommandHit.class::isInstance));
    assertEquals(0, products.calls + customers.calls + orders.calls);
  }

  @Test
  void nullQueryIsEmptyQuery() {
    assertEquals(4, search.search(null).size());
  }

  @Test
  void missingOrderGivesNoOrderHit() {
    List<PaletteItem> items = search.search("#999");
    assertTrue(items.stream().noneMatch(PaletteItem.OrderHit.class::isInstance));
    assertEquals(1, orders.calls);
  }

  @Test
  void hugeOrderNumberIsNotLookedUp() {
    List<PaletteItem> items = search.search("#99999999999999");
    assertTrue(items.stream().noneMatch(PaletteItem.OrderHit.class::isInstance));
    assertEquals(0, orders.calls);
  }

  @Test
  void findsProductsAndCustomers() {
    products.data.add(product(1, "무선 키보드"));
    customers.data.add(new Customer(7, "김키보", "seed.c007@example.com", "", "", T));
    List<PaletteItem> items = search.search("키보");
    assertTrue(
        items.stream()
            .anyMatch(i -> i instanceof PaletteItem.ProductHit p && p.product().id() == 1));
    assertTrue(
        items.stream()
            .anyMatch(i -> i instanceof PaletteItem.CustomerHit c && c.customer().id() == 7));
  }

  @Test
  void findsCustomerByEmail() {
    customers.data.add(new Customer(7, "김가상", "seed.c007@example.com", "", "", T));
    assertTrue(titles(search.search("c007")).contains("김가상"));
  }

  @Test
  void resultsAreCappedAt20() {
    IntStream.rangeClosed(1, 30).forEach(i -> products.data.add(product(i, "상품" + i)));
    IntStream.rangeClosed(1, 30).forEach(i -> registry.add(cmd("c" + i, "상품 명령 " + i, "product")));
    assertTrue(search.search("상품").size() <= PaletteSearch.MAX_RESULTS);
    assertEquals(20, PaletteSearch.MAX_RESULTS);
  }

  @Test
  void dataStillShownWhenManyCommandsMatch() {
    products.data.add(product(1, "상품하나"));
    IntStream.rangeClosed(1, 30).forEach(i -> registry.add(cmd("c" + i, "상품 명령 " + i, "product")));
    assertTrue(search.search("상품").stream().anyMatch(PaletteItem.ProductHit.class::isInstance));
  }

  @Test
  void prefixMatchRanksFirst() {
    registry.add(cmd("x", "모든 테마 보기", "all"));
    List<PaletteItem> items = search.search("테마");
    assertEquals("테마 전환", items.get(0).title());
  }

  @Test
  void nonMatchingCommandExcluded() {
    assertTrue(titles(search.search("zzz")).stream().noneMatch(t -> t.startsWith("시뮬")));
  }

  @Test
  void groupsAreInFixedOrder() {
    products.data.add(product(1, "테마 머그컵"));
    List<PaletteItem> items = search.search("테마");
    int lastCommand = -1;
    int firstProduct = Integer.MAX_VALUE;
    for (int i = 0; i < items.size(); i++) {
      if (items.get(i) instanceof PaletteItem.CommandHit) {
        lastCommand = i;
      } else if (items.get(i) instanceof PaletteItem.ProductHit && i < firstProduct) {
        firstProduct = i;
      }
    }
    assertTrue(lastCommand < firstProduct);
  }
}
