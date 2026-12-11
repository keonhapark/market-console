package market.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import market.service.impl.PasswordHasher;
import org.junit.jupiter.api.Test;

/** PBKDF2 해시 도우미 테스트. 테스트에서는 반복 횟수를 1,000으로 줄입니다. */
class PasswordHasherTest {
  private final PasswordHasher hasher = new PasswordHasher(1_000);

  @Test
  void sameSaltSameHash() {
    byte[] salt = hasher.salt();
    assertArrayEquals(
        hasher.hash("pw-1234".toCharArray(), salt), hasher.hash("pw-1234".toCharArray(), salt));
  }

  @Test
  void differentSaltDifferentHash() {
    byte[] a = hasher.hash("pw-1234".toCharArray(), hasher.salt());
    byte[] b = hasher.hash("pw-1234".toCharArray(), hasher.salt());
    assertFalse(Arrays.equals(a, b));
  }

  @Test
  void matchesCorrect() {
    byte[] salt = hasher.salt();
    byte[] hash = hasher.hash("pw-1234".toCharArray(), salt);
    assertTrue(hasher.matches("pw-1234".toCharArray(), salt, hash));
  }

  @Test
  void rejectsWrong() {
    byte[] salt = hasher.salt();
    byte[] hash = hasher.hash("pw-1234".toCharArray(), salt);
    assertFalse(hasher.matches("pw-1235".toCharArray(), salt, hash));
  }

  @Test
  void saltIs16BytesAndHashIs256Bits() {
    byte[] salt = hasher.salt();
    assertEquals(16, salt.length);
    assertEquals(32, hasher.hash("x".toCharArray(), salt).length);
  }

  @Test
  void iterationCountChangesHash() {
    byte[] salt = hasher.salt();
    byte[] a = new PasswordHasher(1_000).hash("pw".toCharArray(), salt);
    byte[] b = new PasswordHasher(1_001).hash("pw".toCharArray(), salt);
    assertFalse(Arrays.equals(a, b));
  }

  @Test
  void productionIterationsIs600k() {
    assertEquals(600_000, PasswordHasher.PRODUCTION_ITERATIONS);
  }

  @Test
  void rejectsNonPositiveIterations() {
    assertThrows(IllegalArgumentException.class, () -> new PasswordHasher(0));
  }
}
