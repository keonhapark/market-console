package market.service.impl;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import market.dao.CustomerDao;
import market.dao.OrderDao;
import market.dao.ProductDao;
import market.db.Tx;
import market.domain.Order;
import market.domain.OrderItem;
import market.domain.OrderLine;
import market.domain.OrderQuery;
import market.domain.OrderStatus;
import market.domain.Product;
import market.error.InsufficientStockException;
import market.error.NotFoundException;
import market.error.Shortage;
import market.error.ValidationException;
import market.event.EventBus;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.service.OrderService;
import market.util.Clock;

/**
 * 주문 처리 구현입니다(A08, A12, 설계 문서 6.4).
 *
 * <p>교착을 막기 위해 재고를 잠그거나 바꾸는 순서는 항상 product_id 오름차순입니다. 주문 취소·상태 변경은 먼저 주문 행을 잠근
 * 뒤(JdbcOrderDao.findById) 상품을 오름차순으로 잠급니다.
 */
public final class OrderServiceImpl implements OrderService {
  /** 한 주문의 최대 줄 수. */
  static final int MAX_LINES = 50;

  /** 한 상품의 최대 주문 수량(Inputs.parseQuantity와 같은 상한). */
  static final int MAX_QUANTITY = 1_000_000;

  /** orders.total_amount DECIMAL(12,2)의 최댓값. */
  static final BigDecimal MAX_TOTAL = new BigDecimal("9999999999.99");

  /** 검색 결과의 최대 건수. */
  static final int MAX_LIMIT = 100_000;

  private final Tx tx;
  private final OrderDao orders;
  private final ProductDao products;
  private final CustomerDao customers;
  private final EventBus bus;
  private final Clock clock;

  /**
   * 주문 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param orders 주문 DAO
   * @param products 상품 DAO(재고 잠금·증감)
   * @param customers 고객 DAO(존재 확인)
   * @param bus 이벤트 버스
   * @param clock 주문 시각 공급자
   */
  public OrderServiceImpl(
      Tx tx,
      OrderDao orders,
      ProductDao products,
      CustomerDao customers,
      EventBus bus,
      Clock clock) {
    this.tx = tx;
    this.orders = orders;
    this.products = products;
    this.customers = customers;
    this.bus = bus;
    this.clock = clock;
  }

  @Override
  public Order place(int customerId, List<OrderLine> lines) {
    SortedMap<Integer, Integer> wanted = mergeLines(lines);
    LocalDateTime at = clock.now().truncatedTo(ChronoUnit.SECONDS);
    Order placed = tx.write(c -> placeIn(c, customerId, wanted, at));
    bus.publish(new OrdersChanged());
    bus.publish(new ProductsChanged());
    return placed;
  }

  /** 6.4 절차의 2~4단계입니다. 잠금을 먼저 잡고 나서 읽어야 이후 일반 SELECT가 잠근 뒤의 최신 값을 봅니다. */
  private Order placeIn(
      Connection c, int customerId, SortedMap<Integer, Integer> wanted, LocalDateTime at)
      throws SQLException {
    List<Integer> ids = new ArrayList<>(wanted.keySet());
    Map<Integer, Integer> stocks = products.lockStocks(c, ids);
    for (int id : ids) {
      if (!stocks.containsKey(id)) {
        throw new ValidationException("productId", "상품 #" + id + "을(를) 찾을 수 없습니다");
      }
    }
    if (customers.findById(c, customerId).isEmpty()) {
      throw new ValidationException("customerId", "고객 #" + customerId + "을(를) 찾을 수 없습니다");
    }

    List<Shortage> shortages = new ArrayList<>();
    Map<Integer, Product> rows = new TreeMap<>();
    BigDecimal total = BigDecimal.ZERO;
    for (Map.Entry<Integer, Integer> e : wanted.entrySet()) {
      Product p = products.findById(c, e.getKey()).orElseThrow();
      rows.put(p.id(), p);
      int available = stocks.get(p.id());
      if (available < e.getValue()) {
        shortages.add(new Shortage(p.id(), p.name(), e.getValue(), available));
      }
      total = total.add(p.price().multiply(BigDecimal.valueOf(e.getValue())));
    }
    if (!shortages.isEmpty()) {
      throw new InsufficientStockException(shortages);
    }
    if (total.compareTo(MAX_TOTAL) > 0) {
      throw new ValidationException("total", "주문 합계가 너무 큽니다. 수량을 줄여 주세요");
    }

    int orderId = orders.insertOrder(c, customerId, at, OrderStatus.PAID, total);
    for (Map.Entry<Integer, Integer> e : wanted.entrySet()) {
      Product p = rows.get(e.getKey());
      products.addStock(c, p.id(), -e.getValue());
      orders.insertItem(c, orderId, p.id(), e.getValue(), p.price());
    }
    return orders.findById(c, orderId).orElseThrow();
  }

