package market.error;

import java.sql.SQLException;

/** DB 오류를 감쌉니다. SQL 원문 대신 사용자용 한국어 메시지를 씁니다. */
public class DataAccessException extends AppException {
  private static final long serialVersionUID = 1L;

  /** 연결 실패 메시지. */
  public static final String CONNECTION_MESSAGE = "데이터베이스에 연결할 수 없습니다. MySQL이 실행 중인지 확인해 주세요.";

  /** 그 밖의 DB 오류 메시지. */
  public static final String GENERIC_MESSAGE = "데이터 처리 중 오류가 발생했습니다.";

  /**
   * DB 예외를 만듭니다.
   *
   * @param message 사용자에게 보여 줄 메시지
   * @param cause 원래 SQL 예외
   */
  public DataAccessException(String message, SQLException cause) {
    super(message, cause);
  }

  /**
   * SQLState를 보고 알맞은 한국어 메시지로 감쌉니다. 08로 시작하면 연결 실패입니다.
   *
   * @param e 원래 SQL 예외
   * @return 감싼 예외
   */
  public static DataAccessException of(SQLException e) {
    String state = e.getSQLState();
    boolean connection = state != null && state.startsWith("08");
    return new DataAccessException(connection ? CONNECTION_MESSAGE : GENERIC_MESSAGE, e);
  }
}
