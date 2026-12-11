package market.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import market.TestDb;
import market.dao.jdbc.JdbcAdminDao;
import market.db.ConnectionProvider;
import market.db.Tx;
import market.domain.Admin;
import market.error.AuthException;
import market.error.ConflictException;
import market.error.ValidationException;
import market.service.impl.AuthServiceImpl;
import market.service.impl.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 관리자 로그인 서비스 테스트(A14). 실제 MySQL 테스트 DB와 고정 시계를 씁니다. */
@Tag("db")
class AuthServiceTest {
  private static final String GENERIC = "아이디 또는 비밀번호가 올바르지 않습니다";

  /** 테스트에서 직접 앞으로 돌리는 시계입니다. */
  private static final class ManualClock implements market.util.Clock {
    private volatile LocalDateTime now = LocalDateTime.of(2026, 12, 11, 9, 0, 0);

    @Override
    public LocalDateTime now() {
      return now;
    }

    void advanceSeconds(long s) {
      now = now.plusSeconds(s);
    }
  }

  private ConnectionProvider provider;
  private ManualClock clock;
  private AuthService auth;

  @BeforeEach
  void setUp() {
    provider = TestDb.fresh();
    clock = new ManualClock();
    auth = newService();
    auth.createAdmin("admin", "correct-pw1".toCharArray());
  }

  private AuthService newService() {
    return new AuthServiceImpl(
        new Tx(provider), new JdbcAdminDao(clock), new PasswordHasher(1_000), clock);
  }

  private int adminCount() throws SQLException {
    try (Connection c = provider.get();
        Statement s = c.createStatement();
        ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM admins")) {
      rs.next();
      return rs.getInt(1);
    }
  }

  private void failTimes(int n) {
    for (int i = 0; i < n; i++) {
      assertThrows(AuthException.class, () -> auth.login("admin", "wrong".toCharArray()));
    }
  }

  @Test
  void loginSuccess() {
    Admin a = auth.login("admin", "correct-pw1".toCharArray());
    assertEquals("admin", a.username());
    assertTrue(a.id() > 0);
  }

