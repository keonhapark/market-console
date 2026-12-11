package market.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import market.dao.CategoryDao;
import market.dao.ProductDao;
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
import market.service.ProductService;
import market.util.Inputs;

/** 상품 관리 서비스 구현입니다. 입력을 검증한 뒤 Tx 안에서 DAO만 부르고, 쓰기에 성공하면 ProductsChanged를 발행합니다. */
public final class ProductServiceImpl implements ProductService {
  /** 사용자가 읽은 재고가 그사이 바뀌었을 때의 메시지입니다. */
  public static final String STOCK_CHANGED = "다른 곳에서 재고가 바뀌었습니다. 새로 고친 뒤 다시 시도해 주세요";

  private static final String ENTITY = "상품";
  private static final int NAME_MAX = 100;
  private static final int DESCRIPTION_MAX = 2000;
  private static final int LEAD_TIME_MAX = 365;

  /** MySQL 외래키 위반(참조하는 부모 행 없음) 오류 코드입니다. */
  private static final int ER_NO_REFERENCED_ROW = 1452;

  private final Tx tx;
  private final ProductDao products;
  private final CategoryDao categories;
  private final EventBus bus;

  /**
   * 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param products 상품 DAO
   * @param categories 카테고리 DAO(카테고리 존재 확인용)
   * @param bus 이벤트 버스
   */
  public ProductServiceImpl(Tx tx, ProductDao products, CategoryDao categories, EventBus bus) {
    this.tx = tx;
    this.products = products;
    this.categories = categories;
    this.bus = bus;
  }

  @Override
  public Product create(ProductDraft d) {
    ProductDraft v = validate(d);
    Product p =
        tx.write(c -> {
          requireCategory(c, v.categoryId());
          int id = translateMissingCategory(() -> products.insert(c, v));
          return load(c, id);
        });
    bus.publish(new ProductsChanged());
    return p;
  }

  @Override
  public Product updatePriceAndStock(int id, BigDecimal price, int stock) {
    BigDecimal p = checkPrice(price);
    checkCount("stock", "재고", stock, Inputs.MAX_QUANTITY);
    Product result =
        tx.write(c -> {
          // 현재 재고 행을 잠근 뒤 덮어씁니다. 사용자가 읽은 값과 비교하려면 expectedStock 판을 씁니다.
          lockExisting(c, id);
          products.updatePriceAndStock(c, id, p, stock);
          return load(c, id);
        });
    bus.publish(new ProductsChanged());
    return result;
  }

  @Override
  public Product updatePriceAndStock(int id, BigDecimal price, int expectedStock, int stock) {
    BigDecimal p = checkPrice(price);
    checkCount("stock", "재고", stock, Inputs.MAX_QUANTITY);
    Product result =
        tx.write(c -> {
          boolean changed = products.updatePriceAndStock(c, id, p, expectedStock, stock);
          requireApplied(c, id, changed);
          return load(c, id);
        });
    bus.publish(new ProductsChanged());
    return result;
  }

  @Override
  public Product updateDetails(int id, String name, String description) {
    String n = requireName(name);
    String desc = optionalDescription(description);
    Product result =
        tx.write(c -> {
          if (!products.updateDetails(c, id, n, desc)) {
            throw new NotFoundException(ENTITY, id);
          }
          return load(c, id);
        });
    bus.publish(new ProductsChanged());
    return result;
  }

  @Override
  public Product update(int id, ProductDraft d) {
    ProductDraft v = validate(d);
    Product result =
        tx.write(c -> {
          lockExisting(c, id);
          requireCategory(c, v.categoryId());
          translateMissingCategory(() -> products.update(c, id, v) ? 1 : 0);
          return load(c, id);
        });
    bus.publish(new ProductsChanged());
    return result;
  }

  @Override
  public Product update(int id, int expectedStock, ProductDraft d) {
    ProductDraft v = validate(d);
    Product result =
        tx.write(c -> {
          requireCategory(c, v.categoryId());
          boolean changed =
              translateMissingCategory(() -> products.update(c, id, expectedStock, v) ? 1 : 0) == 1;
          requireApplied(c, id, changed);
          return load(c, id);
        });
    bus.publish(new ProductsChanged());
    return result;
  }

  @Override
  public void delete(int id) {
    tx.write(c -> {
      // 행을 먼저 잠가, 확인과 삭제 사이에 주문·입고가 이 상품을 참조하지 못하게 합니다.
      lockExisting(c, id);
      if (products.isReferenced(c, id)) {
        throw new ConflictException("주문 또는 입고 내역에 쓰인 상품은 삭제할 수 없습니다. 판매를 멈추려면 재고를 0으로 바꿔 주세요");
      }
      products.delete(c, id);
      return null;
    });
    bus.publish(new ProductsChanged());
  }

  @Override
  public Product get(int id) {
    return tx.read(c -> load(c, id));
  }

  @Override
  public List<Product> searchByName(String keyword) {
    return search(new ProductQuery(keyword, null, null, null, false, null, ProductSort.ID, true));
  }

  @Override
  public List<Product> search(ProductQuery q) {
    ProductQuery v = validate(q);
    return tx.read(c -> products.search(c, v));
  }

  // ---- 검증 ----

  /** 메시지에는 한글 이름을, field에는 화면이 쓰는 키를 담습니다. */
  private static String requireName(String raw) {
    try {
      return Inputs.requireText("상품명", raw, NAME_MAX);
    } catch (ValidationException e) {
      throw new ValidationException("name", e.getMessage(), e);
    }
  }

