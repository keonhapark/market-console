package market.error;

import java.sql.SQLException;

/** DB 오류를 감쌉니다. SQL 원문 대신 사용자용 한국어 메시지를 씁니다. */
public class DataAccessException extends AppException {
  private static final long serialVersionUID = 1L;

  /** 연결 실패 메시지. */
  public static final String CONNECTION_MESSAGE = "데이터베이스에 연결할 수 없습니다. MySQL이 실행 중인지 확인해 주세요.";

  /** 계정 오류 메시지. */
  public static final String AUTH_MESSAGE =
      "MySQL 사용자 이름 또는 비밀번호가 올바르지 않습니다. db.properties를 확인해 주세요.";

  /** DB 없음 메시지. */
  public static final String UNKNOWN_DB_MESSAGE = "데이터베이스가 없습니다. 앱을 다시 시작하면 자동으로 만듭니다.";

  /** MySQL 오류 코드: 알 수 없는 데이터베이스. */
  private static final int ER_BAD_DB_ERROR = 1049;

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
   * SQLState와 오류 코드를 보고 알맞은 한국어 메시지로 감쌉니다. 08은 연결 실패, 28은 계정 오류, 1049는 DB 없음입니다.
   *
   * @param e 원래 SQL 예외
   * @return 감싼 예외
   */
  public static DataAccessException of(SQLException e) {
    String state = e.getSQLState() == null ? "" : e.getSQLState();
    String message;
    if (state.startsWith("08")) {
      message = CONNECTION_MESSAGE;
    } else if (state.startsWith("28")) {
      message = AUTH_MESSAGE;
    } else if (e.getErrorCode() == ER_BAD_DB_ERROR) {
      message = UNKNOWN_DB_MESSAGE;
    } else {
      message = GENERIC_MESSAGE;
    }
    return new DataAccessException(message, e);
  }
}
