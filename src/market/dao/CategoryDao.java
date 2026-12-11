package market.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import market.domain.Category;

/** 카테고리 테이블 접근(A07). 모든 메서드는 호출자가 준 연결을 쓰고 닫지 않습니다. */
public interface CategoryDao {
  /**
   * 카테고리를 추가하고 새 ID를 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  int insert(Connection c, String name) throws SQLException;

  /**
   * 이름을 바꿉니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean rename(Connection c, int id, String name) throws SQLException;

  /**
   * 카테고리를 삭제합니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean delete(Connection c, int id) throws SQLException;

  /**
   * 모든 카테고리를 이름순으로 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  List<Category> findAll(Connection c) throws SQLException;

  /**
   * ID로 카테고리를 찾습니다.
   *
   * @throws SQLException DB 오류
   */
  Optional<Category> findById(Connection c, int id) throws SQLException;
}
