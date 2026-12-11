package market.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import market.TestDb;
import market.db.ConnectionProvider;
import market.domain.Admin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 관리자 DAO 테스트. 시각 열은 Clock 값으로 들어가야 합니다. */
@Tag("db")
class JdbcAdminDaoTest {
  private static final LocalDateTime FIXED = LocalDateTime.of(2026, 1, 2, 3, 4, 5);

  private ConnectionProvider provider;
  private JdbcAdminDao dao;

  @BeforeEach
  void setUp() {
    provider = TestDb.fresh();
    dao = new JdbcAdminDao(() -> FIXED);
  }

  @Test
  void insertAndFind() throws SQLException {
    byte[] hash = {1, 2, 3};
    byte[] salt = {9, 8};
    try (Connection c = provider.get()) {
      int id = dao.insert(c, "boss", hash, salt);
      assertTrue(id > 0);
      Admin a = dao.findByUsername(c, "boss").orElseThrow();
      assertEquals(id, a.id());
      assertArrayEquals(hash, a.passwordHash());
      assertArrayEquals(salt, a.salt());
    }
  }

  @Test
  void findMissingIsEmpty() throws SQLException {
    try (Connection c = provider.get()) {
      assertTrue(dao.findByUsername(c, "nobody").isEmpty());
      assertEquals(0, dao.count(c));
    }
  }

  @Test
  void updatePassword() throws SQLException {
    try (Connection c = provider.get()) {
      int id = dao.insert(c, "boss", new byte[] {1}, new byte[] {2});
      assertTrue(dao.updatePassword(c, id, new byte[] {7, 7}, new byte[] {8}));
      Admin a = dao.findByUsername(c, "boss").orElseThrow();
      assertArrayEquals(new byte[] {7, 7}, a.passwordHash());
      assertArrayEquals(new byte[] {8}, a.salt());
      assertFalse(dao.updatePassword(c, id + 100, new byte[] {1}, new byte[] {1}));
    }
  }

  @Test
  void createdAtComesFromClock() throws SQLException {
    try (Connection c = provider.get()) {
      dao.insert(c, "boss", new byte[] {1}, new byte[] {2});
      try (PreparedStatement ps =
          c.prepareStatement("SELECT created_at FROM admins WHERE username = ?")) {
        ps.setString(1, "boss");
        try (ResultSet rs = ps.executeQuery()) {
          rs.next();
          assertEquals(FIXED, rs.getObject(1, LocalDateTime.class));
        }
      }
      assertEquals(1, dao.count(c));
    }
  }
}
