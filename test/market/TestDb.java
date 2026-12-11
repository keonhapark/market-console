package market;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import market.config.DbConfig;
import market.db.ConnectionProvider;
import market.db.SchemaInitializer;

/** 테스트 DB(shop_db_test)를 매번 새로 만들어 주는 도우미입니다. 접속 정보는 환경 변수나 test.properties에서 읽습니다. */
public final class TestDb {
  /** 테스트 DB 이름. 여러 세션이 동시에 테스트할 때 서로 지우지 않도록 환경 변수 MARKET_TEST_DB_NAME으로 바꿀 수 있습니다(영문, 숫자, 밑줄). */
  public static final String NAME = dbName();

  private static final Pattern URL = Pattern.compile("jdbc:mysql://([^:/]+)(?::(\\d+))?/");

  private static final String PARAMS =
      "?useUnicode=true&characterEncoding=utf8&connectionTimeZone=%2B09:00"
          + "&forceConnectionTimeZoneToSession=true";

  private TestDb() {}

  private static String dbName() {
    String v = System.getenv("MARKET_TEST_DB_NAME");
    if (v == null || v.isBlank()) {
      return "shop_db_test";
    }
    if (!v.matches("shop_db_test[A-Za-z0-9_]{0,40}")) {
      throw new IllegalStateException("MARKET_TEST_DB_NAME은 shop_db_test로 시작해야 합니다: " + v);
    }
    return v;
  }

  /**
   * shop_db_test를 지우고 스키마까지 새로 만든 뒤 그 DB에 붙는 연결 공급자를 돌려줍니다.
   *
   * @return 새 테스트 DB의 연결 공급자
   */
  public static ConnectionProvider fresh() {
    String[] cred = credentials();
    if (schemaFingerprint != null) {
      try (Connection c = DriverManager.getConnection(cred[0] + PARAMS, cred[1], cred[2])) {
        if (schemaFingerprint.equals(fingerprint(c))) {
          truncateAll(c);
          return provider();
        }
      } catch (SQLException e) {
        // 빠른 경로가 실패하면 아래에서 DB를 새로 만듭니다.
      }
    }
    ConnectionProvider p = empty();
    new SchemaInitializer(config()).initialize();
    try (Connection c = DriverManager.getConnection(cred[0] + PARAMS, cred[1], cred[2])) {
      schemaFingerprint = fingerprint(c);
    } catch (SQLException e) {
      schemaFingerprint = null;
    }
    return p;
  }

  /**
   * 스키마를 새로 만든 직후의 구조 지문입니다. 다음 fresh() 때 구조가 같으면 DB를 다시 만들지 않고 테이블만 비웁니다. 테스트가 트리거·열·제약·인덱스·문자 집합을
   * 바꿨으면 지문이 달라져 예전처럼 새로 만듭니다. 윈도우 MySQL에서 DDL이 느려 CI 시간을 줄이려는 것입니다.
   */
  private static String schemaFingerprint;

  private static String fingerprint(Connection c) throws SQLException {
    String[] queries = {
      "SELECT DEFAULT_CHARACTER_SET_NAME, DEFAULT_COLLATION_NAME FROM information_schema.SCHEMATA"
          + " WHERE SCHEMA_NAME = ?",
      "SELECT TABLE_NAME, TABLE_TYPE, TABLE_COLLATION FROM information_schema.TABLES"
          + " WHERE TABLE_SCHEMA = ? ORDER BY TABLE_NAME",
      "SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT, EXTRA,"
          + " COLLATION_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = ?"
          + " ORDER BY TABLE_NAME, ORDINAL_POSITION",
      "SELECT TABLE_NAME, CONSTRAINT_NAME, CONSTRAINT_TYPE FROM"
          + " information_schema.TABLE_CONSTRAINTS WHERE TABLE_SCHEMA = ? ORDER BY TABLE_NAME,"
          + " CONSTRAINT_NAME",
      "SELECT CONSTRAINT_NAME, CHECK_CLAUSE FROM information_schema.CHECK_CONSTRAINTS"
          + " WHERE CONSTRAINT_SCHEMA = ? ORDER BY CONSTRAINT_NAME",
      "SELECT TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX, COLUMN_NAME FROM information_schema.STATISTICS"
          + " WHERE TABLE_SCHEMA = ? ORDER BY TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX",
      "SELECT TRIGGER_NAME FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA = ?",
      "SELECT ROUTINE_NAME FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = ?",
      "SELECT EVENT_NAME FROM information_schema.EVENTS WHERE EVENT_SCHEMA = ?"
    };
    StringBuilder sb = new StringBuilder();
    for (String q : queries) {
      try (java.sql.PreparedStatement ps = c.prepareStatement(q)) {
        ps.setString(1, NAME);
        try (java.sql.ResultSet rs = ps.executeQuery()) {
          int n = rs.getMetaData().getColumnCount();
          while (rs.next()) {
            for (int i = 1; i <= n; i++) {
              sb.append(rs.getString(i)).append('\u0001');
            }
            sb.append('\n');
          }
        }
      }
      sb.append("--\n");
    }
    return sb.toString();
  }

