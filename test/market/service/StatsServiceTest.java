package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import market.TestDb;
import market.dao.jdbc.JdbcCategoryDao;
import market.dao.jdbc.JdbcProductDao;
import market.db.Tx;
import market.domain.CategoryStats;
import market.domain.ProductDraft;
import market.domain.ProductStats;
import market.event.EventBus;
import market.service.impl.CategoryServiceImpl;
import market.service.impl.ProductServiceImpl;
import market.service.impl.StatsServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("db")
class StatsServiceTest {
  private StatsService stats;
  private ProductService products;
  private CategoryService categories;

  @BeforeEach
  void setUp() {
    Clock clock = () -> LocalDateTime.of(2026, 12, 11, 9, 0);
    Tx tx = new Tx(TestDb.fresh());
    EventBus bus = new EventBus();
    JdbcProductDao productDao = new JdbcProductDao(clock);
    JdbcCategoryDao categoryDao = new JdbcCategoryDao(clock);
    stats = new StatsServiceImpl(tx, productDao);
    products = new ProductServiceImpl(tx, productDao, categoryDao, bus);
    categories = new CategoryServiceImpl(tx, categoryDao, bus);
  }

  private void add(String price, int stock, Integer categoryId) {
    products.create(new ProductDraft("상품", null, new BigDecimal(price), stock, categoryId, 10, 3));
  }

  // ---- 입력 사례 표 ----

  @Test
  void computesStats() {
    add("1000", 1, null);
    add("2000", 2, null);
    add("3000", 3, null);
    ProductStats s = stats.productStats();
    assertEquals(3, s.productCount());
    assertEquals(new BigDecimal("2000.00"), s.averagePrice());
    assertEquals(6, s.totalStock());
    assertEquals(new BigDecimal("14000.00"), s.inventoryValue());
  }

  @Test
  void emptyDbGivesZeroes() {
    ProductStats s = stats.productStats();
    assertEquals(0, s.productCount());
    assertEquals(new BigDecimal("0.00"), s.averagePrice());
    assertEquals(0, s.totalStock());
    assertEquals(new BigDecimal("0.00"), s.inventoryValue());
    assertTrue(stats.categoryStats().isEmpty());
  }

  // ---- 표에 없는 경계 사례 ----

  @Test
  void averageRoundsHalfUp() {
    add("0.01", 0, null);
    add("0.02", 0, null);
    // (0.01 + 0.02) / 2 = 0.015 → 0.02
    assertEquals(new BigDecimal("0.02"), stats.productStats().averagePrice());
  }

  @Test
  void largeInventoryValueDoesNotOverflow() {
    add("99999999.99", 1_000_000, null);
    add("99999999.99", 1_000_000, null);
    ProductStats s = stats.productStats();
    assertEquals(2_000_000L, s.totalStock());
    assertEquals(new BigDecimal("199999999980000.00"), s.inventoryValue());
  }

  @Test
  void groupsByCategoryWithUncategorized() {
    int kitchen = categories.create("주방").id();
    int office = categories.create("문구").id();
    categories.create("빈 카테고리");
    add("1000", 10, kitchen); // 10000
    add("500", 4, kitchen); // 2000
    add("300", 5, office); // 1500
    add("100", 30, null); // 3000
    List<CategoryStats> list = stats.categoryStats();
    assertEquals(
        List.of(
            new CategoryStats("주방", 2, 14, new BigDecimal("12000.00")),
            new CategoryStats("미분류", 1, 30, new BigDecimal("3000.00")),
            new CategoryStats("문구", 1, 5, new BigDecimal("1500.00"))),
        list);
  }
}
