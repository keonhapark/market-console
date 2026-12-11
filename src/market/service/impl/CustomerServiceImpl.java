package market.service.impl;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;
import java.util.regex.Pattern;
import market.dao.CustomerDao;
import market.db.Tx;
import market.domain.Customer;
import market.domain.CustomerDraft;
import market.error.ConflictException;
import market.error.NotFoundException;
import market.error.ValidationException;
import market.event.CustomersChanged;
import market.event.EventBus;
import market.service.CustomerService;
import market.util.Inputs;

/** 고객 관리(A11). 입력을 검증한 뒤 하나의 트랜잭션에서 DAO를 호출하고, 쓰기에 성공하면 CustomersChanged를 발행합니다. */
public final class CustomerServiceImpl implements CustomerService {
  private static final String ENTITY = "고객";

  /** 검색 결과 최대 행 수. */
  static final int SEARCH_LIMIT = 500;

  /** MySQL 중복 키 오류 코드. */
  private static final int ER_DUP_ENTRY = 1062;

  /** MySQL 외래키 참조 중 삭제 오류 코드. */
  private static final int ER_ROW_IS_REFERENCED = 1451;

  private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

  /** 01x-xxxx-xxxx 또는 숫자만 10~11자리. */
  private static final Pattern PHONE = Pattern.compile("01\\d-\\d{4}-\\d{4}|\\d{10,11}");

  private final Tx tx;
  private final CustomerDao dao;
  private final EventBus bus;

  /**
   * 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param dao 고객 DAO
   * @param bus 변경 알림을 보낼 이벤트 버스
   */
  public CustomerServiceImpl(Tx tx, CustomerDao dao, EventBus bus) {
    this.tx = tx;
    this.dao = dao;
    this.bus = bus;
  }

  @Override
  public Customer create(CustomerDraft d) {
    CustomerDraft v = validate(d);
    Customer created =
        tx.write(c -> {
          int id = uniqueEmail(() -> dao.insert(c, v));
          return dao.findById(c, id).orElseThrow(() -> new NotFoundException(ENTITY, id));
        });
    bus.publish(new CustomersChanged());
    return created;
  }

  @Override
  public Customer update(int id, CustomerDraft d) {
    CustomerDraft v = validate(d);
    Customer updated =
        tx.write(c -> {
          if (!uniqueEmail(() -> dao.update(c, id, v))) {
            throw new NotFoundException(ENTITY, id);
          }
          return dao.findById(c, id).orElseThrow(() -> new NotFoundException(ENTITY, id));
        });
    bus.publish(new CustomersChanged());
    return updated;
  }

  @Override
  public void delete(int id) {
    tx.write(c -> {
      if (dao.findById(c, id).isEmpty()) {
        throw new NotFoundException(ENTITY, id);
      }
      if (dao.hasOrders(c, id)) {
        throw new ConflictException("주문 이력이 있는 고객은 삭제할 수 없습니다");
      }
      try {
        return dao.delete(c, id);
      } catch (SQLIntegrityConstraintViolationException e) {
        // 검사 뒤 다른 연결이 주문을 넣은 경우 외래키(RESTRICT)가 막습니다.
        if (e.getErrorCode() == ER_ROW_IS_REFERENCED) {
          throw conflict(e);
        }
        throw e;
      }
    });
    bus.publish(new CustomersChanged());
  }

  @Override
  public Customer get(int id) {
    return tx.read(c -> dao.findById(c, id)).orElseThrow(() -> new NotFoundException(ENTITY, id));
  }

  @Override
  public List<Customer> search(String keyword) {
    String k = keyword == null ? "" : keyword.strip();
    if (k.isEmpty()) {
      return list();
    }
    return List.copyOf(tx.read(c -> dao.search(c, k, SEARCH_LIMIT)));
  }

  @Override
  public List<Customer> list() {
    return List.copyOf(tx.read(dao::findAll));
  }

  /** 이름·이메일·전화번호·주소를 검증하고 다듬은 값을 돌려줍니다. */
  private static CustomerDraft validate(CustomerDraft d) {
    if (d == null) {
      throw new ValidationException("name", "고객 정보를 입력해 주세요");
    }
    String name = Inputs.requireText("name", d.name(), 50);
    String email = Inputs.requireText("email", d.email(), 100);
    if (!EMAIL.matcher(email).matches()) {
      throw new ValidationException("email", "이메일 형식이 올바르지 않습니다 (예: name@example.com)");
    }
    String phone = Inputs.optionalText("phone", d.phone(), 20);
    if (phone != null && !PHONE.matcher(phone).matches()) {
      throw new ValidationException("phone", "전화번호는 010-1234-5678 형식이나 숫자 10~11자리로 입력해 주세요");
    }
    String address = Inputs.optionalText("address", d.address(), 200);
    return new CustomerDraft(name, email, phone, address);
  }

  /** 이메일 UNIQUE 위반(대소문자 무시)을 입력칸을 짚는 ValidationException으로 바꿉니다. */
  private static <T> T uniqueEmail(SqlWork0<T> work) throws SQLException {
    try {
      return work.run();
    } catch (SQLIntegrityConstraintViolationException e) {
      if (e.getErrorCode() == ER_DUP_ENTRY) {
        ValidationException ex = new ValidationException("email", "이미 등록된 이메일입니다");
        ex.initCause(e);
        throw ex;
      }
      throw e;
    }
  }

  private static ConflictException conflict(SQLException e) {
    ConflictException ex = new ConflictException("주문 이력이 있는 고객은 삭제할 수 없습니다");
    ex.initCause(e);
    return ex;
  }

  /** 연결을 이미 잡은 상태에서 실행하는 SQL 작업. */
  @FunctionalInterface
  private interface SqlWork0<T> {
    T run() throws SQLException;
  }
}