  private static void truncateAll(Connection c) throws SQLException {
    java.util.List<String> tables = new java.util.ArrayList<>();
    try (java.sql.PreparedStatement ps =
        c.prepareStatement(
            "SELECT TABLE_NAME FROM information_schema.TABLES"
                + " WHERE TABLE_SCHEMA = ? AND TABLE_TYPE = 'BASE TABLE'")) {
      ps.setString(1, NAME);
      try (java.sql.ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          tables.add(rs.getString(1));
        }
      }
    }
    try (Statement s = c.createStatement()) {
      s.execute("SET FOREIGN_KEY_CHECKS = 0");
      try {
        for (String t : tables) {
          s.execute("TRUNCATE TABLE `" + NAME + "`.`" + t + "`");
        }
      } finally {
        s.execute("SET FOREIGN_KEY_CHECKS = 1");
      }
    }
  }

  /**
   * shop_db_test를 지우고 빈 DB로 다시 만듭니다. 테이블은 만들지 않습니다.
   *
   * @return 빈 테스트 DB의 연결 공급자
   */
  public static ConnectionProvider empty() {
    schemaFingerprint = null;
    drop();
    String[] cred = credentials();
    try (Connection c = DriverManager.getConnection(cred[0] + PARAMS, cred[1], cred[2]);
        Statement s = c.createStatement()) {
      s.executeUpdate(
          "CREATE DATABASE " + NAME + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
    } catch (SQLException e) {
      throw new IllegalStateException("테스트 DB를 만들 수 없습니다: " + e.getMessage(), e);
    }
    return provider();
  }

  /** shop_db_test를 지웁니다. */
  public static void drop() {
    schemaFingerprint = null;
    String[] cred = credentials();
    try (Connection c = DriverManager.getConnection(cred[0] + PARAMS, cred[1], cred[2]);
        Statement s = c.createStatement()) {
      s.executeUpdate("DROP DATABASE IF EXISTS " + NAME);
    } catch (SQLException e) {
      throw new IllegalStateException("테스트 DB를 지울 수 없습니다: " + e.getMessage(), e);
    }
  }

  /**
   * shop_db_test에 붙는 연결 공급자를 돌려줍니다(DB를 바꾸지 않음).
   *
   * @return 연결 공급자
   */
  public static ConnectionProvider provider() {
    String[] cred = credentials();
    return () -> DriverManager.getConnection(cred[0] + NAME + PARAMS, cred[1], cred[2]);
  }

  /**
   * 테스트 DB 접속 정보를 DbConfig로 돌려줍니다.
   *
   * @return database가 shop_db_test인 설정
   */
  public static DbConfig config() {
    String[] cred = credentials();
    Matcher m = URL.matcher(cred[0]);
    if (!m.matches()) {
      throw new IllegalStateException("테스트 DB URL 형식이 다릅니다: " + cred[0]);
    }
    int port = m.group(2) == null ? 3306 : Integer.parseInt(m.group(2));
    return new DbConfig(m.group(1), port, cred[1], cred[2], NAME);
  }

  /** 환경 변수가 있으면 그것을, 없으면 test.properties를 읽어 [서버 URL, 사용자, 비밀번호]를 돌려줍니다. */
  private static String[] credentials() {
    String url = System.getenv("MARKET_TEST_DB_URL");
    if (url != null && !url.isBlank()) {
      return new String[] {
        withSlash(url),
        orDefault(System.getenv("MARKET_TEST_DB_USER"), "root"),
        orDefault(System.getenv("MARKET_TEST_DB_PASSWORD"), "")
      };
    }
    Path file = Path.of("test.properties");
    Properties props = new Properties();
    if (Files.exists(file)) {
      try (InputStream in = Files.newInputStream(file)) {
        props.load(in);
      } catch (IOException e) {
        throw new IllegalStateException("test.properties를 읽을 수 없습니다", e);
      }
    }
    return new String[] {
      withSlash(props.getProperty("url", "jdbc:mysql://localhost:3306/")),
      props.getProperty("user", "root"),
      props.getProperty("password", "")
    };
  }

  private static String withSlash(String url) {
    return url.endsWith("/") ? url : url + "/";
  }

  private static String orDefault(String v, String d) {
    return v == null ? d : v;
  }
}
