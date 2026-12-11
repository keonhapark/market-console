package market.config;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Pattern;
import market.error.ValidationException;

/** MySQL 접속 정보. db.properties 파일에서 읽고 씁니다. 비밀번호는 이 파일에만 둡니다. */
public record DbConfig(String host, int port, String user, String password, String database) {
  /** 값 검사: URL에 그대로 들어가는 host·database는 허용 문자만 받습니다. */
  public DbConfig {
    if (host == null || !HOST.matcher(host).matches()) {
      throw new ValidationException("host", "호스트는 영문, 숫자, 점, 하이픈만 쓸 수 있습니다");
    }
    if (port < 1 || port > 65535) {
      throw new ValidationException("port", "포트는 1~65535 사이의 숫자로 입력해 주세요");
    }
    if (database == null || !NAME.matcher(database).matches()) {
      throw new ValidationException("database", "DB 이름은 영문, 숫자, 밑줄만 쓸 수 있습니다");
    }
    user = user == null ? "" : user;
    password = password == null ? "" : password;
  }

  private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,64}");
  private static final Pattern HOST = Pattern.compile("[A-Za-z0-9.\\-]{1,253}");

  private static final String PARAMS =
      "?useUnicode=true&characterEncoding=utf8&connectionTimeZone=%2B09:00"
          + "&forceConnectionTimeZoneToSession=true";

  /**
   * 파일에서 접속 정보를 읽습니다. 파일이 없거나 항목이 비어 있으면 기본값(localhost, 3306, root, shop_db)을 쓰고, 값이 잘못되면
   * ValidationException을 던집니다.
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
      throw new ValidationException("port", "포트는 1~65535 사이의 숫자로 입력해 주세요", e);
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
