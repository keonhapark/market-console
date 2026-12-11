package market.testsupport;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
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
import market.domain.ProductStats;

/**
 * W2 테스트에서만 쓰는 최소 상품 DAO입니다. 실제 구현(JdbcProductDao)은 W1이 만들고, 그 전까지 W2 테스트가 필요한 메서드만 채웁니다. 검색은 조건을
 * 보지 않고 전부 ID순으로 돌려줍니다.
 */
public final class TestProductDao implements ProductDao {
  private static final String SELECT =
      "SELECT p.id, p.name, p.description, p.price, p.stock, p.category_id, c.name AS"
          + " category_name, p.safety_stock, p.lead_time_days FROM products p LEFT JOIN categories"
          + " c ON c.id = p.category_id";

  @Override
  public int insert(Connection c, ProductDraft d) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "INSERT INTO products(name, description, price, stock, category_id, safety_stock,"
                + " lead_time_days) VALUES (?, ?, ?, ?, ?, ?, ?)",
            Statement.RETURN_GENERATED_KEYS)) {
      ps.setString(1, d.name());
      ps.setString(2, d.description());
      ps.setBigDecimal(3, d.price());
      ps.setInt(4, d.stock());
      if (d.categoryId() == null) {
        ps.setNull(5, Types.INTEGER);
      } else {
        ps.setInt(5, d.categoryId());
      }
      ps.setInt(6, d.safetyStock());
      ps.setInt(7, d.leadTimeDays());
      ps.executeUpdate();
      try (ResultSet rs = ps.getGeneratedKeys()) {
        rs.next();
        return rs.getInt(1);
      }
    }
  }

  @Override
  public boolean updatePriceAndStock(Connection c, int id, BigDecimal price, int stock) {
    throw new UnsupportedOperationException("W2 테스트에서 쓰지 않습니다");
  }

  @Override
  public boolean updateDetails(Connection c, int id, String name, String description)
      throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement("UPDATE products SET name = ?, description = ? WHERE id = ?")) {
      ps.setString(1, name);
      ps.setString(2, description);
      ps.setInt(3, id);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public boolean update(Connection c, int id, ProductDraft d) {
    throw new UnsupportedOperationException("W2 테스트에서 쓰지 않습니다");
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
    List<Product> out = new ArrayList<>();
    try (PreparedStatement ps = c.prepareStatement(SELECT + " ORDER BY p.id");
        ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        out.add(map(rs));
      }
    }
    return out;
  }

  @Override
  public Map<Integer, Integer> lockStocks(Connection c, List<Integer> sortedIds)
      throws SQLException {
    if (sortedIds.isEmpty()) {
      return Map.of();
    }
    String marks = String.join(", ", Collections.nCopies(sortedIds.size(), "?"));
    Map<Integer, Integer> out = new LinkedHashMap<>();
    try (PreparedStatement ps =
        c.prepareStatement(
            "SELECT id, stock FROM products WHERE id IN (" + marks + ") ORDER BY id FOR UPDATE")) {
      for (int i = 0; i < sortedIds.size(); i++) {
        ps.setInt(i + 1, sortedIds.get(i));
      }
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          out.put(rs.getInt(1), rs.getInt(2));
        }
      }
    }
    return out;
  }

  @Override
  public void addStock(Connection c, int id, int delta) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement("UPDATE products SET stock = stock + ? WHERE id = ?")) {
      ps.setInt(1, delta);
      ps.setInt(2, id);
      ps.executeUpdate();
    }
  }

  @Override
  public boolean isReferenced(Connection c, int id) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "SELECT EXISTS(SELECT 1 FROM order_items WHERE product_id = ?)"
                + " OR EXISTS(SELECT 1 FROM stock_ins WHERE product_id = ?)")) {
      ps.setInt(1, id);
      ps.setInt(2, id);
      try (ResultSet rs = ps.executeQuery()) {
        rs.next();
        return rs.getBoolean(1);
      }
    }
  }

  @Override
  public ProductStats stats(Connection c) {
    throw new UnsupportedOperationException("W2 테스트에서 쓰지 않습니다");
  }

  @Override
  public List<CategoryStats> statsByCategory(Connection c) {
    throw new UnsupportedOperationException("W2 테스트에서 쓰지 않습니다");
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
