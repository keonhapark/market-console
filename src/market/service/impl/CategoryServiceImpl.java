package market.service.impl;

import java.sql.SQLException;
import java.util.List;
import market.dao.CategoryDao;
import market.db.Tx;
import market.domain.Category;
import market.error.ConflictException;
import market.error.NotFoundException;
import market.error.ValidationException;
import market.event.CategoriesChanged;
import market.event.EventBus;
import market.service.CategoryService;
import market.util.Inputs;

/**
 * 카테고리 관리 서비스 구현입니다. 이름 중복(대소문자 무시)은 ValidationException(field="name"), 상품이 있는 카테고리 삭제는
 * ConflictException입니다.
 */
public final class CategoryServiceImpl implements CategoryService {
  private static final String ENTITY = "카테고리";
  private static final int NAME_MAX = 50;

  /** MySQL 중복 키 오류 코드입니다. */
  private static final int ER_DUP_ENTRY = 1062;

  /** MySQL 외래키 위반(자식 행이 참조 중) 오류 코드입니다. */
  private static final int ER_ROW_IS_REFERENCED = 1451;

  private final Tx tx;
  private final CategoryDao categories;
  private final EventBus bus;

  /**
   * 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param categories 카테고리 DAO
   * @param bus 이벤트 버스
   */
  public CategoryServiceImpl(Tx tx, CategoryDao categories, EventBus bus) {
    this.tx = tx;
    this.categories = categories;
    this.bus = bus;
  }

  @Override
  public Category create(String name) {
    String n = requireName(name);
    Category result =
        tx.write(c -> {
          int id;
          try {
            id = categories.insert(c, n);
          } catch (SQLException e) {
            throw duplicateOr(e);
          }
          return categories.findById(c, id).orElseThrow(() -> new NotFoundException(ENTITY, id));
        });
    bus.publish(new CategoriesChanged());
    return result;
  }

  @Override
  public Category rename(int id, String name) {
    String n = requireName(name);
    Category result =
        tx.write(c -> {
          boolean found;
          try {
            found = categories.rename(c, id, n);
          } catch (SQLException e) {
            throw duplicateOr(e);
          }
          if (!found) {
            throw new NotFoundException(ENTITY, id);
          }
          return categories.findById(c, id).orElseThrow(() -> new NotFoundException(ENTITY, id));
        });
    bus.publish(new CategoriesChanged());
    return result;
  }

  @Override
  public void delete(int id) {
    tx.write(c -> {
      Category cat =
          categories.findById(c, id).orElseThrow(() -> new NotFoundException(ENTITY, id));
      if (cat.productCount() > 0) {
        throw new ConflictException(inUseMessage(cat.productCount()));
      }
      try {
        categories.delete(c, id);
      } catch (SQLException e) {
        // 확인한 뒤 다른 곳에서 이 카테고리에 상품을 넣었으면 외래키가 막습니다.
        if (e.getErrorCode() == ER_ROW_IS_REFERENCED) {
          // ConflictException에는 원인 인자가 없고, FK 오류 원문은 사용자에게 보일 필요가 없습니다.
          throw new ConflictException(inUseMessage(1)); // NOPMD: 원인 인자 없음
        }
        throw e;
      }
      return null;
    });
    bus.publish(new CategoriesChanged());
  }

  @Override
  public List<Category> list() {
    return tx.read(categories::findAll);
  }

  private static String requireName(String raw) {
    try {
      return Inputs.requireText("카테고리 이름", raw, NAME_MAX);
    } catch (ValidationException e) {
      throw new ValidationException("name", e.getMessage(), e);
    }
  }

  private static String inUseMessage(int count) {
    return "상품이 " + count + "개 있는 카테고리는 삭제할 수 없습니다. 상품의 카테고리를 먼저 바꿔 주세요";
  }

  /** 중복 키 오류면 이름 입력 오류로 바꾸고, 아니면 원래 예외를 그대로 돌려줍니다. */
  private static SQLException duplicateOr(SQLException e) {
    if (e.getErrorCode() == ER_DUP_ENTRY) {
      throw new ValidationException("name", "같은 이름의 카테고리가 이미 있습니다", e);
    }
    return e;
  }
}
