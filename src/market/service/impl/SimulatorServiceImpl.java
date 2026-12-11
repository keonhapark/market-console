package market.service.impl;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import market.dao.CustomerDao;
import market.dao.ProductDao;
import market.db.Tx;
import market.domain.Customer;
import market.domain.Order;
import market.domain.OrderLine;
import market.domain.Product;
import market.domain.ProductQuery;
import market.domain.SimEvent;
import market.error.AppException;
import market.error.InsufficientStockException;
import market.error.ValidationException;
import market.service.OrderService;
import market.service.SimulatorService;
import market.util.Clock;

/**
 * 실시간 주문 시뮬레이터 구현입니다(C2).
 *
 * <p>데몬 스레드 1개짜리 스케줄러가 평균 60/rate초 간격(지수분포)으로 가상 고객의 주문을 만들어 실제 {@link OrderService#place}로 넣습니다.
 * 재고 잠금과 교착 방지는 주문 서비스가 맡고, 이 클래스는 트랜잭션을 직접 열지 않고 고객·상품 목록을 읽을 때만 {@code Tx.read}를 씁니다.
 *
 * <p>정지: 대기 중인 다음 주문을 버리고, 처리 중인 주문 한 건을 끝까지 마치게 둔 뒤 스레드가 끝날 때까지 최대 1.5초 기다립니다. 그래도 끝나지 않으면 스레드를
 * 인터럽트하고 0.3초 더 기다린 뒤 돌아오며, 그 주문의 이벤트는 내보내지 않습니다. 리스너는 시뮬레이터 스레드에서 호출되므로 화면은 직접 EDT로 넘겨야 합니다.
 */
public final class SimulatorServiceImpl implements SimulatorService {
  /** 시뮬레이터 스레드 이름의 앞부분. */
  public static final String THREAD_NAME = "market-simulator";

  /** 허용하는 분당 주문 수의 최솟값. */
  public static final int MIN_RATE = 1;

  /** 허용하는 분당 주문 수의 최댓값. */
  public static final int MAX_RATE = 6000;

  private static final Logger LOG = Logger.getLogger(SimulatorServiceImpl.class.getName());

  /** stop()이 처리 중인 주문과 스레드 종료를 기다리는 최대 시간(2초 제한 안쪽). */
  private static final long STOP_WAIT_MILLIS = 1500;

  /** 제때 끝나지 않아 인터럽트한 뒤 스레드 종료를 더 기다리는 시간. */
  private static final long INTERRUPT_WAIT_MILLIS = 300;

  /** 고객·상품 목록을 다시 읽는 간격. */
  private static final long CATALOG_TTL_NANOS = TimeUnit.SECONDS.toNanos(1);

  /** 한 주문에 넣는 상품 종류와 수량의 최댓값. */
  private static final int MAX_KINDS = 3;

  private static final int MAX_QTY = 3;

  private static final AtomicInteger THREAD_SEQ = new AtomicInteger();

  private final OrderService orders;
  private final CustomerDao customers;
  private final ProductDao products;
  private final Tx tx;
  private final Clock clock;
  private final Random seeds;
  private final List<Consumer<SimEvent>> listeners = new CopyOnWriteArrayList<>();
  private final Object lock = new Object();

  private volatile int rate = 60;
  private volatile Run current;

  /**
   * 시뮬레이터를 만듭니다. 만들기만 하고 시작하지 않습니다.
   *
   * @param orders 주문을 넣을 주문 서비스
   * @param customers 가상 고객을 고를 고객 DAO
   * @param products 주문할 상품을 고를 상품 DAO
   * @param tx 목록 조회용 트랜잭션 템플릿
   * @param clock 이벤트 시각 공급자
   * @param randomSeed 무작위 선택의 시드(테스트 재현용)
   */
  public SimulatorServiceImpl(
      OrderService orders,
      CustomerDao customers,
      ProductDao products,
      Tx tx,
      Clock clock,
      long randomSeed) {
    this.orders = orders;
    this.customers = customers;
    this.products = products;
    this.tx = tx;
    this.clock = clock;
    this.seeds = new Random(randomSeed);
  }

  @Override
  public void start(int ordersPerMinute) {
    checkRate(ordersPerMinute);
    synchronized (lock) {
      rate = ordersPerMinute;
      if (current != null) {
        current.reschedule();
        return;
      }
      Run run = new Run(seeds.nextLong());
      current = run;
      run.scheduleNext();
    }
  }

