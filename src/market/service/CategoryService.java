package market.service;

import java.util.List;
import market.domain.Category;

/** 카테고리 관리(A07). */
public interface CategoryService {
  /** 카테고리를 만듭니다. 이름이 겹치면(대소문자 무시) ValidationException(field="name")입니다. */
  Category create(String name);

  /** 이름을 바꿉니다. */
  Category rename(int id, String name);

  /** 카테고리를 삭제합니다. 상품이 있으면 ConflictException입니다. */
  void delete(int id);

  /** 모든 카테고리를 돌려줍니다. */
  List<Category> list();
}
