package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import market.domain.Order;
import market.domain.OrderItem;
import market.domain.OrderLine;
import market.domain.OrderQuery;
import market.domain.OrderStatus;
import market.error.InsufficientStockException;
import market.error.NotFoundException;
import market.error.Shortage;
import market.error.ValidationException;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.testsupport.W2Fixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 주문 서비스(A08, A12) 테스트. 계획의 W2 입력 사례 표와 같은 이름을 씁니다. */
@Tag("db")
class OrderServiceTest {
  private W2Fixture f;
  private int customer;

  @BeforeEach
  void setUp() {
    f = new W2Fixture();
    customer = f.customer("김가상");
  }

  private static BigDecimal money(String v) {
    return new BigDecimal(v);
  }

  @Test
  void placeDeductsStock() {
    int p = f.product("텀블러", "24500.00", 10);

    Order o = f.orders.place(customer, List.of(new OrderLine(p, 3)));

    assertEquals(7, f.stock(p));
    assertEquals(0, money("73500.00").compareTo(o.totalAmount()));
    assertEquals(OrderStatus.PAID, o.status());
    assertEquals(W2Fixture.START, o.orderedAt());
    assertEquals(1, f.eventCount(OrdersChanged.class));
    assertEquals(1, f.eventCount(ProductsChanged.class));
  }

  @Test
  void placeShortageRollsBack() {
    int short2 = f.product("머그", "9000.00", 2);
    int other = f.product("컵받침", "3000.00", 5);

    InsufficientStockException e =
        assertThrows(
            InsufficientStockException.class,
            () ->
                f.orders.place(
                    customer, List.of(new OrderLine(short2, 3), new OrderLine(other, 1))));

    assertEquals(1, e.shortages().size());
    Shortage s = e.shortages().get(0);
    assertEquals(short2, s.productId());
    assertEquals("머그", s.productName());
    assertEquals(3, s.requested());
    assertEquals(2, s.available());
    assertEquals(2, f.stock(short2));
    assertEquals(5, f.stock(other));
    assertEquals(0, f.count("orders"));
    assertEquals(0, f.count("order_items"));
    assertEquals(0, f.events.size());
  }

  @Test
  void placeMergesDuplicateLines() {
    int p = f.product("텀블러", "1000.00", 10);

    Order o = f.orders.place(customer, List.of(new OrderLine(p, 1), new OrderLine(p, 2)));

    assertEquals(1, o.items().size());
    assertEquals(3, o.items().get(0).quantity());
    assertEquals(7, f.stock(p));
  }

  @Test
  void placeRejectsZeroQuantity() {
    int p = f.product("텀블러", "1000.00", 10);

    ValidationException e =
        assertThrows(
            ValidationException.class,
            () -> f.orders.place(customer, List.of(new OrderLine(p, 0))));

    assertEquals("quantity", e.field());
    assertEquals(10, f.stock(p));
  }

  @Test
  void placeRejectsEmpty() {
    ValidationException e =
        assertThrows(ValidationException.class, () -> f.orders.place(customer, List.of()));
    assertEquals("lines", e.field());
  }

  @Test
  void placeUnknownCustomer() {
    int p = f.product("텀블러", "1000.00", 10);

    ValidationException e =
        assertThrows(
            ValidationException.class, () -> f.orders.place(999, List.of(new OrderLine(p, 1))));

    assertEquals("customerId", e.field());
    assertEquals(10, f.stock(p));
    assertEquals(0, f.count("orders"));
  }

  @Test
  void unitPriceFrozen() {
    int p = f.product("텀블러", "24500.00", 10);
    Order o = f.orders.place(customer, List.of(new OrderLine(p, 1)));

    f.setPrice(p, "30000.00");

    Order again = f.orders.get(o.id());
    assertEquals(0, money("24500.00").compareTo(again.items().get(0).unitPrice()));
    assertEquals(0, money("24500.00").compareTo(again.totalAmount()));
  }

  @Test
  void cancelRestoresStock() {
    int a = f.product("텀블러", "1000.00", 10);
    int b = f.product("머그", "2000.00", 5);
    Order o = f.orders.place(customer, List.of(new OrderLine(b, 2), new OrderLine(a, 3)));
    f.events.clear();

    Order cancelled = f.orders.cancel(o.id());

    assertEquals(OrderStatus.CANCELLED, cancelled.status());
    assertEquals(10, f.stock(a));
    assertEquals(5, f.stock(b));
    assertEquals(1, f.eventCount(OrdersChanged.class));
    assertEquals(1, f.eventCount(ProductsChanged.class));
  }

