package market.dao.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import market.dao.AdminDao;
import market.domain.Admin;
import market.util.Clock;

/** admins 테이블의 JDBC 구현입니다. 연결은 호출자가 주고 이 클래스는 닫거나 커밋하지 않습니다. */
public final class JdbcAdminDao implements AdminDao {
  private final Clock clock;

  /**
   * DAO를 만듭니다. created_at은 DB 기본값 대신 이 시계 값으로 넣습니다.
   *
   * @param clock 시계
   */
  public JdbcAdminDao(Clock clock) {
    this.clock = clock;
  }

  @Override
  public Optional<Admin> findByUsername(Connection c, String u) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "SELECT id, username, password_hash, salt FROM admins WHERE username = ?")) {
      ps.setString(1, u);
      try (ResultSet rs = ps.executeQuery()) {
        if (!rs.next()) {
          return Optional.empty();
        }
        return Optional.of(
            new Admin(rs.getInt(1), rs.getString(2), rs.getBytes(3), rs.getBytes(4)));
      }
    }
  }

  @Override
  public int insert(Connection c, String u, byte[] hash, byte[] salt) throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "INSERT INTO admins(username, password_hash, salt, created_at) VALUES (?, ?, ?, ?)",
            Statement.RETURN_GENERATED_KEYS)) {
      ps.setString(1, u);
      ps.setBytes(2, hash);
      ps.setBytes(3, salt);
      ps.setObject(4, clock.now());
      ps.executeUpdate();
      try (ResultSet keys = ps.getGeneratedKeys()) {
        if (!keys.next()) {
          throw new SQLException("admins INSERT에서 생성된 키를 받지 못했습니다");
        }
        return keys.getInt(1);
      }
    }
  }

  @Override
  public boolean updatePassword(Connection c, int id, byte[] hash, byte[] salt)
      throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement("UPDATE admins SET password_hash = ?, salt = ? WHERE id = ?")) {
      ps.setBytes(1, hash);
      ps.setBytes(2, salt);
      ps.setInt(3, id);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public int count(Connection c) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM admins");
        ResultSet rs = ps.executeQuery()) {
      if (!rs.next()) {
        throw new SQLException("COUNT(*) 결과가 없습니다");
      }
      return rs.getInt(1);
    }
  }
}
