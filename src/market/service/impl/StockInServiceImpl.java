package market.service.impl;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import market.dao.ProductDao;
import market.dao.StockInDao;
import market.db.Tx;
import market.domain.Product;
import market.domain.StockForecast;
import market.domain.StockIn;
import market.domain.StockInStatus;
import market.error.NotFoundException;
import market.error.ValidationException;
import market.event.EventBus;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.service.StockInService;
import market.util.Clock;
import market.util.Inputs;

/** 입고 관리 구현입니다(A09, C1 일괄 발주). 입고 확정은 상태 변경과 재고 증가를 한 트랜잭션에서 합니다. */
public final class StockInServiceImpl implements StockInService {
  /** 일괄 발주에 붙이는 메모. */
  static final String PLAN_ALL_MEMO = "재고 예측 발주 제안";

  /** 입고 수량 상한(Inputs.parseQuantity와 같음). */
  static final int MAX_QUANTITY = 1_000_000;

  /** DATE 열이 받는 가장 이른 날짜. */
  static final LocalDate MIN_DATE = LocalDate.of(1000, 1, 1);

  /** DATE 열이 받는 가장 늦은 날짜. */
  static final LocalDate MAX_DATE = LocalDate.of(9999, 12, 31);

  /** stock_ins.memo 열 길이. */
  static final int MEMO_MAX = 200;

  private final Tx tx;
  private final StockInDao stockIns;
  private final ProductDao products;
  private final EventBus bus;
  private final Clock clock;

  /**
   * 입고 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param stockIns 입고 DAO
   * @param products 상품 DAO(존재 확인, 재고 증가)
   * @param bus 이벤트 버스
   * @param clock 입고 시각 공급자
   */
  public StockInServiceImpl(
      Tx tx, StockInDao stockIns, ProductDao products, EventBus bus, Clock clock) {
    this.tx = tx;
    this.stockIns = stockIns;
    this.products = products;
    this.bus = bus;
    this.clock = clock;
  }

  @Override
  public StockIn plan(int productId, int qty, LocalDate expected, String memo) {
    checkQuantity(qty);
    checkDate(expected);
    String cleanMemo = Inputs.optionalText("memo", memo, MEMO_MAX);
    StockIn planned =
        tx.write(c -> {
          lockProducts(c, List.of(productId));
          int id = stockIns.insert(c, productId, qty, StockInStatus.PLANNED, expected, cleanMemo);
          return stockIns.findById(c, id).orElseThrow();
        });
    bus.publish(new StockInsChanged());
    return planned;
  }

  @Override
  public StockIn receive(int id) {
    LocalDateTime at = clock.now().truncatedTo(ChronoUnit.SECONDS);
    StockIn received = tx.write(c -> receiveIn(c, id, at));
    bus.publish(new StockInsChanged());
    bus.publish(new ProductsChanged());
    return received;
  }

  /** 조건부 UPDATE(status = 'PLANNED')로 먼저 행을 잠가 두 번 확정되지 않게 한 뒤 재고를 늘립니다. */
  private StockIn receiveIn(Connection c, int id, LocalDateTime at) throws SQLException {
    if (!stockIns.markReceived(c, id, at)) {
      if (stockIns.findById(c, id).isEmpty()) {
        throw new NotFoundException("입고", id);
      }
      throw new ValidationException("status", "이미 입고 확정된 내역입니다");
    }
    StockIn s = stockIns.findById(c, id).orElseThrow();
    Map<Integer, Integer> stocks = products.lockStocks(c, List.of(s.productId()));
    long next = (long) stocks.getOrDefault(s.productId(), 0) + s.quantity();
    if (next > Integer.MAX_VALUE) {
      throw new ValidationException("quantity", "입고하면 재고가 허용 범위를 넘습니다");
    }
    products.addStock(c, s.productId(), s.quantity());
    return s;
  }

  @Override
  public List<StockIn> list(StockInStatus filterOrNull) {
    return tx.read(c -> stockIns.findAll(c, filterOrNull));
  }

  @Override
  public int planAll(List<StockForecast> forecasts) {
    if (forecasts == null) {
      throw new ValidationException("forecasts", "발주할 예측 목록이 없습니다");
    }
    // 권장 수량이 있는 것만 product_id 오름차순으로 넣습니다(외래키 공유 잠금 순서를 맞춰 교착 방지).
    List<StockForecast> todo =
        forecasts.stream()
            .filter(f -> f.recommendedQty() > 0)
            .sorted(Comparator.comparingInt(StockForecast::productId))
            .toList();
    if (todo.isEmpty()) {
      return 0;
    }
    for (StockForecast f : todo) {
      checkQuantity(f.recommendedQty());
    }
    LocalDate today = clock.today();
    int count =
        tx.write(c -> {
          // 존재 확인과 INSERT 사이에 상품이 지워지면 외래키 오류가 나므로 먼저 오름차순으로 잠급니다.
          lockProducts(c, todo.stream().map(StockForecast::productId).distinct().toList());
          for (StockForecast f : todo) {
            Product p = products.findById(c, f.productId()).orElseThrow();
            LocalDate expected = today.plusDays(p.leadTimeDays());
            checkDate(expected);
            stockIns.insert(
                c, p.id(), f.recommendedQty(), StockInStatus.PLANNED, expected, PLAN_ALL_MEMO);
          }
          return todo.size();
        });
    bus.publish(new StockInsChanged());
    return count;
  }

  /** 상품을 product_id 오름차순으로 잠그고, 없는 상품이 있으면 입력 오류로 알립니다. ids는 오름차순이어야 합니다. */
  private void lockProducts(Connection c, List<Integer> ids) throws SQLException {
    Map<Integer, Integer> found = products.lockStocks(c, ids);
    for (int id : ids) {
      if (!found.containsKey(id)) {
        throw new ValidationException("productId", "상품 #" + id + "을(를) 찾을 수 없습니다");
      }
    }
  }

  /** MySQL DATE 범위(1000-01-01~9999-12-31)를 벗어난 날짜는 DB 오류 전에 막습니다. */
  private static void checkDate(LocalDate d) {
    if (d != null && (d.isBefore(MIN_DATE) || d.isAfter(MAX_DATE))) {
      throw new ValidationException("expected", "입고 예정일이 허용 범위를 벗어났습니다");
    }
  }

  private static void checkQuantity(int qty) {
    if (qty < 1 || qty > MAX_QUANTITY) {
      throw new ValidationException("quantity", "입고 수량은 1 이상 1,000,000 이하여야 합니다");
    }
  }
}
