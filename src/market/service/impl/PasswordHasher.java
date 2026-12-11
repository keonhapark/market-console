package market.service.impl;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** 관리자 비밀번호를 PBKDF2WithHmacSHA256(256비트)으로 해시합니다(A14). 솔트는 16바이트 SecureRandom입니다. */
public final class PasswordHasher {
  /** 운영 반복 횟수(OWASP 2023 권고값). 테스트에서는 1,000을 씁니다. */
  public static final int PRODUCTION_ITERATIONS = 600_000;

  private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
  private static final int SALT_BYTES = 16;
  private static final int KEY_BITS = 256;

  private final int iterations;
  private final SecureRandom random = new SecureRandom();

  /**
   * 해시 도우미를 만듭니다.
   *
   * @param iterations PBKDF2 반복 횟수(1 이상)
   */
  public PasswordHasher(int iterations) {
    if (iterations < 1) {
      throw new IllegalArgumentException("반복 횟수는 1 이상이어야 합니다: " + iterations);
    }
    this.iterations = iterations;
  }

  /**
   * 새 솔트를 만듭니다.
   *
   * @return 16바이트 무작위 솔트
   */
  public byte[] salt() {
    byte[] s = new byte[SALT_BYTES];
    random.nextBytes(s);
    return s;
  }

  /**
   * 비밀번호를 해시합니다. 인자 배열은 지우지 않으므로 호출자가 지웁니다.
   *
   * @param pw 비밀번호
   * @param salt 솔트
   * @return 32바이트 해시
   */
  public byte[] hash(char[] pw, byte[] salt) {
    PBEKeySpec spec = new PBEKeySpec(pw, salt, iterations, KEY_BITS);
    try {
      byte[] encoded = SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
      return Arrays.copyOf(encoded, encoded.length);
    } catch (GeneralSecurityException e) {
      // JDK 표준 알고리즘이라 정상 JDK에서는 일어나지 않습니다.
      throw new IllegalStateException(ALGORITHM + "를 쓸 수 없습니다", e);
    } finally {
      // PBEKeySpec이 복사해 둔 비밀번호 사본을 지웁니다.
      spec.clearPassword();
    }
  }

  /**
   * 비밀번호가 저장된 해시와 같은지 확인합니다. 비교는 상수 시간(MessageDigest.isEqual)입니다.
   *
   * @param pw 입력 비밀번호
   * @param salt 저장된 솔트
   * @param hash 저장된 해시
   * @return 같으면 true
   */
  public boolean matches(char[] pw, byte[] salt, byte[] hash) {
    return MessageDigest.isEqual(hash(pw, salt), hash);
  }
}
