package market.db;

import java.sql.Connection;
import java.sql.SQLException;
import market.error.DataAccessException;

/** 연결 열기·커밋·롤백·닫기를 한곳에서 처리하는 템플릿입니다. 서비스는 이 클래스로만 DB에 접근합니다. */
public final class Tx {
  private final ConnectionProvider provider;

  /**
   * 템플릿을 만듭니다.
   *
   * @param provider 연결 공급자
   */
  public Tx(ConnectionProvider provider) {
    this.provider = provider;
  }

  /**
   * 읽기 작업을 자동 커밋 모드로 실행합니다.
   *
   * @param work 작업
   * @param <T> 결과 타입
   * @return 작업 결과
   */
  public <T> T read(SqlWork<T> work) {
    try (Connection c = provider.get()) {
      return work.run(c);
    } catch (SQLException e) {
      throw DataAccessException.of(e);
    }
  }

  /**
   * 쓰기 작업을 하나의 트랜잭션으로 실행합니다. 성공하면 커밋하고, 어떤 예외든 나면 롤백합니다. 업무 예외(AppException)는 그대로 다시 던집니다.
   *
   * @param work 작업
   * @param <T> 결과 타입
   * @return 작업 결과
   */
  public <T> T write(SqlWork<T> work) {
    try (Connection c = provider.get()) {
      c.setAutoCommit(false);
      try {
        T result = work.run(c);
        c.commit();
        return result;
      } catch (SQLException | RuntimeException e) {
        rollbackQuietly(c, e);
        throw e;
      }
    } catch (SQLException e) {
      throw DataAccessException.of(e);
    }
  }

  /** 롤백 중 오류는 원래 예외에 덧붙여 원인을 잃지 않게 합니다. */
  private static void rollbackQuietly(Connection c, Exception original) {
    try {
      c.rollback();
    } catch (SQLException rollbackError) {
      original.addSuppressed(rollbackError);
    }
  }
}
