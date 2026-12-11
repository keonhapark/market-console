package market.service;

import java.math.BigDecimal;
import java.util.List;
import market.domain.Product;
import market.domain.ProductDraft;
import market.domain.ProductQuery;

/** 상품 관리(A01~A04, A06, 기존 콘솔 기능). */
public interface ProductService {
  /** 상품을 등록합니다. */
  Product create(ProductDraft d);

  /** 가격과 재고를 바꿉니다(기존 콘솔 2번 메뉴). */
  Product updatePriceAndStock(int id, BigDecimal price, int stock);

  /** 이름과 설명을 바꿉니다. */
  Product updateDetails(int id, String name, String description);

  /** 모든 항목을 바꿉니다. */
  Product update(int id, ProductDraft d);

  /** 상품을 삭제합니다. 주문·입고에 쓰였으면 ConflictException입니다. */
  void delete(int id);

  /** ID로 상품을 가져옵니다. */
  Product get(int id);

  /** 이름에 keyword가 들어간 상품을 찾습니다(기존 콘솔 4번 메뉴). */
  List<Product> searchByName(String keyword);

  /** 조건으로 상품을 검색합니다. */
  List<Product> search(ProductQuery q);
}
