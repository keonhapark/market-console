package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import market.domain.Order;
import market.domain.OrderLine;
import market.domain.OrderQuery;
import market.domain.OrderStatus;
import market.domain.SimEvent;
import market.error.ConflictException;
import market.error.ValidationException;
import market.service.impl.SimulatorServiceImpl;
import market.testsupport.W2Fixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 주문 시뮬레이터(C2) 테스트. Review Focus 5(실행 중 수정·삭제·종료)를 포함합니다. */
@Tag("db")
class SimulatorServiceTest {
  private W2Fixture f;
  private CountingOrders counting;
  private SimulatorService sim;
  private final List<SimEvent> events = new CopyOnWriteArrayList<>();

  /** place 호출 수를 세는 주문 서비스 감싸개입니다. 시도 수 = 이벤트 수를 확인할 때 씁니다. */
  private static final class CountingOrders implements OrderService {
    private final OrderService target;
    private final AtomicInteger places = new AtomicInteger();

    /** 0보다 크면 place마다 이만큼 멈춰, 처리 중인 주문이 있을 때의 stop()을 시험합니다. */
    private volatile long delayMillis;

    CountingOrders(OrderService target) {
      this.target = target;
    }

    @Override
    public Order place(int customerId, List<OrderLine> lines) {
      places.incrementAndGet();
      if (delayMillis > 0) {
        try {
          TimeUnit.MILLISECONDS.sleep(delayMillis);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw new IllegalStateException("주문 처리 중 인터럽트", e);
        }
      }
      return target.place(customerId, lines);
    }

    @Override
    public Order cancel(int orderId) {
      return target.cancel(orderId);
    }

    @Override
    public Order changeStatus(int orderId, OrderStatus next) {
      return target.changeStatus(orderId, next);
    }

    @Override
    public Order get(int id) {
      return target.get(id);
    }

    @Override
    public List<Order> search(OrderQuery q) {
      return target.search(q);
    }
  }

  @BeforeEach
  void setUp() {
    f = new W2Fixture();
    counting = new CountingOrders(f.orders);
    sim = new SimulatorServiceImpl(counting, f.customerDao, f.productDao, f.tx, f.clock, 42L);
    sim.addListener(events::add);
  }

  @AfterEach
  void tearDown() {
    sim.stop();
  }

  private static void await(BooleanSupplier cond, Duration max) throws InterruptedException {
    long deadline = System.nanoTime() + max.toNanos();
    while (!cond.getAsBoolean()) {
      if (System.nanoTime() > deadline) {
        throw new AssertionError("조건이 " + max.toMillis() + "ms 안에 맞지 않았습니다");
      }
      TimeUnit.MILLISECONDS.sleep(10);
    }
  }

  private static boolean simulatorThreadAlive() {
    return Thread.getAllStackTraces().keySet().stream()
        .anyMatch(t -> t.isAlive() && t.getName().startsWith(SimulatorServiceImpl.THREAD_NAME));
  }

  @Test
  void generatesOrders() throws InterruptedException {
    f.customer("김가상");
    f.product("텀블러", "1000.00", 1000);
    f.product("머그", "2000.00", 1000);

    sim.start(600);
    TimeUnit.SECONDS.sleep(1);
    sim.stop();

    assertTrue(f.count("orders") >= 1, "1초 동안 주문이 1건 이상 생겨야 합니다");
    assertEquals(counting.places.get(), events.size());
    long accepted = events.stream().filter(SimEvent::accepted).count();
    assertEquals(f.count("orders"), accepted);
    SimEvent e = events.get(0);
    assertEquals("김가상", e.customerName());
    assertTrue(e.amount().signum() > 0);
  }

  @Test
  void rejectsWhenOutOfStock() throws InterruptedException {
    f.customer("김가상");
    int p = f.product("품절품", "1000.00", 0);

    sim.start(6000);
    await(() -> events.size() >= 3, Duration.ofSeconds(5));
    sim.stop();

    for (SimEvent e : events) {
      assertFalse(e.accepted());
      assertTrue(e.reason().contains("재고"), e.reason());
    }
    assertEquals(0, f.count("orders"));
    assertEquals(0, f.stock(p));
  }

  @Test
  void stopsWithinTwoSeconds() throws InterruptedException {
    f.customer("김가상");
    f.product("텀블러", "1000.00", 100_000);
    sim.start(6000);
    await(() -> events.size() >= 5, Duration.ofSeconds(5));
    assertTrue(sim.isRunning());

    long t0 = System.nanoTime();
    sim.stop();
    long tookMs = (System.nanoTime() - t0) / 1_000_000;

    assertTrue(tookMs < 2000, "stop()이 " + tookMs + "ms 걸렸습니다");
    assertFalse(sim.isRunning());
    assertFalse(simulatorThreadAlive(), "시뮬레이터 스레드가 남아 있습니다");
    int after = events.size();
    TimeUnit.MILLISECONDS.sleep(200);
    assertEquals(after, events.size(), "멈춘 뒤에도 이벤트가 생겼습니다");
  }

