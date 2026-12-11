package market.domain;

import java.math.BigDecimal;

/** 상품 검색 조건(A01~A04, A07). null 또는 false인 조건은 적용하지 않습니다. */
public record ProductQuery(
    String nameLike,
    BigDecimal minPrice,
    BigDecimal maxPrice,
    Integer maxStock,
    boolean belowSafetyStock,
    Integer categoryId,
    ProductSort sort,
    boolean ascending) {

  /**
   * 조건 없이 ID 오름차순으로 전체를 조회하는 검색 조건을 만듭니다.
   *
   * @return 전체 조회 조건
   */
  public static ProductQuery all() {
    return new ProductQuery(null, null, null, null, false, null, ProductSort.ID, true);
  }
}
