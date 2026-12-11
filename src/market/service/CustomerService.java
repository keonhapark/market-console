package market.service;

import java.util.List;
import market.domain.Customer;
import market.domain.CustomerDraft;

/** 고객 관리(A11). */
public interface CustomerService {
  /** 고객을 등록합니다. 이메일이 겹치면(대소문자 무시) ValidationException(field "email")입니다. */
  Customer create(CustomerDraft d);

  /** 고객 정보를 바꿉니다. */
  Customer update(int id, CustomerDraft d);

  /** 고객을 삭제합니다. 주문이 있으면 ConflictException입니다. */
  void delete(int id);

  /** ID로 고객을 가져옵니다. */
  Customer get(int id);

  /** 이름·이메일·전화번호로 고객을 찾습니다. */
  List<Customer> search(String keyword);

  /** 모든 고객을 돌려줍니다. */
  List<Customer> list();
}
