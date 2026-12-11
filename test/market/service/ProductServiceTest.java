package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import market.TestDb;
import market.dao.jdbc.JdbcCategoryDao;
import market.dao.jdbc.JdbcProductDao;
import market.db.ConnectionProvider;
import market.db.Tx;
import market.domain.Product;
import market.domain.ProductDraft;
import market.domain.ProductQuery;
import market.domain.ProductSort;
import market.error.ConflictException;
import market.error.NotFoundException;
import market.error.ValidationException;
import market.event.EventBus;
import market.event.ProductsChanged;
import market.service.impl.CategoryServiceImpl;
import market.service.impl.ProductServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("db")
class ProductServiceTest {
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 30);

  private ConnectionProvider provider;
  private EventBus bus;
  private ProductService service;
  private CategoryService categories;
  private final AtomicInteger productEvents = new AtomicInteger();

  @BeforeEach
  void setUp() {
    provider = TestDb.fresh();
    bus = new EventBus();
    bus.subscribe(ProductsChanged.class, e -> productEvents.incrementAndGet());
    Clock clock = () -> NOW;
    Tx tx = new Tx(provider);
    JdbcCategoryDao categoryDao = new JdbcCategoryDao(clock);
    service = new ProductServiceImpl(tx, new JdbcProductDao(clock), categoryDao, bus);
    categories = new CategoryServiceImpl(tx, categoryDao, bus);
  }

  static ProductDraft draft(String name, String price, int stock) {
    return new ProductDraft(name, "설명", new BigDecimal(price), stock, null, 10, 3);
  }

  private static List<String> names(List<Product> list) {
    return list.stream().map(Product::name).toList();
  }

  private static ProductQuery query(
      BigDecimal min, BigDecimal max, Integer maxStock, boolean belowSafety) {
    return new ProductQuery(null, min, max, maxStock, belowSafety, null, ProductSort.ID, true);
  }

  /** 주문 상세 한 줄을 SQL로 직접 넣어 상품을 "참조 중"으로 만듭니다. */
  private void insertOrderItem(int productId) throws SQLException {
    try (Connection c = provider.get()) {
      try (PreparedStatement ps =
          c.prepareStatement(
              "INSERT INTO customers(name, email, created_at) VALUES ('가상 고객', 'v@example.com',"
                  + " ?)")) {
        ps.setTimestamp(1, Timestamp.valueOf(NOW));
        ps.executeUpdate();
      }
      try (PreparedStatement ps =
          c.prepareStatement(
              "INSERT INTO orders(customer_id, ordered_at, status, total_amount)"
                  + " VALUES (LAST_INSERT_ID(), ?, 'PAID', 1000)")) {
        ps.setTimestamp(1, Timestamp.valueOf(NOW));
        ps.executeUpdate();
      }
      try (PreparedStatement ps =
          c.prepareStatement(
              "INSERT INTO order_items(order_id, product_id, quantity, unit_price)"
                  + " VALUES (LAST_INSERT_ID(), ?, 1, 1000)")) {
        ps.setInt(1, productId);
        ps.executeUpdate();
      }
    }
  }

  private void setStockDirectly(int id, int stock) throws SQLException {
    try (Connection c = provider.get();
        PreparedStatement ps = c.prepareStatement("UPDATE products SET stock = ? WHERE id = ?")) {
      ps.setInt(1, stock);
      ps.setInt(2, id);
      ps.executeUpdate();
    }
  }

  // ---- 입력 사례 표 ----

  @Test
  void createValid() {
    Product p = service.create(draft("텀블러", "24500", 10));
    assertTrue(p.id() > 0);
    assertEquals("텀블러", p.name());
    assertEquals(new BigDecimal("24500.00"), p.price());
    assertEquals(10, p.stock());
    assertEquals(1, productEvents.get());
  }

  @Test
  void createRejectsBlankName() {
    ValidationException e =
        assertThrows(ValidationException.class, () -> service.create(draft("  ", "1000", 1)));
    assertEquals("name", e.field());
    assertEquals(0, productEvents.get());
  }

  @Test
  void createRejectsNegativePrice() {
    ValidationException e =
        assertThrows(ValidationException.class, () -> service.create(draft("펜", "-1", 1)));
    assertEquals("price", e.field());
  }

  @Test
  void createRejectsUnknownCategory() {
    ProductDraft d = new ProductDraft("펜", null, new BigDecimal("1000"), 1, 999, 10, 3);
    ValidationException e = assertThrows(ValidationException.class, () -> service.create(d));
    assertEquals("categoryId", e.field());
  }

  @Test
  void updateMissingId() {
    assertThrows(NotFoundException.class, () -> service.update(999, draft("펜", "1000", 1)));
    assertThrows(
        NotFoundException.class, () -> service.updatePriceAndStock(999, BigDecimal.TEN, 1));
    assertThrows(
        NotFoundException.class, () -> service.updatePriceAndStock(999, BigDecimal.TEN, 0, 1));
    assertThrows(NotFoundException.class, () -> service.updateDetails(999, "펜", null));
    assertEquals(0, productEvents.get());
  }

  @Test
  void updateDetailsChangesNameAndDescription() {
    Product p = service.create(draft("텀블러", "24500", 10));
    service.updateDetails(p.id(), "보온 텀블러", "500ml 스테인리스");
    Product got = service.get(p.id());
    assertEquals("보온 텀블러", got.name());
    assertEquals("500ml 스테인리스", got.description());
    assertEquals(new BigDecimal("24500.00"), got.price());
    assertEquals(10, got.stock());
    assertEquals(2, productEvents.get());
  }

  @Test
  void deleteReferencedIsConflict() throws SQLException {
    Product p = service.create(draft("텀블러", "24500", 10));
    insertOrderItem(p.id());
    ConflictException e = assertThrows(ConflictException.class, () -> service.delete(p.id()));
    assertTrue(e.getMessage().contains("주문"), e.getMessage());
    assertEquals(p.id(), service.get(p.id()).id());
  }

  @Test
  void deleteMissingId() {
    assertThrows(NotFoundException.class, () -> service.delete(999));
  }

  @Test
  void searchByNameLike() {
    service.create(draft("텀블러", "24500", 10));
    service.create(draft("머그컵", "9000", 5));
    assertEquals(List.of("텀블러"), names(service.searchByName("텀")));
  }

  @Test
  void sortByPriceDesc() {
    service.create(draft("가", "2000", 1));
    service.create(draft("나", "3000", 1));
    service.create(draft("다", "1000", 1));
    List<Product> list =
        service.search(
            new ProductQuery(null, null, null, null, false, null, ProductSort.PRICE, false));
    assertEquals(List.of("나", "가", "다"), names(list));
  }

  @Test
  void priceRange() {
    service.create(draft("싼것", "9999.99", 1));
    service.create(draft("하한", "10000", 1));
    service.create(draft("중간", "20000", 1));
    service.create(draft("상한", "30000", 1));
    service.create(draft("비싼것", "30000.01", 1));
    List<Product> list =
        service.search(query(new BigDecimal("10000"), new BigDecimal("30000"), null, false));
    assertEquals(List.of("하한", "중간", "상한"), names(list));
  }

  @Test
  void priceRangeInverted() {
    ValidationException e =
        assertThrows(
            ValidationException.class,
            () ->
                service.search(
                    query(new BigDecimal("30000"), new BigDecimal("10000"), null, false)));
    assertEquals("minPrice", e.field());
  }

  @Test
  void lowStockByThreshold() {
    service.create(draft("넷", "1000", 4));
    service.create(draft("다섯", "1000", 5));
    service.create(draft("여섯", "1000", 6));
    assertEquals(List.of("넷", "다섯"), names(service.search(query(null, null, 5, false))));
  }

  @Test
  void belowSafetyStock() {
    service.create(new ProductDraft("부족", null, BigDecimal.ONE, 9, null, 10, 3));
    service.create(new ProductDraft("같음", null, BigDecimal.ONE, 10, null, 10, 3));
    service.create(new ProductDraft("넉넉", null, BigDecimal.ONE, 50, null, 10, 3));
    assertEquals(List.of("부족"), names(service.search(query(null, null, null, true))));
  }

  @Test
  void nameLikeEscapesWildcards() {
    service.create(draft("50% 할인 머그", "1000", 1));
    service.create(draft("500ml 텀블러", "1000", 1));
    service.create(draft("a_b 컵", "1000", 1));
    service.create(draft("axb 컵", "1000", 1));
    service.create(draft("역슬래시\\컵", "1000", 1));
    service.create(draft("느낌표!컵", "1000", 1));
    assertEquals(List.of("50% 할인 머그"), names(service.searchByName("50%")));
    assertEquals(List.of("a_b 컵"), names(service.searchByName("a_b")));
    assertEquals(List.of("역슬래시\\컵"), names(service.searchByName("\\")));
    assertEquals(List.of("느낌표!컵"), names(service.searchByName("!")));
  }

  // ---- 표에 없는 경계 사례 ----

  @Test
  void emptyDbGivesEmptyList() {
    assertTrue(service.search(ProductQuery.all()).isEmpty());
    assertTrue(service.searchByName("텀").isEmpty());
    assertTrue(service.searchByName(null).isEmpty());
  }

  @Test
  void getMissingIdIsNotFound() {
    NotFoundException e = assertThrows(NotFoundException.class, () -> service.get(999));
    assertTrue(e.getMessage().contains("찾을 수 없습니다"), e.getMessage());
  }

  @Test
  void deleteRemovesProductAndPublishes() {
    Product p = service.create(draft("텀블러", "24500", 10));
    service.delete(p.id());
    assertThrows(NotFoundException.class, () -> service.get(p.id()));
    assertEquals(2, productEvents.get());
  }

  @Test
  void updatePriceAndStockWithExpectedStock() {
    Product p = service.create(draft("텀블러", "24500", 10));
    Product u = service.updatePriceAndStock(p.id(), new BigDecimal("19900"), 10, 7);
    assertEquals(new BigDecimal("19900.00"), u.price());
    assertEquals(7, u.stock());
  }

  /** 읽은 뒤 다른 곳(시뮬레이터 등)에서 재고가 바뀌었으면 덮어쓰지 않고 ConflictException입니다. */
  @Test
  void updatePriceAndStockConflictsWhenStockChanged() throws SQLException {
    Product p = service.create(draft("텀블러", "24500", 10));
    setStockDirectly(p.id(), 8);
    ConflictException e =
        assertThrows(
            ConflictException.class,
            () -> service.updatePriceAndStock(p.id(), new BigDecimal("19900"), 10, 20));
    assertTrue(e.getMessage().contains("재고가 바뀌었습니다"), e.getMessage());
    Product got = service.get(p.id());
    assertEquals(8, got.stock());
    assertEquals(new BigDecimal("24500.00"), got.price());
  }

  @Test
  void updateWithExpectedStockConflictsWhenStockChanged() throws SQLException {
    Product p = service.create(draft("텀블러", "24500", 10));
    setStockDirectly(p.id(), 3);
    assertThrows(
        ConflictException.class, () -> service.update(p.id(), 10, draft("새 이름", "1000", 50)));
    assertEquals("텀블러", service.get(p.id()).name());
    Product u = service.update(p.id(), 3, draft("새 이름", "1000", 50));
    assertEquals("새 이름", u.name());
    assertEquals(50, u.stock());
  }

  @Test
  void updateWithoutExpectedOverwritesCurrentStock() throws SQLException {
    Product p = service.create(draft("텀블러", "24500", 10));
    setStockDirectly(p.id(), 4);
    Product u = service.updatePriceAndStock(p.id(), new BigDecimal("1000"), 12);
    assertEquals(12, u.stock());
  }

  @Test
  void createRejectsOutOfRangeNumbers() {
    assertEquals(
        "price",
        assertThrows(ValidationException.class, () -> service.create(draft("펜", "100000000", 1)))
            .field());
    assertEquals(
        "price",
        assertThrows(ValidationException.class, () -> service.create(draft("펜", "1.234", 1)))
            .field());
    assertEquals(
        "stock",
        assertThrows(ValidationException.class, () -> service.create(draft("펜", "1", -1))).field());
    assertEquals(
        "stock",
        assertThrows(ValidationException.class, () -> service.create(draft("펜", "1", 1_000_001)))
            .field());
    ProductDraft noPrice = new ProductDraft("펜", null, null, 1, null, 10, 3);
    assertEquals(
        "price", assertThrows(ValidationException.class, () -> service.create(noPrice)).field());
    ProductDraft badSafety = new ProductDraft("펜", null, BigDecimal.ONE, 1, null, -1, 3);
    assertEquals(
        "safetyStock",
        assertThrows(ValidationException.class, () -> service.create(badSafety)).field());
    ProductDraft badLead = new ProductDraft("펜", null, BigDecimal.ONE, 1, null, 10, -1);
    assertEquals(
        "leadTimeDays",
        assertThrows(ValidationException.class, () -> service.create(badLead)).field());
    assertEquals(
        "name",
        assertThrows(
                ValidationException.class, () -> service.create(draft("가".repeat(101), "1", 1)))
            .field());
    assertEquals(0, productEvents.get());
  }

  @Test
  void createTrimsTextAndStoresBlankDescriptionAsNull() {
    ProductDraft d = new ProductDraft("  텀블러  ", "   ", new BigDecimal("1000"), 1, null, 10, 3);
    Product p = service.create(d);
    assertEquals("텀블러", p.name());
    assertNull(p.description());
  }

  @Test
  void searchRejectsNegativeFilters() {
    assertEquals(
        "minPrice",
        assertThrows(
                ValidationException.class,
                () -> service.search(query(new BigDecimal("-1"), null, null, false)))
            .field());
    assertEquals(
        "maxStock",
        assertThrows(ValidationException.class, () -> service.search(query(null, null, -1, false)))
            .field());
  }

  @Test
  void searchWithOnlyMinOrMaxPrice() {
    service.create(draft("가", "1000", 1));
    service.create(draft("나", "5000", 1));
    assertEquals(
        List.of("나"), names(service.search(query(new BigDecimal("2000"), null, null, false))));
    assertEquals(
        List.of("가"), names(service.search(query(null, new BigDecimal("2000"), null, false))));
  }

  @Test
  void productListCarriesCategoryName() {
    int catId = categories.create("주방").id();
    service.create(new ProductDraft("텀블러", null, BigDecimal.TEN, 1, catId, 10, 3));
    service.create(draft("미분류 상품", "1000", 1));
    List<Product> list = service.search(ProductQuery.all());
    assertEquals("주방", list.get(0).categoryName());
    assertEquals(catId, list.get(0).categoryId());
    assertNull(list.get(1).categoryName());
    assertNull(list.get(1).categoryId());
  }

  @Test
  void sortTiesBreakById() {
    Product a = service.create(draft("같은값1", "1000", 1));
    Product b = service.create(draft("같은값2", "1000", 1));
    List<Product> desc =
        service.search(
            new ProductQuery(null, null, null, null, false, null, ProductSort.PRICE, false));
    assertEquals(List.of(a.id(), b.id()), desc.stream().map(Product::id).toList());
  }

  @Test
  void createStoresClockTime() throws SQLException {
    Product p = service.create(draft("텀블러", "24500", 10));
    try (Connection c = provider.get();
        PreparedStatement ps =
            c.prepareStatement("SELECT created_at, updated_at FROM products WHERE id = ?")) {
      ps.setInt(1, p.id());
      try (ResultSet rs = ps.executeQuery()) {
        assertTrue(rs.next());
        // JVM 시간대와 상관없이 DB에 적힌 벽시계 값을 그대로 비교합니다.
        assertEquals(NOW, rs.getObject(1, LocalDateTime.class));
        assertEquals(NOW, rs.getObject(2, LocalDateTime.class));
      }
    }
  }

  @Test
  void deleteReferencedByStockInIsConflict() throws SQLException {
    Product p = service.create(draft("텀블러", "24500", 10));
    try (Connection c = provider.get();
        PreparedStatement ps =
            c.prepareStatement(
                "INSERT INTO stock_ins(product_id, quantity, status, created_at)"
                    + " VALUES (?, 5, 'PLANNED', ?)")) {
      ps.setInt(1, p.id());
      ps.setTimestamp(2, Timestamp.valueOf(NOW));
      ps.executeUpdate();
    }
    assertThrows(ConflictException.class, () -> service.delete(p.id()));
    assertFalse(service.search(ProductQuery.all()).isEmpty());
  }

  /** 같은 재고를 읽은 두 사용자가 동시에 고치면 하나만 성공하고 나머지는 ConflictException입니다. */
  @Test
  void concurrentUpdatesWithSameExpectedStockOneWins() throws Exception {
    Product p = service.create(draft("텀블러", "24500", 10));
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<String>> results = new ArrayList<>();
      for (int stock : new int[] {20, 30}) {
        Callable<String> job =
            () -> {
              start.await();
              try {
                service.updatePriceAndStock(p.id(), new BigDecimal("1000"), 10, stock);
                return "ok";
              } catch (ConflictException e) {
                return "conflict";
              }
            };
        results.add(pool.submit(job));
      }
      start.countDown();
      List<String> outcomes = new ArrayList<>();
      for (Future<String> f : results) {
        outcomes.add(f.get(10, TimeUnit.SECONDS));
      }
      assertEquals(1, outcomes.stream().filter("ok"::equals).count(), outcomes.toString());
      assertEquals(1, outcomes.stream().filter("conflict"::equals).count(), outcomes.toString());
      int finalStock = service.get(p.id()).stock();
      assertTrue(finalStock == 20 || finalStock == 30, "재고 " + finalStock);
    } finally {
      pool.shutdownNow();
    }
  }

  /** 여러 조건을 함께 걸어도 자리표시자와 값의 순서가 맞아야 합니다. */
  @Test
  void combinedFiltersBindInOrder() {
    int kitchen = categories.create("주방").id();
    service.create(new ProductDraft("텀블러 소", null, new BigDecimal("15000"), 3, kitchen, 10, 3));
    service.create(new ProductDraft("텀블러 대", null, new BigDecimal("25000"), 8, kitchen, 10, 3));
    service.create(new ProductDraft("텀블러 비쌈", null, new BigDecimal("40000"), 3, kitchen, 10, 3));
    service.create(new ProductDraft("텀블러 미분류", null, new BigDecimal("15000"), 3, null, 10, 3));
    service.create(new ProductDraft("머그컵", null, new BigDecimal("15000"), 3, kitchen, 10, 3));
    List<Product> list =
        service.search(
            new ProductQuery(
                "텀블러",
                new BigDecimal("10000"),
                new BigDecimal("30000"),
                5,
                true,
                kitchen,
                ProductSort.ID,
                true));
    assertEquals(List.of("텀블러 소"), names(list));
  }

  @Test
  void sortByNameStockAndPriceAsc() {
    service.create(draft("나", "3000", 1));
    service.create(draft("다", "1000", 3));
    service.create(draft("가", "2000", 2));
    assertEquals(List.of("가", "나", "다"), names(sorted(ProductSort.NAME, true)));
    assertEquals(List.of("다", "가", "나"), names(sorted(ProductSort.STOCK, false)));
    assertEquals(List.of("다", "가", "나"), names(sorted(ProductSort.PRICE, true)));
  }

  private List<Product> sorted(ProductSort sort, boolean asc) {
    return service.search(new ProductQuery(null, null, null, null, false, null, sort, asc));
  }

  @Test
  void updateWithoutExpectedChangesAllFields() {
    int kitchen = categories.create("주방").id();
    Product p = service.create(draft("텀블러", "24500", 10));
    Product u =
        service.update(
            p.id(), new ProductDraft("보온병", "새 설명", new BigDecimal("30000"), 4, kitchen, 5, 7));
    assertEquals(
        new Product(p.id(), "보온병", "새 설명", new BigDecimal("30000.00"), 4, kitchen, "주방", 5, 7), u);
    ProductDraft bad = new ProductDraft("보온병", null, BigDecimal.ONE, 1, 999, 10, 3);
    assertEquals(
        "categoryId",
        assertThrows(ValidationException.class, () -> service.update(p.id(), bad)).field());
    assertEquals(
        "categoryId",
        assertThrows(ValidationException.class, () -> service.update(p.id(), 4, bad)).field());
  }

  @Test
  void updateDetailsRejectsBlankName() {
    Product p = service.create(draft("텀블러", "24500", 10));
    assertEquals(
        "name",
        assertThrows(ValidationException.class, () -> service.updateDetails(p.id(), "  ", "x"))
            .field());
    assertEquals("텀블러", service.get(p.id()).name());
    assertEquals(1, productEvents.get());
  }
}
