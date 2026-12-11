package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import market.TestDb;
import market.dao.jdbc.JdbcCategoryDao;
import market.dao.jdbc.JdbcProductDao;
import market.db.Tx;
import market.domain.Category;
import market.domain.Product;
import market.domain.ProductDraft;
import market.domain.ProductQuery;
import market.domain.ProductSort;
import market.error.ConflictException;
import market.error.NotFoundException;
import market.error.ValidationException;
import market.event.CategoriesChanged;
import market.event.EventBus;
import market.service.impl.CategoryServiceImpl;
import market.service.impl.ProductServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("db")
class CategoryServiceTest {
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 9, 0);

  private CategoryService service;
  private ProductService products;
  private final AtomicInteger events = new AtomicInteger();

  @BeforeEach
  void setUp() {
    EventBus bus = new EventBus();
    bus.subscribe(CategoriesChanged.class, e -> events.incrementAndGet());
    Clock clock = () -> NOW;
    Tx tx = new Tx(TestDb.fresh());
    JdbcCategoryDao categoryDao = new JdbcCategoryDao(clock);
    service = new CategoryServiceImpl(tx, categoryDao, bus);
    products = new ProductServiceImpl(tx, new JdbcProductDao(clock), categoryDao, bus);
  }

  private Product addProduct(String name, Integer categoryId) {
    return products.create(
        new ProductDraft(name, null, new BigDecimal("1000"), 1, categoryId, 10, 3));
  }

  // ---- 입력 사례 표 ----

  @Test
  void createDuplicate() {
    service.create("주방");
    ValidationException e = assertThrows(ValidationException.class, () -> service.create("주방"));
    assertEquals("name", e.field());
    // utf8mb4_0900_ai_ci라 대소문자만 다른 이름도 같은 이름으로 봅니다.
    service.create("Kitchen");
    assertEquals(
        "name", assertThrows(ValidationException.class, () -> service.create("kitchen")).field());
    assertEquals(2, service.list().size());
  }

  @Test
  void deleteCategoryWithProducts() {
    Category c = service.create("주방");
    addProduct("텀블러", c.id());
    ConflictException e = assertThrows(ConflictException.class, () -> service.delete(c.id()));
    assertTrue(e.getMessage().contains("상품"), e.getMessage());
    assertEquals(1, service.list().size());
  }

  @Test
  void filterByCategory() {
    Category kitchen = service.create("주방");
    Category office = service.create("문구");
    addProduct("텀블러", kitchen.id());
    addProduct("볼펜", office.id());
    addProduct("머그컵", kitchen.id());
    addProduct("미분류", null);
    List<Product> list =
        products.search(
            new ProductQuery(null, null, null, null, false, kitchen.id(), ProductSort.ID, true));
    assertEquals(List.of("텀블러", "머그컵"), list.stream().map(Product::name).toList());
  }

  // ---- 표에 없는 경계 사례 ----

  @Test
  void createAndListWithProductCount() {
    Category kitchen = service.create("  주방  ");
    assertEquals("주방", kitchen.name());
    assertEquals(0, kitchen.productCount());
    assertEquals(NOW, kitchen.createdAt());
    service.create("가전");
    addProduct("텀블러", kitchen.id());
    addProduct("머그컵", kitchen.id());
    List<Category> list = service.list();
    assertEquals(List.of("가전", "주방"), list.stream().map(Category::name).toList());
    assertEquals(0, list.get(0).productCount());
    assertEquals(2, list.get(1).productCount());
    assertEquals(2, events.get());
  }

  @Test
  void emptyDbGivesEmptyList() {
    assertTrue(service.list().isEmpty());
  }

  @Test
  void createRejectsBlankAndTooLong() {
    assertEquals(
        "name", assertThrows(ValidationException.class, () -> service.create(" ")).field());
    assertEquals(
        "name", assertThrows(ValidationException.class, () -> service.create(null)).field());
    assertEquals(
        "name",
        assertThrows(ValidationException.class, () -> service.create("가".repeat(51))).field());
    assertEquals(0, events.get());
  }

  @Test
  void renameChangesNameAndRejectsDuplicate() {
    Category a = service.create("주방");
    service.create("문구");
    assertEquals("주방용품", service.rename(a.id(), "주방용품").name());
    assertEquals(
        "name",
        assertThrows(ValidationException.class, () -> service.rename(a.id(), "문구")).field());
    // 자기 이름의 대소문자만 바꾸는 것은 허용합니다.
    Category b = service.create("office");
    assertEquals("Office", service.rename(b.id(), "Office").name());
  }

  @Test
  void renameAndDeleteMissingId() {
    assertThrows(NotFoundException.class, () -> service.rename(999, "없음"));
    assertThrows(NotFoundException.class, () -> service.delete(999));
    assertEquals(0, events.get());
  }

  @Test
  void deleteEmptyCategory() {
    Category c = service.create("주방");
    service.delete(c.id());
    assertTrue(service.list().isEmpty());
    assertEquals(2, events.get());
  }
}
