package market.service.impl;

import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import market.dao.AdminDao;
import market.db.Tx;
import market.domain.Admin;
import market.error.AuthException;
import market.error.ConflictException;
import market.error.NotFoundException;
import market.error.ValidationException;
import market.service.AuthService;
import market.util.Clock;
import market.util.Inputs;

/**
 * 관리자 로그인 구현(A14). 비밀번호는 PBKDF2 해시와 솔트로만 저장하고, 아이디별로 연속 실패를 메모리에 세어 5회째에 30초 동안 잠급니다.
 *
 * <p>아이디가 없을 때와 비밀번호가 틀렸을 때 같은 메시지를 쓰고, 없는 아이디도 같은 해시 계산을 거쳐 응답 시간으로 아이디 존재 여부가 드러나지 않게 합니다.
 */
public final class AuthServiceImpl implements AuthService {
  /** 관리자가 한 명도 없을 때 만드는 기본 아이디입니다. README에 적습니다. */
  public static final String DEFAULT_USERNAME = "admin";

  /** 기본 관리자의 초기 비밀번호입니다. README에 적고, 로그인 후 설정 화면에서 바꾸도록 안내합니다. */
  public static final String DEFAULT_PASSWORD = "market1234!";

  /** 이 횟수만큼 연속으로 실패하면 잠급니다. */
  static final int MAX_FAILURES = 5;

  /** 잠금 시간입니다. */
  static final Duration LOCK_DURATION = Duration.ofSeconds(30);

  /** 마지막 실패 뒤 이 시간 동안 실패가 없으면 실패 기록을 잊습니다. 오래된 기록이 맵에 쌓이지 않게 정리할 때도 씁니다. */
  static final Duration FAILURE_WINDOW = Duration.ofMinutes(15);

  private static final String GENERIC_FAILURE = "아이디 또는 비밀번호가 올바르지 않습니다";
  private static final int MAX_USERNAME = 50;
  private static final int MIN_PASSWORD = 8;
  private static final int MAX_PASSWORD = 128;
  private static final int DUPLICATE_KEY = 1062;

  /** 아이디별 연속 실패 기록입니다. lockedUntil이 null이면 잠기지 않은 상태입니다. */
  private static final class Attempts {
    int failures;
    LocalDateTime lastFailure;
    LocalDateTime lockedUntil;

    /** 잠겨 있지 않고 마지막 실패가 기억 기간보다 오래되었으면 true입니다. */
    boolean isStale(LocalDateTime now) {
      boolean unlocked = lockedUntil == null || !now.isBefore(lockedUntil);
      return unlocked && lastFailure != null && now.isAfter(lastFailure.plus(FAILURE_WINDOW));
    }
  }

  private final Tx tx;
  private final AdminDao admins;
  private final PasswordHasher hasher;
  private final Clock clock;

  /** 없는 아이디에도 같은 비용의 해시 계산을 하기 위한 더미 솔트입니다. */
  private final byte[] dummySalt;

  /** 소문자 아이디 → 실패 기록. 모든 접근은 이 맵을 잠그고 합니다. */
  private final Map<String, Attempts> attempts = new HashMap<>();

  /**
   * 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param admins 관리자 DAO
   * @param hasher 비밀번호 해시 도우미
   * @param clock 잠금 시간 계산에 쓰는 시계
   */
  public AuthServiceImpl(Tx tx, AdminDao admins, PasswordHasher hasher, Clock clock) {
    this.tx = tx;
    this.admins = admins;
    this.hasher = hasher;
    this.clock = clock;
    this.dummySalt = hasher.salt();
  }

  @Override
  public Admin login(String username, char[] password) {
    try {
      String name = requireUsername(username);
      requirePresent("password", password);
      return authenticate(name, password);
    } finally {
      wipe(password);
    }
  }

  @Override
  public void changePassword(String username, char[] current, char[] next) {
    try {
      String name = requireUsername(username);
      requirePresent("current", current);
      // 새 비밀번호를 먼저 검사해, 형식 오류가 로그인 실패로 세이지 않게 합니다.
      requireNewPassword(next);
      Admin admin = authenticate(name, current);
      byte[] salt = hasher.salt();
      byte[] hash = hasher.hash(next, salt);
      boolean updated = tx.write(c -> admins.updatePassword(c, admin.id(), hash, salt));
      if (!updated) {
        throw new NotFoundException("관리자", admin.id());
      }
    } finally {
      wipe(current);
      wipe(next);
    }
  }

  /** 잠금을 확인하고 비밀번호를 검증합니다. 실패는 세고 성공하면 실패 기록을 지웁니다. 배열은 호출자가 지웁니다. */
  private Admin authenticate(String name, char[] password) {
    Optional<Admin> found = tx.read(c -> admins.findByUsername(c, name));
    // DB 정렬 규칙(utf8mb4_0900_ai_ci)은 대소문자·악센트·전각·결합 문자가 달라도 같은 아이디로 봅니다.
    // 입력 그대로를 키로 쓰면 "ádmin" 같은 변형으로 잠금을 우회할 수 있으므로, 계정이 있으면 DB의 정규 아이디를 키로 씁니다.
    // 조회는 해시 계산보다 훨씬 싸서 응답 시간 차이는 생기지 않습니다.
    String key = found.map(Admin::username).orElse(name).toLowerCase(Locale.ROOT);
    checkLock(key);
    boolean ok;
    if (found.isPresent()) {
      ok = hasher.matches(password, found.get().salt(), found.get().passwordHash());
    } else {
      // 없는 아이디도 해시를 한 번 계산해 응답 시간을 맞춥니다. 결과는 쓰지 않습니다.
      hasher.hash(password, dummySalt);
      ok = false;
    }
    if (!ok) {
      throw recordFailure(key);
    }
    synchronized (attempts) {
      attempts.remove(key);
    }
    return found.get();
  }

