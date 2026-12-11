package market.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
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
 * 예측 테스트용 최소 ProductDao입니다. W1의 JdbcProductDao가 병합되기 전이라 search(전체 목록, id 오름차순)만 구현합니다. 다른 조건은 이
 * 테스트에서 쓰지 않으므로 무시합니다.
 */
final class ProductSearchOnlyDao implements ProductDao {
  @Override
  public List<Product> search(Connection c, ProductQuery q) throws SQLException {
    List<Product> out = new ArrayList<>();
    try (PreparedStatement ps =
            c.prepareStatement(
                "SELECT id, name, description, price, stock, category_id, safety_stock,"
                    + " lead_time_days FROM products ORDER BY id");
        ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        out.add(
            new Product(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getBigDecimal("price"),
                rs.getInt("stock"),
                (Integer) rs.getObject("category_id"),
                null,
                rs.getInt("safety_stock"),
                rs.getInt("lead_time_days")));
      }
    }
    return out;
  }

  @Override
  public int insert(Connection c, ProductDraft d) {
    throw new UnsupportedOperationException();
  }

  @Override
  public boolean updatePriceAndStock(Connection c, int id, BigDecimal price, int stock) {
    throw new UnsupportedOperationException();
  }

  @Override
  public boolean updateDetails(Connection c, int id, String name, String description) {
    throw new UnsupportedOperationException();
  }

  @Override
  public boolean update(Connection c, int id, ProductDraft d) {
    throw new UnsupportedOperationException();
  }

  @Override
  public boolean delete(Connection c, int id) {
    throw new UnsupportedOperationException();
  }

  @Override
  public Optional<Product> findById(Connection c, int id) {
    throw new UnsupportedOperationException();
  }

  @Override
  public Map<Integer, Integer> lockStocks(Connection c, List<Integer> sortedIds) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void addStock(Connection c, int id, int delta) {
    throw new UnsupportedOperationException();
  }

  @Override
  public boolean isReferenced(Connection c, int id) {
    throw new UnsupportedOperationException();
  }

  @Override
  public ProductStats stats(Connection c) {
    throw new UnsupportedOperationException();
  }

  @Override
  public List<CategoryStats> statsByCategory(Connection c) {
    throw new UnsupportedOperationException();
  }
}