  @Test
  void wrongPasswordGenericMessage() {
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("admin", "wrong".toCharArray()));
    assertEquals(GENERIC, e.getMessage());
    assertEquals(0, e.lockedSeconds());
  }

  @Test
  void unknownUserSameMessage() {
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("nobody", "correct-pw1".toCharArray()));
    assertEquals(GENERIC, e.getMessage());
    assertEquals(0, e.lockedSeconds());
  }

  @Test
  void locksAfterFiveFailures() {
    failTimes(5);
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("admin", "correct-pw1".toCharArray()));
    assertTrue(e.lockedSeconds() >= 1 && e.lockedSeconds() <= 30, "남은 초: " + e.lockedSeconds());
  }

  @Test
  void unlocksAfter30s() {
    failTimes(5);
    clock.advanceSeconds(31);
    assertEquals("admin", auth.login("admin", "correct-pw1".toCharArray()).username());
  }

  @Test
  void blankInput() {
    ValidationException e =
        assertThrows(ValidationException.class, () -> auth.login("  ", "x".toCharArray()));
    assertEquals("username", e.field());
  }

  @Test
  void ensureDefaultAdminOnce() throws SQLException {
    TestDb.fresh();
    auth.ensureDefaultAdmin();
    auth.ensureDefaultAdmin();
    assertEquals(1, adminCount());
    Admin a =
        auth.login(
            AuthServiceImpl.DEFAULT_USERNAME, AuthServiceImpl.DEFAULT_PASSWORD.toCharArray());
    assertEquals("admin", a.username());
  }

  // ---- 표 밖의 경계 사례 ----

  @Test
  void fourFailuresDoNotLock() {
    failTimes(4);
    assertEquals("admin", auth.login("admin", "correct-pw1".toCharArray()).username());
  }

  @Test
  void fifthFailureReportsLock() {
    failTimes(4);
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("admin", "wrong".toCharArray()));
    assertEquals(30, e.lockedSeconds());
  }

  @Test
  void stillLockedAt29s() {
    failTimes(5);
    clock.advanceSeconds(29);
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("admin", "correct-pw1".toCharArray()));
    assertEquals(1, e.lockedSeconds());
  }

  @Test
  void successResetsCounter() {
    failTimes(4);
    auth.login("admin", "correct-pw1".toCharArray());
    failTimes(4);
    assertEquals("admin", auth.login("admin", "correct-pw1".toCharArray()).username());
  }

  @Test
  void lockIsPerUsername() {
    auth.createAdmin("second", "second-pw1".toCharArray());
    failTimes(5);
    assertEquals("second", auth.login("second", "second-pw1".toCharArray()).username());
  }

  @Test
  void lockIgnoresUsernameCase() {
    failTimes(5);
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("ADMIN", "correct-pw1".toCharArray()));
    assertTrue(e.lockedSeconds() > 0);
  }

  @Test
  void lockIgnoresAccentAndWidthVariants() {
    failTimes(5);
    // DB 정렬 규칙(utf8mb4_0900_ai_ci)이 같은 아이디로 보는 변형으로도 잠금을 우회할 수 없어야 합니다.
    for (String variant : new String[] {"ádmin", "ＡＤＭＩＮ", "ádmin", "a‌dmin"}) {
      AuthException e =
          assertThrows(AuthException.class, () -> auth.login(variant, "correct-pw1".toCharArray()));
      assertTrue(e.lockedSeconds() > 0, variant);
    }
  }

  @Test
  void failuresExpireAfterQuietWindow() {
    failTimes(4);
    // 15분 넘게 실패가 없으면 이전 실패는 잊습니다(며칠 전 실패가 오늘 실패와 합쳐지지 않음).
    clock.advanceSeconds(15 * 60 + 1);
    failTimes(4);
    assertEquals("admin", auth.login("admin", "correct-pw1".toCharArray()).username());
  }

  @Test
  void failuresWithinWindowStillCount() {
    failTimes(4);
    clock.advanceSeconds(14 * 60);
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("admin", "wrong".toCharArray()));
    assertEquals(30, e.lockedSeconds());
  }

  @Test
  void staleRecordsArePruned() {
    for (String u : new String[] {"ghost1", "ghost2", "ghost3"}) {
      assertThrows(AuthException.class, () -> auth.login(u, "x".toCharArray()));
    }
    AuthServiceImpl impl = (AuthServiceImpl) auth;
    assertEquals(3, impl.trackedUsernames());
    clock.advanceSeconds(15 * 60 + 1);
    assertThrows(AuthException.class, () -> auth.login("ghost4", "x".toCharArray()));
    assertEquals(1, impl.trackedUsernames());
  }

  @Test
  void changePasswordSuccess() {
    auth.changePassword("admin", "correct-pw1".toCharArray(), "brand-new-pw2".toCharArray());
    assertEquals("admin", auth.login("admin", "brand-new-pw2".toCharArray()).username());
    assertThrows(AuthException.class, () -> auth.login("admin", "correct-pw1".toCharArray()));
  }

  @Test
  void changePasswordWrongCurrentCountsTowardLock() {
    for (int i = 0; i < 5; i++) {
      AuthException e =
          assertThrows(
              AuthException.class,
              () ->
                  auth.changePassword(
                      "admin", "wrong".toCharArray(), "brand-new-pw2".toCharArray()));
      assertEquals(i < 4 ? 0 : 30, e.lockedSeconds());
    }
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("admin", "correct-pw1".toCharArray()));
    assertTrue(e.lockedSeconds() > 0);
  }

  @Test
  void changePasswordWhileLockedIsRejected() {
    failTimes(5);
    AuthException e =
        assertThrows(
            AuthException.class,
            () ->
                auth.changePassword(
                    "admin", "correct-pw1".toCharArray(), "brand-new-pw2".toCharArray()));
    assertTrue(e.lockedSeconds() > 0);
  }

  @Test
  void changePasswordRejectsShortNewWithoutChanging() {
    ValidationException e =
        assertThrows(
            ValidationException.class,
            () -> auth.changePassword("admin", "correct-pw1".toCharArray(), "short".toCharArray()));
    assertEquals("password", e.field());
    assertEquals("admin", auth.login("admin", "correct-pw1".toCharArray()).username());
  }

  @Test
  void changePasswordEmptyCurrent() {
    ValidationException e =
        assertThrows(
            ValidationException.class,
            () -> auth.changePassword("admin", new char[0], "brand-new-pw2".toCharArray()));
    assertEquals("current", e.field());
  }

  @Test
  void changePasswordUnknownUserSameMessage() {
    AuthException e =
        assertThrows(
            AuthException.class,
            () ->
                auth.changePassword(
                    "nobody", "correct-pw1".toCharArray(), "brand-new-pw2".toCharArray()));
    assertEquals(GENERIC, e.getMessage());
  }

  @Test
  void changePasswordZeroesBothArrays() {
    char[] current = "wrong".toCharArray();
    char[] next = "brand-new-pw2".toCharArray();
    assertThrows(AuthException.class, () -> auth.changePassword("admin", current, next));
    assertArrayEquals(new char[current.length], current);
    assertArrayEquals(new char[next.length], next);
    char[] ok = "correct-pw1".toCharArray();
    char[] fresh = "brand-new-pw2".toCharArray();
    auth.changePassword("admin", ok, fresh);
    assertArrayEquals(new char[ok.length], ok);
    assertArrayEquals(new char[fresh.length], fresh);
  }

  @Test
  void unknownUserIsAlsoLocked() {
    for (int i = 0; i < 5; i++) {
      assertThrows(AuthException.class, () -> auth.login("ghost", "x".toCharArray()));
    }
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("ghost", "x".toCharArray()));
    assertTrue(e.lockedSeconds() > 0);
  }

  @Test
  void passwordArrayIsZeroedAfterLogin() {
    char[] ok = "correct-pw1".toCharArray();
    auth.login("admin", ok);
    assertArrayEquals(new char[ok.length], ok);
    char[] bad = "wrong".toCharArray();
    assertThrows(AuthException.class, () -> auth.login("admin", bad));
    assertArrayEquals(new char[bad.length], bad);
  }

  @Test
  void passwordArrayIsZeroedAfterCreate() {
    char[] pw = "another-pw1".toCharArray();
    auth.createAdmin("other", pw);
    assertArrayEquals(new char[pw.length], pw);
  }

  @Test
  void emptyPasswordIsValidationError() {
    ValidationException e =
        assertThrows(ValidationException.class, () -> auth.login("admin", new char[0]));
    assertEquals("password", e.field());
  }

  @Test
  void createDuplicateIsConflict() {
    assertThrows(
        ConflictException.class, () -> auth.createAdmin("ADMIN", "another-pw1".toCharArray()));
  }

  @Test
  void createRejectsShortPassword() {
    ValidationException e =
        assertThrows(
            ValidationException.class, () -> auth.createAdmin("u2", "short".toCharArray()));
    assertEquals("password", e.field());
  }

  @Test
  void loginOnEmptyDbIsGeneric() {
    TestDb.fresh();
    AuthException e =
        assertThrows(AuthException.class, () -> auth.login("admin", "correct-pw1".toCharArray()));
    assertEquals(GENERIC, e.getMessage());
  }

  @Test
  void ensureDefaultAdminSkipsWhenAdminExists() throws SQLException {
    auth.ensureDefaultAdmin();
    assertEquals(1, adminCount());
    assertThrows(
        AuthException.class,
        () ->
            auth.login(
                AuthServiceImpl.DEFAULT_USERNAME, AuthServiceImpl.DEFAULT_PASSWORD.toCharArray()));
  }

  @Test
  void ensureDefaultAdminConcurrentCreatesOne() throws Exception {
    TestDb.fresh();
    int n = 4;
    ExecutorService pool = Executors.newFixedThreadPool(n);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Void>> futures = new ArrayList<>();
    try {
      for (int i = 0; i < n; i++) {
        AuthService s = newService();
        Callable<Void> task =
            () -> {
              start.await();
              s.ensureDefaultAdmin();
              return null;
            };
        futures.add(pool.submit(task));
      }
      start.countDown();
      for (Future<Void> f : futures) {
        f.get(30, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    assertEquals(1, adminCount());
  }
}
