package market.db;

import java.sql.Connection;
import java.sql.SQLException;

/** DB 연결을 하나 얻습니다. 받은 쪽이 닫습니다. */
@FunctionalInterface
public interface ConnectionProvider {
  /**
   * 새 연결을 돌려줍니다.
   *
   * @return 열린 연결
   * @throws SQLException 연결 실패
   */
  Connection get() throws SQLException;
}
