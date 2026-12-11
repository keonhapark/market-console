package market.dao.jdbc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import market.dao.ProductDao;
import market.domain.CategoryStats;
import market.domain.Product;
import market.domain.ProductDraft;
import market.domain.ProductQuery;
import market.domain.ProductSort;
import market.domain.ProductStats;
import market.util.Clock;

/** ProductDao의 MySQL 구현입니다. 모든 SQL은 PreparedStatement이고, 정렬 열은 ProductSort에서만 고릅니다. */
public final class JdbcProductDao implements ProductDao {
  /** 카테고리 없는 상품을 묶는 이름입니다. */
  public static final String UNCATEGORIZED = "미분류";

  /** 목록·단건 조회에 함께 쓰는 SELECT 절입니다. 카테고리 이름을 LEFT JOIN으로 붙입니다. */
  private static final String SELECT =
      "SELECT p.id, p.name, p.description, p.price, p.stock, p.category_id,"
          + " c.name AS category_name, p.safety_stock, p.lead_time_days"
          + " FROM products p LEFT JOIN categories c ON c.id = p.category_id";

  /** LIKE 검색의 이스케이프 문자. 역슬래시는 sql_mode(NO_BACKSLASH_ESCAPES)에 따라 뜻이 달라져 쓰지 않습니다. */
  private static final char LIKE_ESCAPE = '!';

  private final Clock clock;

  /**
   * DAO를 만듭니다.
   *
   * @param clock created_at·updated_at에 넣을 시각 공급자
   */
  public JdbcProductDao(Clock clock) {
    this.clock = clock;
  }

