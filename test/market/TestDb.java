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
import market.db.ConnectionProvider;

/** 테스트 DB(shop_db_test)를 매번 새로 만들어 주는 도우미입니다. */
public final class TestDb {
  /** 테스트 DB 이름. */
  public static final String NAME = "shop_db_test";

  private static final String PARAMS =
      "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Seoul";

  private TestDb() {}

  /**
   * shop_db_test를 지우고 다시 만든 뒤 그 DB에 붙는 연결 공급자를 돌려줍니다.
   *
   * @return 새 테스트 DB의 연결 공급자
   */
  public static ConnectionProvider fresh() {
    String[] cred = credentials();
    String server = cred[0];
    try (Connection c = DriverManager.getConnection(server + PARAMS, cred[1], cred[2]);
        Statement s = c.createStatement()) {
      s.executeUpdate("DROP DATABASE IF EXISTS " + NAME);
      s.executeUpdate(
          "CREATE DATABASE " + NAME + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
    } catch (SQLException e) {
      throw new IllegalStateException("테스트 DB를 만들 수 없습니다: " + e.getMessage(), e);
    }
    ConnectionProvider p =
        () -> DriverManager.getConnection(server + NAME + PARAMS, cred[1], cred[2]);
    createSchema(p);
    return p;
  }

  /** C3의 SchemaInitializer가 생기기 전까지는 products 테이블만 만듭니다. */
  private static void createSchema(ConnectionProvider p) {
    try (Connection c = p.get();
        Statement s = c.createStatement()) {
      s.executeUpdate(
          "CREATE TABLE products (id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(100) NOT NULL,"
              + " description TEXT, price DECIMAL(10,2) NOT NULL, stock INT NOT NULL)");
    } catch (SQLException e) {
      throw new IllegalStateException("테스트 스키마를 만들 수 없습니다: " + e.getMessage(), e);
    }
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
