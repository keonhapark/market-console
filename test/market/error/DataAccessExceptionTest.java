package market.error;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.sql.SQLException;
import market.db.Tx;
import org.junit.jupiter.api.Test;

class DataAccessExceptionTest {
  @Test
  void closedPortGivesKoreanMessage() {
    Tx tx =
        new Tx(() ->
            DriverManager.getConnection(
                "jdbc:mysql://127.0.0.1:1/x?connectTimeout=2000", "root", ""));
    DataAccessException e = assertThrows(DataAccessException.class, () -> tx.read(c -> 1));
    assertTrue(e.getMessage().contains("연결할 수 없습니다"), e.getMessage());
  }

  @Test
  void otherErrorsGiveGenericMessage() {
    DataAccessException e = DataAccessException.of(new SQLException("bad", "42000"));
    assertTrue(e.getMessage().contains("데이터 처리 중 오류"), e.getMessage());
  }

  @Test
  void authAndUnknownDatabaseMessages() {
    assertTrue(
        DataAccessException.of(new SQLException("denied", "28000", 1045))
            .getMessage()
            .contains("비밀번호"));
    assertTrue(
        DataAccessException.of(new SQLException("no db", "42000", 1049))
            .getMessage()
            .contains("데이터베이스가 없습니다"));
  }

  @Test
  void notFoundMessage() {
    assertTrue(new NotFoundException("상품", 7).getMessage().equals("상품 #7을(를) 찾을 수 없습니다"));
  }
}