  @Test
  void cancelDeliveredRejected() {
    int p = f.product("텀블러", "1000.00", 10);
    Order o = f.orders.place(customer, List.of(new OrderLine(p, 3)));
    f.forceStatus(o.id(), "DELIVERED");

    ValidationException e = assertThrows(ValidationException.class, () -> f.orders.cancel(o.id()));

    assertEquals("status", e.field());
    assertEquals(7, f.stock(p));
  }

  @Test
  void illegalTransition() {
    int p = f.product("텀블러", "1000.00", 10);
    Order o = f.orders.place(customer, List.of(new OrderLine(p, 1)));

    ValidationException e =
        assertThrows(
            ValidationException.class, () -> f.orders.changeStatus(o.id(), OrderStatus.DELIVERED));

    assertEquals("status", e.field());
    assertEquals(OrderStatus.PAID, f.orders.get(o.id()).status());
  }

  // ---- 표 밖의 경계 사례 ----

  @Test
  void statusFollowsPaidShippedDelivered() {
    int p = f.product("텀블러", "1000.00", 10);
    Order o = f.orders.place(customer, List.of(new OrderLine(p, 1)));

    assertEquals(OrderStatus.SHIPPED, f.orders.changeStatus(o.id(), OrderStatus.SHIPPED).status());
    assertEquals(
        OrderStatus.DELIVERED, f.orders.changeStatus(o.id(), OrderStatus.DELIVERED).status());
    assertThrows(
        ValidationException.class, () -> f.orders.changeStatus(o.id(), OrderStatus.SHIPPED));
  }

  @Test
  void changeStatusToCancelledRestoresStock() {
    int p = f.product("텀블러", "1000.00", 10);
    Order o = f.orders.place(customer, List.of(new OrderLine(p, 4)));
    f.orders.changeStatus(o.id(), OrderStatus.SHIPPED);

    Order c = f.orders.changeStatus(o.id(), OrderStatus.CANCELLED);

    assertEquals(OrderStatus.CANCELLED, c.status());
    assertEquals(10, f.stock(p));
  }

  @Test
  void cancelTwiceRejected() {
    int p = f.product("텀블러", "1000.00", 10);
    Order o = f.orders.place(customer, List.of(new OrderLine(p, 4)));
    f.orders.cancel(o.id());

    ValidationException e = assertThrows(ValidationException.class, () -> f.orders.cancel(o.id()));

    assertEquals("status", e.field());
    assertEquals(10, f.stock(p));
  }

  @Test
  void missingOrderIsNotFound() {
    assertThrows(NotFoundException.class, () -> f.orders.get(999));
    assertThrows(NotFoundException.class, () -> f.orders.cancel(999));
    assertThrows(NotFoundException.class, () -> f.orders.changeStatus(999, OrderStatus.SHIPPED));
  }

  @Test
  void placeUnknownProduct() {
    ValidationException e =
        assertThrows(
            ValidationException.class,
            () -> f.orders.place(customer, List.of(new OrderLine(999, 1))));
    assertEquals("productId", e.field());
    assertEquals(0, f.count("orders"));
  }

  @Test
  void placeRejectsNullLines() {
    ValidationException e =
        assertThrows(ValidationException.class, () -> f.orders.place(customer, null));
    assertEquals("lines", e.field());
  }

  @Test
  void placeRejectsMoreThanFiftyLines() {
    int p = f.product("텀블러", "1000.00", 1000);
    List<OrderLine> lines = new ArrayList<>(Collections.nCopies(51, new OrderLine(p, 1)));

    ValidationException e =
        assertThrows(ValidationException.class, () -> f.orders.place(customer, lines));

    assertEquals("lines", e.field());
  }

  @Test
  void placeRejectsTotalOverDecimalRange() {
    // DECIMAL(12,2)의 최댓값 9,999,999,999.99를 넘는 합계는 DB 오류가 아니라 입력 오류입니다.
    int p = f.product("고가품", "99999999.99", 1000);

    ValidationException e =
        assertThrows(
            ValidationException.class,
            () -> f.orders.place(customer, List.of(new OrderLine(p, 101))));

    assertEquals("total", e.field());
    assertEquals(1000, f.stock(p));
  }