  /** 줄을 검증하고 같은 상품을 합쳐 product_id 오름차순 맵으로 돌려줍니다. */
  private static SortedMap<Integer, Integer> mergeLines(List<OrderLine> lines) {
    if (lines == null || lines.isEmpty()) {
      throw new ValidationException("lines", "주문할 상품을 1개 이상 넣어 주세요");
    }
    if (lines.size() > MAX_LINES) {
      throw new ValidationException("lines", "한 주문에는 상품을 " + MAX_LINES + "줄까지 넣을 수 있습니다");
    }
    SortedMap<Integer, Integer> merged = new TreeMap<>();
    for (OrderLine line : lines) {
      if (line == null || line.productId() < 1) {
        throw new ValidationException("productId", "상품을 골라 주세요");
      }
      if (line.quantity() < 1) {
        throw new ValidationException("quantity", "수량은 1 이상이어야 합니다");
      }
      long sum = (long) merged.getOrDefault(line.productId(), 0) + line.quantity();
      if (sum > MAX_QUANTITY) {
        throw new ValidationException("quantity", "한 상품의 수량은 1,000,000 이하여야 합니다");
      }
      merged.put(line.productId(), (int) sum);
    }
    return merged;
  }

  @Override
  public Order cancel(int orderId) {
    Order cancelled = tx.write(c -> cancelIn(c, lockOrder(c, orderId)));
    bus.publish(new OrdersChanged());
    bus.publish(new ProductsChanged());
    return cancelled;
  }

  /** 상태를 CANCELLED로 바꾸고 재고를 product_id 오름차순으로 되돌립니다. 주문 행은 이미 잠겨 있어야 합니다. */
  private Order cancelIn(Connection c, Order o) throws SQLException {
    if (o.status() != OrderStatus.PAID && o.status() != OrderStatus.SHIPPED) {
      throw new ValidationException("status", "'" + o.status().label() + "' 상태의 주문은 취소할 수 없습니다");
    }
    SortedMap<Integer, Long> restore = new TreeMap<>();
    for (OrderItem it : o.items()) {
      restore.merge(it.productId(), (long) it.quantity(), Long::sum);
    }
    Map<Integer, Integer> stocks = products.lockStocks(c, new ArrayList<>(restore.keySet()));
    for (Map.Entry<Integer, Long> e : restore.entrySet()) {
      long next = stocks.getOrDefault(e.getKey(), 0) + e.getValue();
      if (next > Integer.MAX_VALUE) {
        throw new ValidationException("stock", "재고가 허용 범위를 넘어 취소할 수 없습니다");
      }
    }
    for (Map.Entry<Integer, Long> e : restore.entrySet()) {
      products.addStock(c, e.getKey(), e.getValue().intValue());
    }
    orders.updateStatus(c, o.id(), OrderStatus.CANCELLED);
    return orders.findById(c, o.id()).orElseThrow();
  }

  @Override
  public Order changeStatus(int orderId, OrderStatus next) {
    if (next == null) {
      throw new ValidationException("status", "바꿀 상태를 골라 주세요");
    }
    Order changed =
        tx.write(c -> {
          Order o = lockOrder(c, orderId);
          if (next == OrderStatus.CANCELLED) {
            return cancelIn(c, o);
          }
          if (!canMove(o.status(), next)) {
            throw new ValidationException(
                "status", "'" + o.status().label() + "'에서 '" + next.label() + "'(으)로 바꿀 수 없습니다");
          }
          orders.updateStatus(c, orderId, next);
          return orders.findById(c, orderId).orElseThrow();
        });
    bus.publish(new OrdersChanged());
    if (next == OrderStatus.CANCELLED) {
      bus.publish(new ProductsChanged());
    }
    return changed;
  }

  /** 허용 전이: 결제 완료 → 배송 중 → 배송 완료. 취소는 cancelIn에서 따로 판단합니다. */
  private static boolean canMove(OrderStatus from, OrderStatus to) {
    return from == OrderStatus.PAID && to == OrderStatus.SHIPPED
        || from == OrderStatus.SHIPPED && to == OrderStatus.DELIVERED;
  }

  /** 쓰기 트랜잭션 안에서 주문을 잠그고 읽습니다. */
  private Order lockOrder(Connection c, int orderId) throws SQLException {
    return orders.findById(c, orderId).orElseThrow(() -> new NotFoundException("주문", orderId));
  }

  @Override
  public Order get(int id) {
    return tx.read(c -> orders.findById(c, id)).orElseThrow(() -> new NotFoundException("주문", id));
  }

  @Override
  public List<Order> search(OrderQuery q) {
    if (q == null) {
      throw new ValidationException("query", "검색 조건이 없습니다");
    }
    if (q.from() != null && q.to() != null && q.from().isAfter(q.to())) {
      throw new ValidationException("from", "시작일이 종료일보다 늦습니다");
    }
    if (q.limit() < 1 || q.limit() > MAX_LIMIT) {
      throw new ValidationException("limit", "조회 건수는 1 이상 100,000 이하여야 합니다");
    }
    if (q.customerId() != null && q.customerId() < 1) {
      throw new ValidationException("customerId", "고객 ID는 1 이상이어야 합니다");
    }
    return tx.read(c -> orders.search(c, q));
  }
}
