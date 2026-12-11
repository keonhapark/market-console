package market.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;
import market.domain.Admin;

/** 관리자 계정 테이블 접근(A14). 모든 메서드는 호출자가 준 연결을 쓰고 닫지 않습니다. */
public interface AdminDao {
  /**
   * 아이디로 관리자를 찾습니다.
   *
   * @throws SQLException DB 오류
   */
  Optional<Admin> findByUsername(Connection c, String u) throws SQLException;

  /**
   * 관리자를 추가하고 새 ID를 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  int insert(Connection c, String u, byte[] hash, byte[] salt) throws SQLException;

  /**
   * 비밀번호 해시와 솔트를 바꿉니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean updatePassword(Connection c, int id, byte[] hash, byte[] salt) throws SQLException;

  /**
   * 관리자 수를 셉니다.
   *
   * @throws SQLException DB 오류
   */
  int count(Connection c) throws SQLException;
}
