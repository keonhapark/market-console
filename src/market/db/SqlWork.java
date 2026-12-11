package market.db;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * 연결 하나로 하는 DB 작업입니다.
 *
 * @param <T> 결과 타입
 */
@FunctionalInterface
public interface SqlWork<T> {
  /**
   * 작업을 실행합니다.
   *
   * @param c 열린 연결
   * @return 결과
   * @throws SQLException DB 오류
   */
  T run(Connection c) throws SQLException;
}