  @Override
  public void stop() {
    Run run;
    synchronized (lock) {
      run = current;
      current = null;
    }
    if (run == null) {
      return;
    }
    run.shutdown();
    // 리스너 안에서 stop()을 부르면 자기 스레드를 기다리게 되므로 기다리지 않습니다.
    if (Thread.currentThread() == run.thread) { // NOPMD: 같은 스레드 객체인지 확인합니다
      return;
    }
    // 실행기 종료(awaitTermination)만으로는 워커 스레드가 아직 살아 있을 수 있어 스레드 join까지 기다립니다.
    long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(STOP_WAIT_MILLIS);
    try {
      boolean done =
          run.executor.awaitTermination(STOP_WAIT_MILLIS, TimeUnit.MILLISECONDS)
              && joinUntil(run.thread, deadline);
      if (!done) {
        LOG.warning("시뮬레이터가 제때 멈추지 않아 스레드를 인터럽트합니다");
        // 늦게 끝난 주문의 이벤트가 stop() 반환 뒤에 나가지 않게 먼저 표시합니다.
        run.abandoned = true;
        run.executor.shutdownNow();
        joinUntil(run.thread, deadline + TimeUnit.MILLISECONDS.toNanos(INTERRUPT_WAIT_MILLIS));
      }
    } catch (InterruptedException e) {
      run.abandoned = true;
      run.executor.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  /** 마감 시각(System.nanoTime 기준)까지 스레드 종료를 기다리고, 끝났으면 true입니다. */
  private static boolean joinUntil(Thread t, long deadlineNanos) throws InterruptedException {
    if (t == null) {
      return true;
    }
    long leftMillis = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
    if (leftMillis > 0) {
      t.join(leftMillis);
    }
    return !t.isAlive();
  }

  @Override
  public boolean isRunning() {
    return current != null;
  }

  @Override
  public void setRate(int ordersPerMinute) {
    checkRate(ordersPerMinute);
    synchronized (lock) {
      rate = ordersPerMinute;
      if (current != null) {
        current.reschedule();
      }
    }
  }

  @Override
  public Runnable addListener(Consumer<SimEvent> l) {
    listeners.add(l);
    return () -> listeners.remove(l);
  }

  private static void checkRate(int ordersPerMinute) {
    if (ordersPerMinute < MIN_RATE || ordersPerMinute > MAX_RATE) {
      throw new ValidationException("rate", "속도는 분당 1건 이상 6,000건 이하여야 합니다");
    }
  }

  /** 고객과 상품 목록의 스냅샷입니다. */
  private record Catalog(List<Customer> customers, List<Product> products, long loadedAt) {}

  /** 주문 한 건의 계획(무작위로 고른 고객과 줄). */
  private record Attempt(
      Customer customer, List<OrderLine> lines, String summary, BigDecimal estimate) {}

  /** start()부터 stop()까지의 실행 하나입니다. 실행마다 스케줄러와 난수를 따로 둬서, 멈춘 실행이 늦게 끝나도 다음 실행과 상태를 섞지 않습니다. */
  private final class Run {
    private final ScheduledThreadPoolExecutor executor;
    private final Random random;
    private volatile Thread thread;

    /** stop()이 기다리다 포기한 실행입니다. 이후 끝난 주문의 이벤트는 내보내지 않습니다. */
    private volatile boolean abandoned;

    private Catalog catalog;

    /** 가장 최근에 예약한 작업의 번호. 속도를 바꿔 다시 예약하면 이전 예약은 번호가 달라 그냥 끝납니다. */
    private long token;

    private ScheduledFuture<?> pending;

    Run(long seed) {
      this.random = new Random(seed);
      ThreadFactory factory =
          r -> {
            Thread t = new Thread(r, THREAD_NAME + "-" + THREAD_SEQ.incrementAndGet());
            t.setDaemon(true);
            thread = t;
            return t;
          };
      this.executor = new ScheduledThreadPoolExecutor(1, factory);
      // shutdown() 뒤에는 예약만 된 다음 주문을 실행하지 않습니다.
      executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
      executor.setRemoveOnCancelPolicy(true);
    }

    synchronized void scheduleNext() {
      if (executor.isShutdown()) {
        return;
      }
      long mine = ++token;
      pending = executor.schedule(() -> tick(mine), nextDelayNanos(), TimeUnit.NANOSECONDS);
    }

    /** 속도가 바뀌면 기다리던 예약을 버리고 새 속도로 다시 예약합니다. */
    synchronized void reschedule() {
      if (pending != null) {
        pending.cancel(false);
      }
      scheduleNext();
    }

    synchronized void shutdown() {
      executor.shutdown();
    }

    private synchronized boolean isCurrent(long mine) {
      return mine == token && !executor.isShutdown();
    }

    private void tick(long mine) {
      if (!isCurrent(mine)) {
        return;
      }
      try {
        SimEvent e = attempt(this);
        if (!abandoned) {
          emit(e);
        }
      } finally {
        scheduleNext();
      }
    }

    /** 지수분포 간격(평균 60/rate초)을 나노초로 돌려줍니다. */
    private long nextDelayNanos() {
      double meanNanos = TimeUnit.MINUTES.toNanos(1) / (double) rate;
      return (long) (-Math.log(1.0 - random.nextDouble()) * meanNanos);
    }
  }

  /** 주문 한 건을 시도하고 결과 이벤트를 만듭니다. 어떤 실패도 스레드를 멈추지 않고 거절 이벤트가 됩니다. */
  private SimEvent attempt(Run run) {
    Catalog cat;
    try {
      cat = catalog(run);
    } catch (AppException e) {
      return rejected(null, "", BigDecimal.ZERO, e.getMessage());
    } catch (RuntimeException e) { // NOPMD: 예상 못 한 오류도 스레드를 멈추지 않고 거절 이벤트로 알립니다
      LOG.log(Level.WARNING, "시뮬레이터 목록 조회 실패", e);
      return rejected(null, "", BigDecimal.ZERO, "고객·상품 목록을 읽지 못했습니다");
    }
    if (cat.customers().isEmpty()) {
      return rejected(null, "", BigDecimal.ZERO, "가상 고객이 없습니다");
    }
    if (cat.products().isEmpty()) {
      return rejected(null, "", BigDecimal.ZERO, "주문할 상품이 없습니다");
    }
    Attempt a = plan(run.random, cat);
    String name = a.customer().name();
    try {
      Order o = orders.place(a.customer().id(), a.lines());
      return new SimEvent(clock.now(), name, a.summary(), o.totalAmount(), true, null);
    } catch (InsufficientStockException e) {
      String detail =
          e.shortages().stream()
              .map(s -> s.productName() + "(요청 " + s.requested() + ", 재고 " + s.available() + ")")
              .collect(Collectors.joining(", "));
      return rejected(name, a.summary(), a.estimate(), "재고 부족 보류: " + detail);
    } catch (AppException e) {
      // 그사이 고객·상품이 지워졌을 수 있으니 다음 주문 전에 목록을 다시 읽습니다.
      run.catalog = null;
      return rejected(name, a.summary(), a.estimate(), e.getMessage());
    } catch (RuntimeException e) { // NOPMD: 예상 못 한 오류도 시뮬레이터를 멈추지 않고 거절 이벤트로 알립니다
      LOG.log(Level.WARNING, "시뮬레이터 주문 처리 실패", e);
      return rejected(name, a.summary(), a.estimate(), "주문 처리 중 오류가 발생했습니다");
    }
  }

  private Catalog catalog(Run run) {
    long now = System.nanoTime();
    Catalog cat = run.catalog;
    if (cat == null || now - cat.loadedAt() > CATALOG_TTL_NANOS) {
      cat =
          tx.read(c ->
              new Catalog(
                  customers.findAll(c), products.search(c, ProductQuery.all()), System.nanoTime()));
      run.catalog = cat;
    }
    return cat;
  }

  /** 고객 1명과 서로 다른 상품 1~3종(각 1~3개)을 고릅니다. */
  private static Attempt plan(Random random, Catalog cat) {
    Customer customer = cat.customers().get(random.nextInt(cat.customers().size()));
    List<Product> pool = new ArrayList<>(cat.products());
    int kinds = 1 + random.nextInt(Math.min(MAX_KINDS, pool.size()));
    List<OrderLine> lines = new ArrayList<>(kinds);
    BigDecimal estimate = BigDecimal.ZERO;
    String first = null;
    int firstQty = 0;
    for (int i = 0; i < kinds; i++) {
      Product p = pool.remove(random.nextInt(pool.size()));
      int qty = 1 + random.nextInt(MAX_QTY);
      lines.add(new OrderLine(p.id(), qty));
      estimate = estimate.add(p.price().multiply(BigDecimal.valueOf(qty)));
      if (first == null) {
        first = p.name();
        firstQty = qty;
      }
    }
    String summary = first + " ×" + firstQty + (kinds > 1 ? " 외 " + (kinds - 1) + "종" : "");
    return new Attempt(customer, lines, summary, estimate);
  }

  private SimEvent rejected(String customerName, String summary, BigDecimal amount, String reason) {
    return new SimEvent(clock.now(), customerName, summary, amount, false, reason);
  }

  /** 리스너 하나가 예외를 던져도 다른 리스너와 시뮬레이터는 계속 동작합니다. */
  private void emit(SimEvent e) {
    for (Consumer<SimEvent> l : listeners) {
      try {
        l.accept(e);
      } catch (RuntimeException ex) { // NOPMD: 리스너 오류는 기록만 하고 다음 리스너로 넘깁니다
        LOG.log(Level.WARNING, "시뮬레이터 리스너 오류", ex);
      }
    }
  }
}
