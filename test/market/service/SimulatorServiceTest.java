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

    CountingOrders(OrderService target) {
      this.target = target;
    }

    @Override
    public Order place(int customerId, List<OrderLine> lines) {
      places.incrementAndGet();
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
    // 시뮬레이터가 주문을 넣는 동안 그 상품을 지우려 하면, 교착이나 잠금 대기 초과 없이 ConflictException으로 막혀야 합니다.
    // ProductService.delete(W1)가 병합되기 전이라 같은 절차(Tx 안에서 isReferenced 확인 후 delete)를 테스트에서 실행합니다.
    f.customer("김가상");
    int p = f.product("텀블러", "1000.00", 100_000);
    sim.start(6000);
    await(() -> f.count("orders") >= 3, Duration.ofSeconds(5));

    assertTimeoutPreemptively(
        Duration.ofSeconds(10),
        () -> {
          for (int i = 0; i < 20; i++) {
            ConflictException e =
                assertThrows(
                    ConflictException.class,
                    () ->
                        f.tx.write(c -> {
                          if (f.productDao.isReferenced(c, p)) {
                            throw new ConflictException("주문 내역이 있는 상품은 삭제할 수 없습니다");
                          }
                          return f.productDao.delete(c, p);
                        }));
            assertTrue(e.getMessage().contains("주문"));
          }
        });
    assertTrue(sim.isRunning());
    sim.stop();
    assertTrue(f.stock(p) >= 0);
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
