package market.dao.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import market.dao.StockInDao;
import market.domain.StockIn;
import market.domain.StockInStatus;
import market.util.Clock;

/**
 * 입고 내역의 JDBC 구현입니다.
 *
 * <p>계약의 {@code insert}에는 등록 시각 인자가 없어서, created_at을 DB 기본값에 맡기지 않도록 생성자에서 받은 {@link Clock}으로 채웁니다.
 */
public final class JdbcStockInDao implements StockInDao {
  private static final String SELECT =
      "SELECT s.id, s.product_id, p.name AS product_name, s.quantity, s.status, s.expected_date,"
          + " s.received_at, s.memo, s.created_at FROM stock_ins s"
          + " JOIN products p ON p.id = s.product_id";

  private final Clock clock;

  /**
   * 입고 DAO를 만듭니다.
   *
   * @param clock created_at에 넣을 시각 공급자
   */
  public JdbcStockInDao(Clock clock) {
    this.clock = clock;
  }

  @Override
  public int insert(
      Connection c, int productId, int qty, StockInStatus s, LocalDate expected, String memo)
      throws SQLException {
    try (PreparedStatement ps =
        c.prepareStatement(
            "INSERT INTO stock_ins(product_id, quantity, status, expected_date, received_at, memo,"
                + " created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
            Statement.RETURN_GENERATED_KEYS)) {
      // DATETIME은 소수 초를 반올림하므로 초 단위로 잘라 넣습니다(23:59:59.7이 다음 날이 되지 않게).
      LocalDateTime now = clock.now().truncatedTo(ChronoUnit.SECONDS);
      ps.setInt(1, productId);
      ps.setInt(2, qty);
      ps.setString(3, s.name());
      if (expected == null) {
        ps.setNull(4, Types.DATE);
      } else {
        ps.setObject(4, expected);
      }
      // 바로 입고 완료로 넣는 경우에도 입고 시각이 비지 않게 합니다.
      if (s == StockInStatus.RECEIVED) {
        ps.setObject(5, now);
      } else {
        ps.setNull(5, Types.TIMESTAMP);
      }
      ps.setString(6, memo);
      ps.setObject(7, now);
      ps.executeUpdate();
      try (ResultSet rs = ps.getGeneratedKeys()) {
        if (!rs.next()) {
          throw new SQLException("생성된 키를 받지 못했습니다");
        }
        return rs.getInt(1);
      }
    }
  }

  @Override
  public boolean markReceived(Connection c, int id, LocalDateTime at) throws SQLException {
    // 상태 조건을 WHERE에 넣어, 두 요청이 동시에 확정해도 한쪽만 1행을 바꿉니다.
    try (PreparedStatement ps =
        c.prepareStatement(
            "UPDATE stock_ins SET status = 'RECEIVED', received_at = ? WHERE id = ? AND status ="
                + " 'PLANNED'")) {
      ps.setObject(1, at);
      ps.setInt(2, id);
      return ps.executeUpdate() == 1;
    }
  }

  @Override
  public Optional<StockIn> findById(Connection c, int id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE s.id = ?")) {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        return rs.next() ? Optional.of(map(rs)) : Optional.empty();
      }
    }
  }

  @Override
  public List<StockIn> findAll(Connection c, StockInStatus filterOrNull) throws SQLException {
    String where = filterOrNull == null ? "" : " WHERE s.status = ?";
    List<StockIn> out = new ArrayList<>();
    try (PreparedStatement ps =
        c.prepareStatement(SELECT + where + " ORDER BY s.created_at DESC, s.id DESC")) {
      if (filterOrNull != null) {
        ps.setString(1, filterOrNull.name());
      }
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          out.add(map(rs));
        }
      }
    }
    return out;
  }

  private static StockIn map(ResultSet rs) throws SQLException {
    return new StockIn(
        rs.getInt("id"),
        rs.getInt("product_id"),
        rs.getString("product_name"),
        rs.getInt("quantity"),
        StockInStatus.valueOf(rs.getString("status")),
        rs.getObject("expected_date", LocalDate.class),
        rs.getObject("received_at", LocalDateTime.class),
        rs.getString("memo"),
        rs.getObject("created_at", LocalDateTime.class));
  }
}
