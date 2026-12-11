package market.testsupport;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import market.dao.CustomerDao;
import market.domain.Customer;
import market.domain.CustomerDraft;

/** W2 테스트에서만 쓰는 최소 고객 DAO입니다. 실제 구현(JdbcCustomerDao)은 W3가 만듭니다. */
public final class TestCustomerDao implements CustomerDao {
  private static final String SELECT =
      "SELECT id, name, email, phone, address, created_at FROM customers";

  @Override
  public int insert(Connection c, CustomerDraft d) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "INSERT INTO customers(name, email, phone, address) VALUES (?, ?, ?, ?)",
            Statement.RETURN_GENERATED_KEYS)) {
      ps.setString(1, d.name());
      ps.setString(2, d.email());
      ps.setString(3, d.phone());
      ps.setString(4, d.address());
      ps.executeUpdate();
      try (ResultSet rs = ps.getGeneratedKeys()) {
        rs.next();
        return rs.getInt(1);
      }
    }
  }

  @Override
  public boolean update(Connection c, int id, CustomerDraft d) {
    throw new UnsupportedOperationException("W2 테스트에서 쓰지 않습니다");
  }

  @Override
  public boolean delete(Connection c, int id) {
    throw new UnsupportedOperationException("W2 테스트에서 쓰지 않습니다");
  }

  @Override
  public Optional<Customer> findById(Connection c, int id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE id = ?")) {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() ? Optional.of(map(rs)) : Optional.empty();
      }
    }
  }

  @Override
  public List<Customer> search(Connection c, String keyword, int limit) {
    throw new UnsupportedOperationException("W2 테스트에서 쓰지 않습니다");
  }

  @Override
  public boolean hasOrders(Connection c, int id) {
    throw new UnsupportedOperationException("W2 테스트에서 쓰지 않습니다");
  }

  @Override
  public List<Customer> findAll(Connection c) throws SQLException {
    List<Customer> out = new ArrayList<>();
    try (PreparedStatement ps = c.prepareStatement(SELECT + " ORDER BY id");
        ResultSet rs = ps.executeQuery()) {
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
        rs.getTimestamp("created_at").toLocalDateTime());
  }
}
