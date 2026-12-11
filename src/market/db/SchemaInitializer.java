package market.db;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import market.config.DbConfig;
import market.error.DataAccessException;

/**
 * 앱 시작 때 DB와 테이블을 준비합니다. 기존 과제 코드의 initializeDatabase()를 대신합니다.
 *
 * <p>스크립트는 클래스패스의 schema.sql이고, 여러 번 실행해도 결과가 같습니다.
 */
public final class SchemaInitializer {
  private static final Logger LOG = Logger.getLogger(SchemaInitializer.class.getName());
  private static final String SCRIPT = "/schema.sql";
  private static final Pattern DB_NAME = Pattern.compile("[A-Za-z0-9_]{1,64}");

  private final DbConfig cfg;

  /**
   * 초기화기를 만듭니다.
   *
   * @param cfg 접속 정보(DB 이름 포함)
   */
  public SchemaInitializer(DbConfig cfg) {
    if (!DB_NAME.matcher(cfg.database()).matches()) {
      throw new IllegalArgumentException("DB 이름은 영문, 숫자, 밑줄만 쓸 수 있습니다: " + cfg.database());
    }
    this.cfg = cfg;
  }

  /** DB가 없으면 만들고, 테이블을 만들거나 기존 products를 확장합니다. */
  public void initialize() {
    try {
      try (Connection c = DriverManager.getConnection(cfg.serverUrl(), cfg.user(), cfg.password());
          Statement s = c.createStatement()) {
        // DB 이름은 생성자에서 화이트리스트로 검사했으므로 식별자로 이어 붙여도 안전합니다.
        String db = "`" + cfg.database() + "`";
        s.executeUpdate(
            "CREATE DATABASE IF NOT EXISTS "
                + db
                + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        // 원본 코드가 문자셋 없이 만든 DB(서버 기본값이 latin1인 경우)도 이후 테이블이 utf8mb4가 되게 합니다.
        s.executeUpdate(
            "ALTER DATABASE " + db + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
      }
      try (Connection c =
              DriverManager.getConnection(cfg.databaseUrl(), cfg.user(), cfg.password());
          Statement s = c.createStatement()) {
        List<String> list = statements(loadScript());
        for (int i = 0; i < list.size(); i++) {
          try {
            s.execute(list.get(i));
          } catch (SQLException e) {
            // 어느 단계에서 멈췄는지 로그로 남깁니다. 사용자에게는 DataAccessException의 한국어 메시지만 보입니다.
            LOG.log(Level.SEVERE, "schema.sql " + (i + 1) + "번째 문장 실패: " + head(list.get(i)), e);
            throw e;
          }
        }
      }
    } catch (SQLException e) {
      throw DataAccessException.of(e);
    }
  }

  private static String head(String sql) {
    String one = sql.replaceAll("\\s+", " ");
    return one.length() > 80 ? one.substring(0, 80) + "…" : one;
  }

  private static String loadScript() {
    try (InputStream in = SchemaInitializer.class.getResourceAsStream(SCRIPT)) {
      if (in == null) {
        throw new IllegalStateException("schema.sql을 클래스패스에서 찾을 수 없습니다");
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * 스크립트를 문장 단위로 나눕니다. 주석 줄과 standalone 구간은 건너뜁니다.
   *
   * <p>작성 규칙: 문장은 줄 끝의 ;로 끝나고, ; 뒤에 주석을 붙이지 않으며, 문자열 안에 줄 끝 ;를 두지 않습니다. schema.sql과 seed.sql 모두 이
   * 규칙을 따릅니다.
   *
   * @param script SQL 스크립트
   * @return 실행할 문장 목록
   */
  static List<String> statements(String script) {
    List<String> out = new ArrayList<>();
    StringBuilder cur = new StringBuilder();
    boolean skipping = false;
    for (String line : script.split("\r?\n")) {
      String t = line.strip();
      if (t.startsWith("-- >>> standalone")) {
        skipping = true;
        continue;
      }
      if (t.startsWith("-- <<< standalone")) {
        skipping = false;
        continue;
      }
      if (skipping || t.isEmpty() || t.startsWith("--")) {
        continue;
      }
      cur.append(line).append('\n');
      if (t.endsWith(";")) {
        String sql = cur.toString().strip();
        out.add(sql.substring(0, sql.length() - 1));
        cur.setLength(0);
      }
    }
    if (skipping) {
      throw new IllegalStateException("스크립트의 standalone 구간이 닫히지 않았습니다");
    }
    if (!cur.toString().isBlank()) {
      out.add(cur.toString().strip());
    }
    return out;
  }
}
