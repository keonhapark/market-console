package market.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import market.config.DbConfig;

/** DriverManager로 매번 새 연결을 엽니다. 관리자 앱 규모에서는 풀 없이도 충분합니다. */
public final class DriverManagerConnectionProvider implements ConnectionProvider {
  private final DbConfig cfg;

  /**
   * 설정으로 공급자를 만듭니다.
   *
   * @param cfg 접속 정보
   */
  public DriverManagerConnectionProvider(DbConfig cfg) {
    this.cfg = cfg;
  }

  @Override
  public Connection get() throws SQLException {
    return DriverManager.getConnection(cfg.databaseUrl(), cfg.user(), cfg.password());
  }
}
