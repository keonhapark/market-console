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
import market.dao.CustomerDao;
import market.domain.Customer;
import market.domain.CustomerDraft;
import market.util.Clock;

/** customers 테이블 JDBC 구현(A11). 호출자가 준 연결만 쓰고 열거나 닫거나 커밋하지 않습니다. */
public final class JdbcCustomerDao implements CustomerDao {
  private static final String COLUMNS = "id, name, email, phone, address, created_at";

  private final Clock clock;

  /**
   * DAO를 만듭니다.
   *
   * @param clock created_at에 넣을 시각 공급자(DB 기본값에 기대지 않습니다)
   */
  public JdbcCustomerDao(Clock clock) {
    this.clock = clock;
  }

  @Override
  public int insert(Connection c, CustomerDraft d) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "INSERT INTO customers(name, email, phone, address, created_at) VALUES (?, ?, ?, ?, ?)",
            Statement.RETURN_GENERATED_KEYS)) {
      ps.setString(1, d.name());
      ps.setString(2, d.email());
      ps.setString(3, d.phone());
      ps.setString(4, d.address());
      ps.setObject(5, clock.now().withNano(0));
      ps.executeUpdate();
      try (ResultSet keys = ps.getGeneratedKeys()) {
        if (!keys.next()) {
          throw new SQLException("생성된 고객 ID를 받지 못했습니다");
        }
        return keys.getInt(1);
      }
    }
  }

  @Override
  public boolean update(Connection c, int id, CustomerDraft d) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "UPDATE customers SET name = ?, email = ?, phone = ?, address = ? WHERE id = ?")) {
      ps.setString(1, d.name());
      ps.setString(2, d.email());
      ps.setString(3, d.phone());
      ps.setString(4, d.address());
      ps.setInt(5, id);
      // 값이 같아 바뀐 행이 0이어도 대상이 있으면 true여야 하므로 영향 행 대신 존재 여부를 봅니다.
      ps.executeUpdate();
    }
    return exists(c, id);
  }

  @Override
  public boolean delete(Connection c, int id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("DELETE FROM customers WHERE id = ?")) {
      ps.setInt(1, id);
      return ps.executeUpdate() > 0;
    }
  }

  @Override
  public Optional<Customer> findById(Connection c, int id) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement("SELECT " + COLUMNS + " FROM customers WHERE id = ?")) {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() ? Optional.of(map(rs)) : Optional.empty();
      }
    }
  }

  @Override
  public List<Customer> search(Connection c, String keyword, int limit) throws SQLException {
    // LIKE의 %, _, \ 는 글자 그대로 찾도록 이스케이프합니다.
    String pattern = "%" + escapeLike(keyword) + "%";
    try (PreparedStatement ps =
        c.prepareStatement(
            "SELECT "
                + COLUMNS
                + " FROM customers WHERE name LIKE ? OR email LIKE ? OR phone LIKE ?"
                + " ORDER BY id LIMIT ?")) {
      ps.setString(1, pattern);
      ps.setString(2, pattern);
      ps.setString(3, pattern);
      ps.setInt(4, limit);
      return list(ps);
    }
  }

  @Override
  public boolean hasOrders(Connection c, int id) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement("SELECT EXISTS(SELECT 1 FROM orders WHERE customer_id = ?)")) {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() && rs.getBoolean(1);
      }
    }
  }

  @Override
  public List<Customer> findAll(Connection c) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement("SELECT " + COLUMNS + " FROM customers ORDER BY id")) {
      return list(ps);
    }
  }

  private static boolean exists(Connection c, int id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM customers WHERE id = ?")) {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next();
      }
    }
  }

  private static List<Customer> list(PreparedStatement ps) throws SQLException {
    List<Customer> out = new ArrayList<>();
    try (ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        out.add(map(rs));
      }
    }
    return out;
  }

  private static Customer map(ResultSet rs) throws SQLException {
    return new Customer(
        rs.getInt("id"),
        rs.getString("name"),
        rs.getString("email"),
        rs.getString("phone"),
        rs.getString("address"),
        rs.getObject("created_at", LocalDateTime.class));
  }

  private static String escapeLike(String s) {
    return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