  @Test
  void concurrentDeleteIsRejectedNotDeadlocked() throws InterruptedException {
    // 시뮬레이터가 같은 상품으로 주문을 넣는 동안 실제 ProductService.delete로 지우면, 교착(1213)이나 잠금 대기 초과(1205) 없이
    // ConflictException으로 막혀야 합니다. 그 밖의 예외(DataAccessException 등)가 나면 assertThrows가 실패합니다.
    f.customer("김가상");
    int p = f.product("텀블러", "1000.00", 100_000);
    sim.start(6000);
    await(() -> f.count("orders") >= 3, Duration.ofSeconds(5));

    assertTimeoutPreemptively(
        Duration.ofSeconds(10),
        () -> {
          for (int i = 0; i < 20; i++) {
            ConflictException e = assertThrows(ConflictException.class, () -> f.products.delete(p));
            assertTrue(e.getMessage().contains("주문"), e.getMessage());
          }
        });
    assertTrue(sim.isRunning());
    int before = f.count("orders");
    await(() -> f.count("orders") > before, Duration.ofSeconds(5));
    sim.stop();
    assertTrue(f.stock(p) >= 0);
    assertEquals(1, f.count("products"));
  }

  @Test
  void deleteRacingFirstOrderEndsCleanly() throws InterruptedException {
    // 아직 주문이 없는 상품을 시뮬레이터 가동 중에 지우는 경합입니다. 결과는 삭제 성공, ConflictException, 시뮬레이터 거절 가운데
    // 하나여야 하고 어느 쪽도 멈추지 않아야 합니다.
    f.customer("김가상");
    f.product("기본 상품", "1000.00", 100_000);
    sim.start(6000);
    await(() -> f.count("orders") >= 3, Duration.ofSeconds(5));

    AtomicInteger deleted = new AtomicInteger();
    AtomicInteger conflicts = new AtomicInteger();
    assertTimeoutPreemptively(
        Duration.ofSeconds(30),
        () -> {
          for (int i = 0; i < 8; i++) {
            int p = f.product("새 상품" + i, "500.00", 100_000);
            // 시뮬레이터는 1초마다 상품 목록을 다시 읽으므로, 기다리는 시간을 바꿔 가며 첫 주문 전후를 모두 겨눕니다.
            TimeUnit.MILLISECONDS.sleep(150L * i);
            try {
              f.products.delete(p);
              deleted.incrementAndGet();
            } catch (ConflictException e) {
              conflicts.incrementAndGet();
            }
          }
        });

    assertTrue(sim.isRunning(), "삭제 경합 뒤에도 시뮬레이터가 돌아야 합니다");
    sim.stop();
    assertEquals(8, deleted.get() + conflicts.get());
    assertEquals(1 + conflicts.get(), f.count("products"));
    assertEquals(counting.places.get(), events.size());
  }

  @Test
  void rateValidation() {
    assertEquals("rate", assertThrows(ValidationException.class, () -> sim.start(0)).field());
    assertEquals("rate", assertThrows(ValidationException.class, () -> sim.start(6001)).field());
    assertEquals("rate", assertThrows(ValidationException.class, () -> sim.setRate(0)).field());
    assertEquals("rate", assertThrows(ValidationException.class, () -> sim.setRate(6001)).field());
    assertFalse(sim.isRunning());
  }

  // ---- 표 밖의 경계 사례 ----

  @Test
  void stopWaitsForInFlightOrder() throws InterruptedException {
    // 처리 중인 주문이 있으면 stop()은 그 주문과 스레드가 끝날 때까지 기다립니다. 반환 뒤에는 스레드가 없고 이벤트도 더 생기지 않습니다.
    f.customer("김가상");
    f.product("텀블러", "1000.00", 100_000);
    counting.delayMillis = 400;
    sim.start(6000);
    await(() -> counting.places.get() >= 1, Duration.ofSeconds(5));

    long t0 = System.nanoTime();
    sim.stop();
    long tookMs = (System.nanoTime() - t0) / 1_000_000;

    assertTrue(tookMs < 2000, "stop()이 " + tookMs + "ms 걸렸습니다");
    assertFalse(simulatorThreadAlive(), "stop() 반환 뒤 시뮬레이터 스레드가 남아 있습니다");
    assertEquals(counting.places.get(), events.size(), "처리 중이던 주문의 이벤트가 빠졌습니다");
    int after = events.size();
    TimeUnit.MILLISECONDS.sleep(300);
    assertEquals(after, events.size());
  }

