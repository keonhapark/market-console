package market.service;

import java.util.List;
import market.domain.Order;
import market.domain.OrderLine;
import market.domain.OrderQuery;
import market.domain.OrderStatus;

/** 주문 처리(A08, A12). 재고 차감과 주문 저장은 한 트랜잭션입니다. */
public interface OrderService {
  /** 주문을 받습니다. 재고가 모자라면 InsufficientStockException이고 아무것도 바뀌지 않습니다. */
  Order place(int customerId, List<OrderLine> lines);

  /** 주문을 취소하고 재고를 되돌립니다. */
  Order cancel(int orderId);

  /** 주문 상태를 다음 단계로 바꿉니다. 허용되지 않는 전이는 ConflictException입니다. */
  Order changeStatus(int orderId, OrderStatus next);

  /** ID로 주문을 가져옵니다. */
  Order get(int id);

  /** 조건으로 주문을 검색합니다. */
  List<Order> search(OrderQuery q);
}
