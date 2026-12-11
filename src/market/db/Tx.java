package market.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;
import market.error.DataAccessException;

/**
 * 연결 열기·커밋·롤백·닫기를 한곳에서 처리하는 템플릿입니다. 서비스는 이 클래스로만 DB에 접근합니다.
 *
 * <p>규칙: 작업(SqlWork) 안에서는 DAO만 호출하고 다른 서비스 메서드는 호출하지 않습니다. 서비스를 부르면 두 번째 연결이 열려, 바깥 트랜잭션이 잡은 FOR
 * UPDATE 잠금을 기다리다 교착에 빠질 수 있습니다. 같은 스레드에서 write 안에 write나 read를 다시 열면 IllegalStateException을 던집니다.
 */
public final class Tx {
  private static final Logger LOG = Logger.getLogger(Tx.class.getName());

  /** 같은 스레드에서 Tx가 이미 열려 있는지 기록합니다(중첩 감지). */
  private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);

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
    enter();
    try (Connection c = provider.get()) {
      return work.run(c);
    } catch (SQLException e) {
      throw DataAccessException.of(e);
    } finally {
      ACTIVE.set(false);
    }
  }

  /**
   * 쓰기 작업을 하나의 트랜잭션으로 실행합니다. 성공하면 커밋하고, 어떤 예외든 나면 롤백합니다. 업무 예외(AppException)는 그대로 다시 던지고,
   * SQLException은 DataAccessException으로 감쌉니다. 커밋한 뒤 연결 닫기만 실패하면 결과를 그대로 돌려줍니다.
   *
   * @param work 작업
   * @param <T> 결과 타입
   * @return 작업 결과
   */
  public <T> T write(SqlWork<T> work) {
    enter();
    Connection c = null;
    boolean committed = false;
    try { // NOPMD: 커밋 여부에 따라 닫기 실패 처리가 달라 수동으로 닫습니다
      c = provider.get();
      c.setAutoCommit(false);
      T result;
      try {
        result = work.run(c);
        c.commit();
        committed = true;
      } catch (SQLException | RuntimeException | Error e) { // NOPMD: 롤백 후 그대로 다시 던집니다
        rollbackQuietly(c, e);
        throw e;
      }
      return result;
    } catch (SQLException e) {
      throw DataAccessException.of(e);
    } finally {
      ACTIVE.set(false);
      closeQuietly(c, committed);
    }
  }

  private static void enter() {
    if (ACTIVE.get()) {
      throw new IllegalStateException("Tx 작업 안에서 Tx를 다시 열 수 없습니다. 작업 안에서는 DAO만 호출해 주세요.");
    }
    ACTIVE.set(true);
  }

  /** 롤백 중 오류는 원래 예외에 덧붙여 원인을 잃지 않게 합니다. */
  private static void rollbackQuietly(Connection c, Throwable original) {
    try {
      c.rollback();
    } catch (SQLException rollbackError) {
      original.addSuppressed(rollbackError);
    }
  }

  /** 커밋 뒤의 닫기 실패는 데이터에 영향이 없으므로 로그만 남깁니다. 커밋 전이면 이미 다른 예외가 나가는 중입니다. */
  private static void closeQuietly(Connection c, boolean committed) {
    if (c == null) {
      return;
    }
    try {
      c.close();
    } catch (SQLException e) {
      LOG.log(committed ? Level.WARNING : Level.FINE, "연결 닫기 실패", e);
    }
  }
}
