package market.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import market.domain.CategoryStats;
import market.domain.Product;
import market.domain.ProductDraft;
import market.domain.ProductQuery;
import market.domain.ProductStats;

/** 상품 테이블 접근(A01~A07). 모든 메서드는 호출자가 준 연결을 쓰고 닫지 않습니다. */
public interface ProductDao {
  /**
   * 상품을 추가하고 새 ID를 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  int insert(Connection c, ProductDraft d) throws SQLException;

  /**
   * 가격과 재고를 바꿉니다. 재고를 조건 없이 덮어쓰므로 호출자가 먼저 lockStocks로 잠가야 합니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean updatePriceAndStock(Connection c, int id, BigDecimal price, int stock)
      throws SQLException;

  /**
   * 재고가 expectedStock과 같을 때만 가격과 재고를 바꿉니다(WHERE id = ? AND stock = ?). 대상이 없거나 그사이 재고가 바뀌었으면
   * false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean updatePriceAndStock(
      Connection c, int id, BigDecimal price, int expectedStock, int newStock) throws SQLException;

  /**
   * 이름과 설명을 바꿉니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean updateDetails(Connection c, int id, String name, String description) throws SQLException;

  /**
   * 모든 항목을 바꿉니다. 재고를 조건 없이 덮어쓰므로 호출자가 먼저 lockStocks로 잠가야 합니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean update(Connection c, int id, ProductDraft d) throws SQLException;

  /**
   * 재고가 expectedStock과 같을 때만 모든 항목을 바꿉니다. 대상이 없거나 그사이 재고가 바뀌었으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean update(Connection c, int id, int expectedStock, ProductDraft d) throws SQLException;

  /**
   * 상품을 삭제합니다. 대상이 없으면 false입니다.
   *
   * @throws SQLException DB 오류
   */
  boolean delete(Connection c, int id) throws SQLException;

  /**
   * ID로 상품을 찾습니다.
   *
   * @throws SQLException DB 오류
   */
  Optional<Product> findById(Connection c, int id) throws SQLException;

  /**
   * 조건으로 상품을 검색합니다. 정렬 열은 ProductSort로만 받습니다.
   *
   * @throws SQLException DB 오류
   */
  List<Product> search(Connection c, ProductQuery q) throws SQLException;

  /**
   * ID 오름차순으로 SELECT … FOR UPDATE 해 재고를 잠그고 ID별 재고를 돌려줍니다. 없는 ID는 맵에 없습니다.
   *
   * @throws SQLException DB 오류
   */
  Map<Integer, Integer> lockStocks(Connection c, List<Integer> sortedIds) throws SQLException;

  /**
   * 재고를 delta만큼 더합니다(음수면 차감).
   *
   * @throws SQLException DB 오류
   */
  void addStock(Connection c, int id, int delta) throws SQLException;

  /**
   * 주문 상세나 입고 내역이 이 상품을 참조하는지 확인합니다.
   *
   * @throws SQLException DB 오류
   */
  boolean isReferenced(Connection c, int id) throws SQLException;

  /**
   * 전체 상품 통계를 계산합니다. 상품이 없으면 0으로 채웁니다.
   *
   * @throws SQLException DB 오류
   */
  ProductStats stats(Connection c) throws SQLException;

  /**
   * 카테고리별 통계를 계산합니다. 카테고리 없는 상품은 '미분류'로 묶습니다.
   *
   * @throws SQLException DB 오류
   */
  List<CategoryStats> statsByCategory(Connection c) throws SQLException;
}