  @Test
  void stopGivesUpOnStuckOrderWithinTwoSeconds() throws InterruptedException {
    // 주문 한 건이 끝나지 않아도 stop()은 2초 안에 돌아오고, 인터럽트로 스레드를 끝내며, 늦은 이벤트를 내보내지 않습니다.
    f.customer("김가상");
    f.product("텀블러", "1000.00", 100_000);
    counting.delayMillis = 5000;
    sim.start(6000);
    await(() -> counting.places.get() >= 1, Duration.ofSeconds(5));

    long t0 = System.nanoTime();
    sim.stop();
    long tookMs = (System.nanoTime() - t0) / 1_000_000;

    assertTrue(tookMs < 2000, "stop()이 " + tookMs + "ms 걸렸습니다");
    assertFalse(sim.isRunning());
    assertFalse(simulatorThreadAlive(), "stop() 반환 뒤 시뮬레이터 스레드가 남아 있습니다");
    TimeUnit.MILLISECONDS.sleep(300);
    assertEquals(0, events.size(), "포기한 주문의 이벤트가 나갔습니다");
  }

  @Test
  void concurrentEditWhileRunningDoesNotDeadlock() throws InterruptedException {
    // 실행 중에 같은 상품의 이름·설명을 계속 고쳐도 교착 없이 끝나고, 재고는 음수가 되지 않습니다.
    f.customer("김가상");
    int a = f.product("A", "1000.00", 300);
    int b = f.product("B", "1000.00", 300);
    sim.start(6000);
    await(() -> f.count("orders") >= 3, Duration.ofSeconds(5));

    assertTimeoutPreemptively(
        Duration.ofSeconds(10),
        () -> {
          for (int i = 0; i < 30; i++) {
            int n = i;
            f.tx.write(c -> f.productDao.updateDetails(c, b, "B" + n, "설명" + n));
            f.tx.write(c -> f.productDao.updateDetails(c, a, "A" + n, null));
          }
        });
    sim.stop();

    assertTrue(f.stock(a) >= 0);
    assertTrue(f.stock(b) >= 0);
    int sold =
        f.orders.search(new OrderQuery(null, null, null, null, 100_000)).stream()
            .flatMap(o -> o.items().stream())
            .mapToInt(it -> it.quantity())
            .sum();
    assertEquals(600, f.stock(a) + f.stock(b) + sold);
  }

  @Test
  void restartAfterStopAndStopIsIdempotent() throws InterruptedException {
    f.customer("김가상");
    f.product("텀블러", "1000.00", 100_000);
    sim.stop();
    sim.start(6000);
    sim.start(3000); // 이미 돌고 있으면 속도만 바뀝니다.
    await(() -> events.size() >= 2, Duration.ofSeconds(5));
    sim.stop();
    sim.stop();
    assertFalse(sim.isRunning());

    int before = events.size();
    sim.start(6000);
    await(() -> events.size() > before, Duration.ofSeconds(5));
    sim.stop();
    assertFalse(simulatorThreadAlive());
  }

  @Test
  void emptyDbEmitsRejectedEvents() throws InterruptedException {
    sim.start(6000);
    await(() -> events.size() >= 2, Duration.ofSeconds(5));
    sim.stop();

    assertTrue(events.stream().noneMatch(SimEvent::accepted));
    assertEquals(0, counting.places.get());
  }

  @Test
  void listenerFailureAndRemovalAreSafe() throws InterruptedException {
    f.customer("김가상");
    f.product("텀블러", "1000.00", 100_000);
    AtomicInteger removedCalls = new AtomicInteger();
    sim.addListener(e -> {
      throw new IllegalStateException("리스너 오류 시험");
    });
    Runnable remove = sim.addListener(e -> removedCalls.incrementAndGet());
    remove.run();

    sim.start(6000);
    await(() -> events.size() >= 3, Duration.ofSeconds(5));
    assertTrue(sim.isRunning(), "리스너 예외로 시뮬레이터가 멈추면 안 됩니다");
    sim.stop();
    assertEquals(0, removedCalls.get());
  }

  @Test
  void stopFromListenerThreadDoesNotHang() throws InterruptedException {
    f.customer("김가상");
    f.product("텀블러", "1000.00", 100_000);
    CountDownLatch stopped = new CountDownLatch(1);
    sim.addListener(e -> {
      sim.stop();
      stopped.countDown();
    });

    sim.start(6000);

    assertTrue(stopped.await(3, TimeUnit.SECONDS));
    await(() -> !simulatorThreadAlive(), Duration.ofSeconds(2));
    assertFalse(sim.isRunning());
  }
}
