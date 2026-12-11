package market.domain;

/** 관리자 계정(A14). 비밀번호는 해시와 솔트로만 보관합니다. */
public record Admin(int id, String username, byte[] passwordHash, byte[] salt) {}
