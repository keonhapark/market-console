package market.service;

import market.domain.Admin;

/** 관리자 로그인(A14). 비밀번호는 PBKDF2 해시로만 저장합니다. */
public interface AuthService {
  /** 로그인합니다. 실패하면 AuthException이고, 5회 연속 실패하면 30초 잠급니다. password 배열은 호출 후 지웁니다. */
  Admin login(String username, char[] password);

  /** 관리자를 만듭니다. */
  void createAdmin(String username, char[] password);

  /** 관리자가 한 명도 없으면 기본 계정을 만듭니다. */
  void ensureDefaultAdmin();
}
