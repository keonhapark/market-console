package market.config;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** MySQL 접속 정보. db.properties 파일에서 읽고 씁니다. 비밀번호는 이 파일에만 둡니다. */
public record DbConfig(String host, int port, String user, String password, String database) {
  private static final String PARAMS =
      "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Seoul";

  /**
   * 파일에서 접속 정보를 읽습니다. 파일이 없거나 항목이 비어 있으면 기본값(localhost, 3306, root, shop_db)을 씁니다.
   *
   * @param file db.properties 경로
   * @return 읽은 설정
   */
  public static DbConfig load(Path file) {
    Properties p = new Properties();
    if (Files.exists(file)) {
      try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
        p.load(r);
      } catch (IOException e) {
        throw new UncheckedIOException("접속 설정 파일을 읽을 수 없습니다: " + file, e);
      }
    }
    return new DbConfig(
        text(p, "host", "localhost"),
        port(p.getProperty("port")),
        text(p, "user", "root"),
        p.getProperty("password", ""),
        text(p, "database", "shop_db"));
  }

  private static String text(Properties p, String key, String fallback) {
    String v = p.getProperty(key);
    return v == null || v.isBlank() ? fallback : v.trim();
  }

  private static int port(String raw) {
    if (raw == null || raw.isBlank()) {
      return 3306;
    }
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException e) {
      return 3306;
    }
  }

  /**
   * 접속 정보를 파일에 저장합니다.
   *
   * @param file 저장할 경로
   */
  public void save(Path file) {
    Properties p = new Properties();
    p.setProperty("host", host);
    p.setProperty("port", Integer.toString(port));
    p.setProperty("user", user);
    p.setProperty("password", password);
    p.setProperty("database", database);
    try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
      p.store(w, "Market Console DB settings");
    } catch (IOException e) {
      throw new UncheckedIOException("접속 설정 파일을 저장할 수 없습니다: " + file, e);
    }
  }

  /**
   * DB를 지정하지 않은 서버 URL입니다. 스키마를 만들기 전에 씁니다.
   *
   * @return JDBC URL
   */
  public String serverUrl() {
    return "jdbc:mysql://" + host + ":" + port + "/" + PARAMS;
  }

  /**
   * 앱 DB의 JDBC URL입니다.
   *
   * @return JDBC URL
   */
  public String databaseUrl() {
    return "jdbc:mysql://" + host + ":" + port + "/" + database + PARAMS;
  }

  /** 비밀번호가 로그에 찍히지 않도록 가립니다. */
  @Override
  public String toString() {
    return "DbConfig[" + user + "@" + host + ":" + port + "/" + database + "]";
  }
}
