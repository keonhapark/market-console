package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import market.domain.Risk;
import market.domain.StockForecast;
import market.domain.StockIn;
import market.domain.StockInStatus;
import market.error.NotFoundException;
import market.error.ValidationException;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.testsupport.W2Fixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 입고 서비스(A09, C1 일괄 발주) 테스트. 계획의 W2 입력 사례 표와 같은 이름을 씁니다. */
@Tag("db")
class StockInServiceTest {
  private W2Fixture f;
  private LocalDate today;

  @BeforeEach
  void setUp() {
    f = new W2Fixture();
    today = W2Fixture.START.toLocalDate();
  }

  private static StockForecast forecast(int productId, int recommended) {
    return new StockForecast(
        productId, "p" + productId, 0, 1.0, 0.0, 0, recommended, Risk.CRITICAL);
  }

  @Test
  void receiveAddsStock() {
    int p = f.product("텀블러", "1000.00", 5);
    StockIn planned = f.stockIns.plan(p, 20, today.plusDays(3), "정기 입고");
    assertEquals(StockInStatus.PLANNED, planned.status());
    assertNull(planned.receivedAt());
    assertEquals(W2Fixture.START, planned.createdAt());
    f.clock.advance(Duration.ofHours(5));
    f.events.clear();

    StockIn received = f.stockIns.receive(planned.id());

    assertEquals(25, f.stock(p));
    assertEquals(StockInStatus.RECEIVED, received.status());
    assertEquals(W2Fixture.START.plusHours(5), received.receivedAt());
    assertEquals(1, f.eventCount(StockInsChanged.class));
    assertEquals(1, f.eventCount(ProductsChanged.class));
  }

  @Test
  void receiveTwiceRejected() {
    int p = f.product("텀블러", "1000.00", 5);
    StockIn planned = f.stockIns.plan(p, 20, today, null);
    f.stockIns.receive(planned.id());

    ValidationException e =
        assertThrows(ValidationException.class, () -> f.stockIns.receive(planned.id()));

    assertEquals("status", e.field());
    assertEquals(25, f.stock(p));
  }

  @Test
  void planRejectsZero() {
    int p = f.product("텀블러", "1000.00", 5);

    ValidationException e =
        assertThrows(ValidationException.class, () -> f.stockIns.plan(p, 0, today, null));

    assertEquals("quantity", e.field());
    assertEquals(0, f.count("stock_ins"));
  }

  @Test
  void planAllSkipsZero() {
    int a = f.productWithLeadTime("A", "1000.00", 0, 2);
    int b = f.productWithLeadTime("B", "1000.00", 0, 5);
    int c = f.productWithLeadTime("C", "1000.00", 0, 1);
    f.events.clear();

    // 순서를 섞어 넣어도 product_id 오름차순으로 등록합니다.
    int n = f.stockIns.planAll(List.of(forecast(c, 7), forecast(b, 0), forecast(a, 12)));

    assertEquals(2, n);
    List<StockIn> rows = f.stockIns.list(StockInStatus.PLANNED);
    assertEquals(2, rows.size());
    rows = rows.stream().sorted(Comparator.comparingInt(StockIn::productId)).toList();
    assertEquals(a, rows.get(0).productId());
    assertEquals(12, rows.get(0).quantity());
    assertEquals(today.plusDays(2), rows.get(0).expectedDate());
    assertEquals("재고 예측 발주 제안", rows.get(0).memo());
    assertEquals(c, rows.get(1).productId());
    assertEquals(7, rows.get(1).quantity());
    assertEquals(today.plusDays(1), rows.get(1).expectedDate());
    assertTrue(rows.get(0).id() < rows.get(1).id());
    assertEquals(1, f.eventCount(StockInsChanged.class));
  }

  // ---- 표 밖의 경계 사례 ----

  @Test
  void planUnknownProduct() {
    ValidationException e =
        assertThrows(ValidationException.class, () -> f.stockIns.plan(999, 5, today, null));
    assertEquals("productId", e.field());
  }

  @Test
  void planRejectsOverMaxQuantity() {
    int p = f.product("텀블러", "1000.00", 5);
    ValidationException e =
        assertThrows(ValidationException.class, () -> f.stockIns.plan(p, 1_000_001, today, null));
    assertEquals("quantity", e.field());
  }

  @Test
  void planRejectsTooLongMemo() {
    int p = f.product("텀블러", "1000.00", 5);
    String memo = "가".repeat(201);
    ValidationException e =
        assertThrows(ValidationException.class, () -> f.stockIns.plan(p, 5, today, memo));
    assertEquals("memo", e.field());
  }

  @Test
  void planRejectsDateOutOfDbRange() {
    int p = f.product("텀블러", "1000.00", 5);
    LocalDate far = LocalDate.of(10_000, 1, 1);
    ValidationException e =
        assertThrows(ValidationException.class, () -> f.stockIns.plan(p, 5, far, null));
    assertEquals("expected", e.field());
    assertEquals(0, f.count("stock_ins"));
  }

  @Test
  void planAllRejectsLeadTimeBeyondDateRange() {
    int p = f.productWithLeadTime("A", "1000.00", 0, 3_000_000);
    ValidationException e =
        assertThrows(ValidationException.class, () -> f.stockIns.planAll(List.of(forecast(p, 3))));
    assertEquals("expected", e.field());
    assertEquals(0, f.count("stock_ins"));
  }

  @Test
  void receiveMissingIsNotFound() {
    assertThrows(NotFoundException.class, () -> f.stockIns.receive(999));
  }

  @Test
  void planAllEmptyReturnsZero() {
    assertEquals(0, f.stockIns.planAll(List.of()));
    assertEquals(0, f.eventCount(StockInsChanged.class));
  }

  @Test
  void planAllUnknownProductRollsBackAll() {
    int a = f.product("A", "1000.00", 0);

    ValidationException e =
        assertThrows(
            ValidationException.class,
            () -> f.stockIns.planAll(List.of(forecast(a, 3), forecast(999, 3))));

    assertEquals("productId", e.field());
    assertEquals(0, f.count("stock_ins"));
  }

  @Test
  void listFiltersByStatus() {
    int p = f.product("텀블러", "1000.00", 5);
    StockIn s1 = f.stockIns.plan(p, 1, today, null);
    f.stockIns.plan(p, 2, today, null);
    f.stockIns.receive(s1.id());

    assertEquals(2, f.stockIns.list(null).size());
    assertEquals(1, f.stockIns.list(StockInStatus.PLANNED).size());
    assertEquals(1, f.stockIns.list(StockInStatus.RECEIVED).size());
    assertEquals("텀블러", f.stockIns.list(null).get(0).productName());
  }

  @Test
  void concurrentReceiveAddsOnce() throws Exception {
    int p = f.product("텀블러", "1000.00", 0);
    StockIn planned = f.stockIns.plan(p, 20, today, null);
    AtomicInteger ok = new AtomicInteger();
    AtomicInteger rejected = new AtomicInteger();
    Callable<Void> receive =
        () -> {
          try {
            f.stockIns.receive(planned.id());
            ok.incrementAndGet();
          } catch (ValidationException e) {
            rejected.incrementAndGet();
          }
          return null;
        };

    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      for (Future<Void> fu : pool.invokeAll(List.of(receive, receive))) {
        fu.get();
      }
    } finally {
      pool.shutdownNow();
    }

    assertEquals(1, ok.get());
    assertEquals(1, rejected.get());
    assertEquals(20, f.stock(p));
  }
}