  @Override
  public int insert(Connection c, ProductDraft d) throws SQLException {
    String sql =
        "INSERT INTO products(name, description, price, stock, category_id, safety_stock,"
            + " lead_time_days, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
      LocalDateTime now = clock.now();
      int i = bindDraft(ps, d, 1);
      ps.setObject(i++, now);
      ps.setObject(i, now);
      ps.executeUpdate();
      try (ResultSet keys = ps.getGeneratedKeys()) {
        if (!keys.next()) {
          throw new SQLException("상품 ID를 받지 못했습니다");
        }
        return keys.getInt(1);
      }
    }
  }

  @Override
  public boolean updatePriceAndStock(Connection c, int id, BigDecimal price, int stock)
      throws SQLException {
    String sql = "UPDATE products SET price = ?, stock = ?, updated_at = ? WHERE id = ?";
    try (PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setBigDecimal(1, price);
      ps.setInt(2, stock);
      ps.setObject(3, clock.now());
      ps.setInt(4, id);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public boolean updatePriceAndStock(
      Connection c, int id, BigDecimal price, int expectedStock, int newStock) throws SQLException {
    // 읽었던 재고와 같을 때만 바꿔서, 그사이 주문·입고로 바뀐 재고를 덮어쓰지 않습니다.
    String sql =
        "UPDATE products SET price = ?, stock = ?, updated_at = ? WHERE id = ? AND stock = ?";
    try (PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setBigDecimal(1, price);
      ps.setInt(2, newStock);
      ps.setObject(3, clock.now());
      ps.setInt(4, id);
      ps.setInt(5, expectedStock);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public boolean updateDetails(Connection c, int id, String name, String description)
      throws SQLException {
    String sql = "UPDATE products SET name = ?, description = ?, updated_at = ? WHERE id = ?";
    try (PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setString(1, name);
      ps.setString(2, description);
      ps.setObject(3, clock.now());
      ps.setInt(4, id);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public boolean update(Connection c, int id, ProductDraft d) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(updateSql(false))) {
      int i = bindDraft(ps, d, 1);
      ps.setObject(i++, clock.now());
      ps.setInt(i, id);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public boolean update(Connection c, int id, int expectedStock, ProductDraft d)
      throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(updateSql(true))) {
      int i = bindDraft(ps, d, 1);
      ps.setObject(i++, clock.now());
      ps.setInt(i++, id);
      ps.setInt(i, expectedStock);
      return ps.executeUpdate() == 1;
    }
  }

  private static String updateSql(boolean checkStock) {
    return "UPDATE products SET name = ?, description = ?, price = ?, stock = ?, category_id = ?,"
        + " safety_stock = ?, lead_time_days = ?, updated_at = ? WHERE id = ?"
        + (checkStock ? " AND stock = ?" : "");
  }

  @Override
  public boolean delete(Connection c, int id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("DELETE FROM products WHERE id = ?")) {
      ps.setInt(1, id);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public Optional<Product> findById(Connection c, int id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE p.id = ?")) {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() ? Optional.of(map(rs)) : Optional.empty();
      }
    }
  }

  @Override
  public List<Product> search(Connection c, ProductQuery q) throws SQLException {
    StringBuilder sql = new StringBuilder(SELECT);
    List<Object> args = new ArrayList<>();
    List<String> where = conditions(q, args);
    if (!where.isEmpty()) {
      sql.append(" WHERE ").append(String.join(" AND ", where));
    }
    ProductSort sort = q.sort() == null ? ProductSort.ID : q.sort();
    String dir = q.ascending() ? "ASC" : "DESC";
    // 정렬 열은 enum 화이트리스트에서만 오고, 같은 값이면 ID 오름차순으로 순서를 고정합니다.
    sql.append(" ORDER BY ").append(sortColumn(sort)).append(' ').append(dir);
    if (sort != ProductSort.ID) {
      sql.append(", p.id ASC");
    }
    try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
      for (int i = 0; i < args.size(); i++) {
        ps.setObject(i + 1, args.get(i));
      }
      try (ResultSet rs = ps.executeQuery()) {
        List<Product> list = new ArrayList<>();
        while (rs.next()) {
          list.add(map(rs));
        }
        return list;
      }
    }
  }

  /** 조건이 있는 것만 WHERE 조각으로 만들고, 값은 모두 args에 담아 자리표시자로 넘깁니다. */
  private static List<String> conditions(ProductQuery q, List<Object> args) {
    List<String> where = new ArrayList<>();
    if (q.nameLike() != null && !q.nameLike().isEmpty()) {
      where.add("p.name LIKE ? ESCAPE '" + LIKE_ESCAPE + "'");
      args.add("%" + escapeLike(q.nameLike()) + "%");
    }
    if (q.minPrice() != null && q.maxPrice() != null) {
      where.add("p.price BETWEEN ? AND ?");
      args.add(q.minPrice());
      args.add(q.maxPrice());
    } else if (q.minPrice() != null) {
      where.add("p.price >= ?");
      args.add(q.minPrice());
    } else if (q.maxPrice() != null) {
      where.add("p.price <= ?");
      args.add(q.maxPrice());
    }
    if (q.maxStock() != null) {
      where.add("p.stock <= ?");
      args.add(q.maxStock());
    }
    if (q.belowSafetyStock()) {
      where.add("p.stock < p.safety_stock");
    }
    if (q.categoryId() != null) {
      where.add("p.category_id = ?");
      args.add(q.categoryId());
    }
    return where;
  }

  /** 정렬 enum을 SQL 열 이름으로 바꿉니다. 이 매핑 밖의 문자열은 SQL에 들어가지 않습니다. */
  private static String sortColumn(ProductSort sort) {
    return switch (sort) {
      case ID -> "p.id";
      case NAME -> "p.name";
      case PRICE -> "p.price";
      case STOCK -> "p.stock";
    };
  }

  /** LIKE 패턴의 특수 문자(%, _)와 이스케이프 문자 자신을 글자 그대로 찾도록 바꿉니다. */
  static String escapeLike(String s) {
    StringBuilder b = new StringBuilder(s.length() + 8);
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      if (ch == '%' || ch == '_' || ch == LIKE_ESCAPE) {
        b.append(LIKE_ESCAPE);
      }
      b.append(ch);
    }
    return b.toString();
  }

  @Override
  public Map<Integer, Integer> lockStocks(Connection c, List<Integer> sortedIds)
      throws SQLException {
    if (sortedIds.isEmpty()) {
      return Map.of();
    }
    // 교착을 막으려고 호출자가 준 순서와 상관없이 ID 오름차순으로 잠급니다.
    List<Integer> ids = new ArrayList<>(sortedIds);
    Collections.sort(ids);
    String marks = String.join(", ", Collections.nCopies(ids.size(), "?"));
    String sql =
        "SELECT id, stock FROM products WHERE id IN (" + marks + ") ORDER BY id FOR UPDATE";
    try (PreparedStatement ps = c.prepareStatement(sql)) {
      for (int i = 0; i < ids.size(); i++) {
        ps.setInt(i + 1, ids.get(i));
      }
      try (ResultSet rs = ps.executeQuery()) {
        Map<Integer, Integer> stocks = new LinkedHashMap<>();
        while (rs.next()) {
          stocks.put(rs.getInt(1), rs.getInt(2));
        }
        return stocks;
      }
    }
  }

  @Override
  public void addStock(Connection c, int id, int delta) throws SQLException {
    String sql = "UPDATE products SET stock = stock + ?, updated_at = ? WHERE id = ?";
    try (PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setInt(1, delta);
      ps.setObject(2, clock.now());
      ps.setInt(3, id);
      if (ps.executeUpdate() != 1) {
        // 호출자가 lockStocks로 잠근 뒤 부르므로 여기까지 오면 버그입니다. 조용히 넘기지 않고 트랜잭션을 롤백시킵니다.
        throw new SQLException("재고를 바꿀 상품이 없습니다: " + id);
      }
    }
  }

  @Override
  public boolean isReferenced(Connection c, int id) throws SQLException {
    String sql =
        "SELECT EXISTS(SELECT 1 FROM order_items WHERE product_id = ?)"
            + " OR EXISTS(SELECT 1 FROM stock_ins WHERE product_id = ?)";
    try (PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setInt(1, id);
      ps.setInt(2, id);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() && rs.getBoolean(1);
      }
    }
  }

  @Override
  public ProductStats stats(Connection c) throws SQLException {
    // 상품이 없으면 AVG·SUM이 NULL이라 COALESCE로 0을 채웁니다.
    String sql =
        "SELECT COUNT(*), COALESCE(AVG(price), 0), COALESCE(SUM(stock), 0),"
            + " COALESCE(SUM(price * stock), 0) FROM products";
    try (PreparedStatement ps = c.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      if (!rs.next()) {
        throw new SQLException("상품 통계 결과가 없습니다");
      }
      return new ProductStats(
          rs.getInt(1), money(rs.getBigDecimal(2)), rs.getLong(3), money(rs.getBigDecimal(4)));
    }
  }

  @Override
  public List<CategoryStats> statsByCategory(Connection c) throws SQLException {
    // 상품이 있는 카테고리만 나옵니다. 카테고리가 없는 상품은 '미분류' 한 줄로 묶고, 재고 금액이 큰 순서로 돌려줍니다.
    String sql =
        "SELECT COALESCE(c.name, ?) AS category_name, COUNT(*) AS product_count,"
            + " COALESCE(SUM(p.stock), 0) AS total_stock,"
            + " COALESCE(SUM(p.price * p.stock), 0) AS inventory_value"
            + " FROM products p LEFT JOIN categories c ON c.id = p.category_id"
            + " GROUP BY c.id, c.name"
            + " ORDER BY inventory_value DESC, category_name ASC";
    try (PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setString(1, UNCATEGORIZED);
      try (ResultSet rs = ps.executeQuery()) {
        List<CategoryStats> list = new ArrayList<>();
        while (rs.next()) {
          list.add(
              new CategoryStats(
                  rs.getString(1), rs.getInt(2), rs.getLong(3), money(rs.getBigDecimal(4))));
        }
        return list;
      }
    }
  }

  /** 금액을 소수점 둘째 자리에서 HALF_UP으로 반올림합니다. */
  private static BigDecimal money(BigDecimal v) {
    return v.setScale(2, RoundingMode.HALF_UP);
  }

  /** 입력값 7개를 name부터 순서대로 묶고 다음 자리 번호를 돌려줍니다. */
  private static int bindDraft(PreparedStatement ps, ProductDraft d, int start)
      throws SQLException {
    int i = start;
    ps.setString(i++, d.name());
    ps.setString(i++, d.description());
    ps.setBigDecimal(i++, d.price());
    ps.setInt(i++, d.stock());
    if (d.categoryId() == null) {
      ps.setNull(i++, Types.INTEGER);
    } else {
      ps.setInt(i++, d.categoryId());
    }
    ps.setInt(i++, d.safetyStock());
    ps.setInt(i++, d.leadTimeDays());
    return i;
  }

  private static Product map(ResultSet rs) throws SQLException {
    int categoryId = rs.getInt("category_id");
    Integer category = rs.wasNull() ? null : categoryId;
    return new Product(
        rs.getInt("id"),
        rs.getString("name"),
        rs.getString("description"),
        rs.getBigDecimal("price"),
        rs.getInt("stock"),
        category,
        rs.getString("category_name"),
        rs.getInt("safety_stock"),
        rs.getInt("lead_time_days"));
  }
}