  private static void requirePresent(String field, char[] password) {
    if (password == null || password.length == 0) {
      throw new ValidationException(field, "비밀번호를 입력해 주세요");
    }
  }

  @Override
  public void createAdmin(String username, char[] password) {
    try {
      String name = requireUsername(username);
      requireNewPassword(password);
      byte[] salt = hasher.salt();
      // 해시 계산(운영 60만 회)은 시간이 걸리므로 트랜잭션 밖에서 합니다.
      byte[] hash = hasher.hash(password, salt);
      tx.write(c -> {
        try {
          return admins.insert(c, name, hash, salt);
        } catch (SQLException e) {
          if (e.getErrorCode() == DUPLICATE_KEY) {
            // ConflictException에는 원인 인자가 없습니다(C2 계약). 중복 키는 사용자 메시지로만 바꿉니다.
            throw new ConflictException("이미 있는 아이디입니다: " + name); // NOPMD: 원인 인자 없는 계약
          }
          throw e;
        }
      });
    } finally {
      wipe(password);
    }
  }

  @Override
  public void ensureDefaultAdmin() {
    if (tx.read(admins::count) > 0) {
      return;
    }
    char[] pw = DEFAULT_PASSWORD.toCharArray();
    byte[] salt = hasher.salt();
    byte[] hash;
    try {
      hash = hasher.hash(pw, salt);
    } finally {
      wipe(pw);
    }
    tx.write(c -> {
      // 해시를 계산하는 사이 다른 스레드가 먼저 만들었을 수 있어 다시 셉니다.
      if (admins.count(c) > 0) {
        return null;
      }
      try {
        admins.insert(c, DEFAULT_USERNAME, hash, salt);
      } catch (SQLException e) {
        // 동시에 두 곳에서 만들면 한쪽은 UNIQUE에 걸립니다. 이미 만들어졌으니 목적은 이룬 것입니다.
        if (e.getErrorCode() != DUPLICATE_KEY) {
          throw e;
        }
      }
      return null;
    });
  }

  private static String requireUsername(String raw) {
    try {
      return Inputs.requireText("아이디", raw, MAX_USERNAME);
    } catch (ValidationException e) {
      throw new ValidationException("username", e.getMessage(), e);
    }
  }

  private static void requireNewPassword(char[] pw) {
    if (pw == null || pw.length < MIN_PASSWORD || pw.length > MAX_PASSWORD) {
      throw new ValidationException(
          "password", "비밀번호는 " + MIN_PASSWORD + "자 이상 " + MAX_PASSWORD + "자 이하로 입력해 주세요");
    }
  }

  /** 잠겨 있으면 남은 초와 함께 AuthException을 던집니다. 잠금이 끝났으면 기록을 지워 다시 5번의 기회를 줍니다. */
  private void checkLock(String key) {
    LocalDateTime now = clock.now();
    synchronized (attempts) {
      Attempts a = attempts.get(key);
      if (a == null || a.lockedUntil == null) {
        return;
      }
      if (now.isBefore(a.lockedUntil)) {
        throw locked(Duration.between(now, a.lockedUntil));
      }
      attempts.remove(key);
    }
  }

  /** 실패를 기록하고 던질 예외를 돌려줍니다. 5회째 실패이면 잠그고 잠금 예외를 돌려줍니다. */
  private AuthException recordFailure(String key) {
    LocalDateTime now = clock.now();
    synchronized (attempts) {
      // 없는 아이디는 공격자가 마음대로 만들 수 있으므로, 실패할 때마다 오래된 기록을 지워 맵이 끝없이 커지지 않게 합니다.
      attempts.values().removeIf(old -> old.isStale(now));
      Attempts a = attempts.computeIfAbsent(key, k -> new Attempts());
      a.failures++;
      a.lastFailure = now;
      if (a.failures >= MAX_FAILURES) {
        a.failures = 0;
        a.lockedUntil = now.plus(LOCK_DURATION);
        return locked(LOCK_DURATION);
      }
      return new AuthException(GENERIC_FAILURE, 0);
    }
  }

  /**
   * 실패 기록을 들고 있는 아이디 수를 돌려줍니다. 기록 정리를 확인하는 테스트와 진단에 씁니다.
   *
   * @return 기록 중인 아이디 수
   */
  public int trackedUsernames() {
    synchronized (attempts) {
      return attempts.size();
    }
  }

  private static AuthException locked(Duration left) {
    // 남은 시간을 초 단위로 올림해 0초로 보이지 않게 합니다.
    long seconds = Math.max(1, (left.toMillis() + 999) / 1000);
    return new AuthException("로그인에 여러 번 실패해 잠겼습니다. " + seconds + "초 뒤에 다시 시도해 주세요", seconds);
  }

  private static void wipe(char[] pw) {
    if (pw != null) {
      Arrays.fill(pw, '\0');
    }
  }
}
