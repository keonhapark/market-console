package market.db;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.List;
import market.error.DataAccessException;

/**
 * 가상 데이터(seed.sql)를 불러옵니다. 주문이 하나도 없을 때만 넣어서, 사용자가 쌓은 데이터를 덮어쓰지 않습니다.
 *
 * <p>모든 작업은 한 트랜잭션입니다. 중간에 실패하면 아무것도 남지 않습니다.
 */
public final class SeedLoader {
  private static final String SCRIPT = "/seed.sql";

  private final ConnectionProvider provider;

  /**
   * 불러오기를 만듭니다.
   *
   * @param provider 앱 DB 연결 공급자
   */
  public SeedLoader(ConnectionProvider provider) {
    this.provider = provider;
  }

  /**
   * 주문이 0건이면 가상 데이터를 넣습니다. 기존 상품은 남기고 그 뒤에 이어 붙입니다.
   *
   * @return 실제로 넣었으면 true
   */
  public boolean seedIfEmpty() {
    return inTransaction(c -> {
      if (count(c, "SELECT COUNT(*) FROM orders") > 0) {
        return false;
      }
      runScript(c);
      return true;
    });
  }

  /** 주문·주문 상세·입고·고객과 가상 상품·카테고리를 지우고 가상 데이터를 다시 넣습니다. 사용자가 직접 넣은 상품과 그 상품이 쓰는 카테고리는 남깁니다. */
  public void reseed() {
    inTransaction(c -> {
      try (Statement s = c.createStatement()) {
        s.executeUpdate("DELETE FROM order_items");
        s.executeUpdate("DELETE FROM orders");
        s.executeUpdate("DELETE FROM stock_ins");
        s.executeUpdate("DELETE FROM customers");
      }
      List<String> names = SeedCatalog.ITEMS.stream().map(SeedCatalog.Item::name).toList();
      deleteByName(c, "DELETE FROM products WHERE name IN (%s)", names);
      deleteByName(
          c,
          "DELETE FROM categories WHERE name IN (%s) AND id NOT IN"
              + " (SELECT category_id FROM products WHERE category_id IS NOT NULL)",
          SeedCatalog.CATEGORIES);
      runScript(c);
      return null;
    });
  }

  private static void deleteByName(Connection c, String template, List<String> names)
      throws SQLException {
    String marks = String.join(", ", Collections.nCopies(names.size(), "?"));
    try (PreparedStatement ps = c.prepareStatement(String.format(template, marks))) {
      for (int i = 0; i < names.size(); i++) {
        ps.setString(i + 1, names.get(i));
      }
      ps.executeUpdate();
    }
  }

  private static void runScript(Connection c) throws SQLException {
    try (Statement s = c.createStatement()) {
      for (String sql : SchemaInitializer.statements(loadScript())) {
        s.execute(sql);
      }
    }
  }

  private static int count(Connection c, String sql) throws SQLException {
    try (Statement s = c.createStatement();
        ResultSet rs = s.executeQuery(sql)) {
      rs.next();
      return rs.getInt(1);
    }
  }

  /** Tx와 같은 커밋·롤백 규칙을 따르되, 앱 시작 전(AppContext 이전)에도 쓸 수 있게 따로 둡니다. */
  private <T> T inTransaction(SqlWork<T> work) {
    try (Connection c = provider.get()) {
      c.setAutoCommit(false);
      try {
        T result = work.run(c);
        c.commit();
        return result;
      } catch (SQLException | RuntimeException e) {
        try {
          c.rollback();
        } catch (SQLException rollbackError) {
          e.addSuppressed(rollbackError);
        }
        throw e;
      }
    } catch (SQLException e) {
      throw DataAccessException.of(e);
    }
  }

  private static String loadScript() {
    try (InputStream in = SeedLoader.class.getResourceAsStream(SCRIPT)) {
      if (in == null) {
        throw new IllegalStateException("seed.sql을 클래스패스에서 찾을 수 없습니다");
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