  @Test
  void searchFiltersByStatusAndRange() {
    int p = f.product("텀블러", "1000.00", 100);
    Order first = f.orders.place(customer, List.of(new OrderLine(p, 1)));
    f.clock.advance(Duration.ofDays(2));
    Order second = f.orders.place(customer, List.of(new OrderLine(p, 1)));
    f.orders.cancel(first.id());

    LocalDate day0 = W2Fixture.START.toLocalDate();
    List<Order> all = f.orders.search(new OrderQuery(null, null, null, null, 100));
    List<Order> paid = f.orders.search(new OrderQuery(OrderStatus.PAID, null, null, null, 100));
    List<Order> firstDay = f.orders.search(new OrderQuery(null, day0, day0, customer, 100));

    assertEquals(List.of(second.id(), first.id()), all.stream().map(Order::id).toList());
    assertEquals(List.of(second.id()), paid.stream().map(Order::id).toList());
    assertEquals(List.of(first.id()), firstDay.stream().map(Order::id).toList());
    assertEquals(1, all.get(0).items().size());
    assertEquals("김가상", all.get(0).customerName());
  }

  @Test
  void searchRejectsInvertedRange() {
    LocalDate d = W2Fixture.START.toLocalDate();
    ValidationException e =
        assertThrows(
            ValidationException.class,
            () -> f.orders.search(new OrderQuery(null, d, d.minusDays(1), null, 10)));
    assertEquals("from", e.field());
  }

  @Test
  void searchOnEmptyDbIsEmpty() {
    assertTrue(f.orders.search(new OrderQuery(null, null, null, null, 10)).isEmpty());
  }

  @Test
  void concurrentPlacesKeepStockConsistent() {
    // 여러 스레드가 겹치는 상품을 서로 다른 순서로 주문해도 교착·음수 재고 없이 재고 + 판매량 = 처음 재고여야 합니다.
    int[] ids = {
      f.product("A", "1000.00", 30), f.product("B", "1000.00", 30), f.product("C", "1000.00", 30)
    };
    AtomicInteger soldUnits = new AtomicInteger();
    AtomicInteger seeds = new AtomicInteger();
    Callable<Void> worker =
        () -> {
          Random r = new Random(seeds.incrementAndGet());
          for (int i = 0; i < 15; i++) {
            List<OrderLine> lines = new ArrayList<>();
            for (int id : ids) {
              lines.add(new OrderLine(id, 1 + r.nextInt(2)));
            }
            Collections.shuffle(lines, r);
            try {
              Order o = f.orders.place(customer, lines);
              o.items().forEach(it -> soldUnits.addAndGet(it.quantity()));
            } catch (InsufficientStockException expected) {
              // 재고가 바닥나면 거절되는 것이 정상입니다.
              assertNotNull(expected.shortages());
            }
          }
          return null;
        };

    assertTimeoutPreemptively(
        Duration.ofSeconds(30),
        () -> {
          ExecutorService pool = Executors.newFixedThreadPool(4);
          try {
            List<Future<Void>> futures = pool.invokeAll(Collections.nCopies(4, worker));
            for (Future<Void> fu : futures) {
              fu.get();
            }
          } finally {
            pool.shutdownNow();
          }
        });

    int remaining = 0;
    for (int id : ids) {
      int s = f.stock(id);
      assertTrue(s >= 0);
      remaining += s;
    }
    assertEquals(90, remaining + soldUnits.get());
    int itemsQty =
        f.orders.search(new OrderQuery(null, null, null, null, 10_000)).stream()
            .flatMap(o -> o.items().stream())
            .mapToInt(OrderItem::quantity)
            .sum();
    assertEquals(soldUnits.get(), itemsQty);
  }

  @Test
  void concurrentCancelRestoresOnce() throws Exception {
    // 같은 주문을 두 스레드가 동시에 취소해도 재고는 한 번만 돌아와야 합니다.
    int p = f.product("텀블러", "1000.00", 10);
    Order o = f.orders.place(customer, List.of(new OrderLine(p, 4)));

    ExecutorService pool = Executors.newFixedThreadPool(2);
    AtomicInteger ok = new AtomicInteger();
    AtomicInteger rejected = new AtomicInteger();
    Callable<Void> cancel =
        () -> {
          try {
            f.orders.cancel(o.id());
            ok.incrementAndGet();
          } catch (ValidationException e) {
            rejected.incrementAndGet();
          }
          return null;
        };
    try {
      for (Future<Void> fu : pool.invokeAll(List.of(cancel, cancel))) {
        fu.get();
      }
    } finally {
      pool.shutdownNow();
    }

    assertEquals(1, ok.get());
    assertEquals(1, rejected.get());
    assertEquals(10, f.stock(p));
  }
}