  private static String optionalDescription(String raw) {
    try {
      return Inputs.optionalText("설명", raw, DESCRIPTION_MAX);
    } catch (ValidationException e) {
      throw new ValidationException("description", e.getMessage(), e);
    }
  }

  /** 입력값을 검사하고 문자열을 다듬은 새 Draft를 돌려줍니다. */
  private static ProductDraft validate(ProductDraft d) {
    if (d == null) {
      throw new ValidationException("name", "상품 정보를 입력해 주세요");
    }
    String name = requireName(d.name());
    String description = optionalDescription(d.description());
    BigDecimal price = checkPrice(d.price());
    checkCount("stock", "재고", d.stock(), Inputs.MAX_QUANTITY);
    checkCount("safetyStock", "안전재고", d.safetyStock(), Inputs.MAX_QUANTITY);
    checkCount("leadTimeDays", "입고 소요일", d.leadTimeDays(), LEAD_TIME_MAX);
    if (d.categoryId() != null && d.categoryId() <= 0) {
      throw new ValidationException("categoryId", "카테고리를 다시 선택해 주세요");
    }
    return new ProductDraft(
        name, description, price, d.stock(), d.categoryId(), d.safetyStock(), d.leadTimeDays());
  }

  /** 가격이 DECIMAL(10,2)에 들어가는지 DB에 보내기 전에 확인하고 scale 2로 맞춥니다. */
  private static BigDecimal checkPrice(BigDecimal price) {
    if (price == null) {
      throw new ValidationException("price", "가격을 입력해 주세요");
    }
    if (price.signum() < 0) {
      throw new ValidationException("price", "가격은 0 이상이어야 합니다");
    }
    if (price.stripTrailingZeros().scale() > 2) {
      throw new ValidationException("price", "가격은 소수점 둘째 자리까지 입력할 수 있습니다");
    }
    if (price.compareTo(Inputs.MAX_MONEY) > 0) {
      throw new ValidationException("price", "가격은 99,999,999.99 이하로 입력해 주세요");
    }
    return price.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static void checkCount(String field, String label, int value, int max) {
    if (value < 0 || value > max) {
      throw new ValidationException(
          field, String.format("%s은(는) 0 이상 %,d 이하로 입력해 주세요", label, max));
    }
  }

  /** 검색 조건을 검사하고 검색어를 다듬은 새 조건을 돌려줍니다. */
  private static ProductQuery validate(ProductQuery q) {
    ProductQuery src = q == null ? ProductQuery.all() : q;
    String name = Inputs.optionalText("검색어", src.nameLike(), NAME_MAX);
    checkPriceRange(src.minPrice(), src.maxPrice());
    if (src.maxStock() != null && src.maxStock() < 0) {
      throw new ValidationException("maxStock", "재고 기준은 0 이상이어야 합니다");
    }
    return new ProductQuery(
        name,
        src.minPrice(),
        src.maxPrice(),
        src.maxStock(),
        src.belowSafetyStock(),
        src.categoryId(),
        src.sort() == null ? ProductSort.ID : src.sort(),
        src.ascending());
  }

  /** 가격 범위가 음수이거나 뒤집혀 있으면 입력 오류입니다(A03). */
  private static void checkPriceRange(BigDecimal min, BigDecimal max) {
    if (min != null && min.signum() < 0) {
      throw new ValidationException("minPrice", "최저가는 0 이상이어야 합니다");
    }
    if (max != null && max.signum() < 0) {
      throw new ValidationException("maxPrice", "최고가는 0 이상이어야 합니다");
    }
    if (min != null && max != null && min.compareTo(max) > 0) {
      throw new ValidationException("minPrice", "최저가가 최고가보다 큽니다");
    }
  }

  // ---- Tx 안에서 쓰는 도우미 (DAO만 부릅니다) ----

  private Product load(Connection c, int id) throws SQLException {
    return products.findById(c, id).orElseThrow(() -> new NotFoundException(ENTITY, id));
  }

  /** 상품 행을 FOR UPDATE로 잠급니다. 없으면 NotFoundException입니다. */
  private void lockExisting(Connection c, int id) throws SQLException {
    Map<Integer, Integer> locked = products.lockStocks(c, List.of(id));
    if (!locked.containsKey(id)) {
      throw new NotFoundException(ENTITY, id);
    }
  }

  /** 조건부 UPDATE가 0행이면 상품이 없는지(NotFound), 재고가 바뀌었는지(Conflict) 가려 냅니다. */
  private void requireApplied(Connection c, int id, boolean changed) throws SQLException {
    if (!changed) {
      products.findById(c, id).orElseThrow(() -> new NotFoundException(ENTITY, id));
      throw new ConflictException(STOCK_CHANGED);
    }
  }

  private void requireCategory(Connection c, Integer categoryId) throws SQLException {
    if (categoryId != null && categories.findById(c, categoryId).isEmpty()) {
      throw new ValidationException("categoryId", "선택한 카테고리가 없습니다. 목록을 새로 고친 뒤 다시 골라 주세요");
    }
  }

  /** 확인과 쓰기 사이에 카테고리가 지워져 외래키 오류가 나면 입력 오류로 바꿉니다. */
  private static int translateMissingCategory(IntSql work) throws SQLException {
    try {
      return work.run();
    } catch (SQLException e) {
      if (e.getErrorCode() == ER_NO_REFERENCED_ROW) {
        throw new ValidationException("categoryId", "선택한 카테고리가 없습니다. 목록을 새로 고친 뒤 다시 골라 주세요", e);
      }
      throw e;
    }
  }

  /** int를 돌려주는 SQL 작업입니다. */
  @FunctionalInterface
  private interface IntSql {
    int run() throws SQLException;
  }
}
