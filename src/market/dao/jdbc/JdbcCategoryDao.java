package market.dao.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import market.dao.CategoryDao;
import market.domain.Category;
import market.util.Clock;

/** CategoryDao의 MySQL 구현입니다. 목록에는 소속 상품 수를 함께 셉니다. */
public final class JdbcCategoryDao implements CategoryDao {
  private static final String SELECT =
      "SELECT c.id, c.name, COUNT(p.id) AS product_count, c.created_at"
          + " FROM categories c LEFT JOIN products p ON p.category_id = c.id";

  private static final String GROUP = " GROUP BY c.id, c.name, c.created_at";

  private final Clock clock;

  /**
   * DAO를 만듭니다.
   *
   * @param clock created_at에 넣을 시각 공급자
   */
  public JdbcCategoryDao(Clock clock) {
    this.clock = clock;
  }

  @Override
  public int insert(Connection c, String name) throws SQLException {
    String sql = "INSERT INTO categories(name, created_at) VALUES (?, ?)";
    try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
      ps.setString(1, name);
      ps.setObject(2, clock.now());
      ps.executeUpdate();
      try (ResultSet keys = ps.getGeneratedKeys()) {
        if (!keys.next()) {
          throw new SQLException("카테고리 ID를 받지 못했습니다");
        }
        return keys.getInt(1);
      }
    }
  }

  @Override
  public boolean rename(Connection c, int id, String name) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("UPDATE categories SET name = ? WHERE id = ?")) {
      ps.setString(1, name);
      ps.setInt(2, id);
      // Connector/J 기본값(useAffectedRows=false)은 바뀐 행이 아니라 일치한 행을 세므로, 같은 이름으로 바꿔도 1입니다.
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public boolean delete(Connection c, int id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("DELETE FROM categories WHERE id = ?")) {
      ps.setInt(1, id);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public List<Category> findAll(Connection c) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(SELECT + GROUP + " ORDER BY c.name, c.id");
        ResultSet rs = ps.executeQuery()) {
      List<Category> list = new ArrayList<>();
      while (rs.next()) {
        list.add(map(rs));
      }
      return list;
    }
  }

  @Override
  public Optional<Category> findById(Connection c, int id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE c.id = ?" + GROUP)) {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() ? Optional.of(map(rs)) : Optional.empty();
      }
    }
  }

  private static Category map(ResultSet rs) throws SQLException {
    return new Category(
        rs.getInt("id"),
        rs.getString("name"),
        rs.getInt("product_count"),
        rs.getObject("created_at", LocalDateTime.class));
  }
}
