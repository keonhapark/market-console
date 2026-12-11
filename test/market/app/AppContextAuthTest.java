package market.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import market.TestDb;
import market.service.impl.AuthServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** AppContext가 로그인 서비스에 자리표시자가 아닌 실제 구현(운영 반복 횟수)을 쓰는지 확인합니다. */
@Tag("db")
class AppContextAuthTest {
  @Test
  void authIsRealImplementation() {
    AppContext ctx = new AppContext(TestDb.fresh(), Clock.system());
    assertInstanceOf(AuthServiceImpl.class, ctx.auth());
    ctx.auth().ensureDefaultAdmin();
    char[] pw = AuthServiceImpl.DEFAULT_PASSWORD.toCharArray();
    assertEquals(AuthServiceImpl.DEFAULT_USERNAME, ctx.auth().login("admin", pw).username());
  }
}
