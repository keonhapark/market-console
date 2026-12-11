package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import market.domain.Order;
import market.domain.OrderLine;
import market.domain.SaleRecord;
import market.error.ValidationException;
import market.testsupport.W2Fixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 판매 이력(A10) 테스트. 계획의 W2 입력 사례 표와 같은 이름을 씁니다. */
@Tag("db")
class SalesServiceTest {
  private W2Fixture f;
  private LocalDate day0;
  private int p1;
  private int p2;

  @BeforeEach
  void setUp() {
    f = new W2Fixture();
    day0 = W2Fixture.START.toLocalDate();
    int customer = f.customer("김가상");
    p1 = f.product("텀블러", "1000.00", 100);
    p2 = f.product("머그", "500.50", 100);
    // day0: 텀블러 2, 머그 1 / day0+2: 텀블러 1 / day0+5: 머그 3(취소)
    f.orders.place(customer, List.of(new OrderLine(p1, 2), new OrderLine(p2, 1)));
    f.clock.advance(Duration.ofDays(2));
    f.orders.place(customer, List.of(new OrderLine(p1, 1)));
    f.clock.advance(Duration.ofDays(3));
    Order cancelled = f.orders.place(customer, List.of(new OrderLine(p2, 3)));
    f.orders.cancel(cancelled.id());
  }

  @Test
  void historyByRange() {
    List<SaleRecord> rows = f.sales.history(day0, day0.plusDays(2), null);

    assertEquals(3, rows.size());
    // 최근순: day0+2의 텀블러 1개가 먼저입니다.
    assertEquals(day0.plusDays(2), rows.get(0).orderedAt().toLocalDate());
    assertEquals(p1, rows.get(0).productId());
    assertEquals(1, rows.get(0).quantity());
    assertEquals(0, new BigDecimal("1000.00").compareTo(rows.get(0).amount()));
    SaleRecord mug = rows.stream().filter(r -> r.productId() == p2).findFirst().orElseThrow();
    assertEquals("머그", mug.productName());
    assertEquals(0, new BigDecimal("500.50").compareTo(mug.amount()));
    SaleRecord two =
        rows.stream()
            .filter(r -> r.productId() == p1 && r.quantity() == 2)
            .findFirst()
            .orElseThrow();
    assertEquals(0, new BigDecimal("2000.00").compareTo(two.amount()));
    // 취소된 주문만 있는 기간은 비어 있습니다.
    assertTrue(f.sales.history(day0.plusDays(3), day0.plusDays(6), null).isEmpty());
  }

  @Test
  void historyFromAfterTo() {
    ValidationException e =
        assertThrows(
            ValidationException.class, () -> f.sales.history(day0.plusDays(1), day0, null));
    assertEquals("from", e.field());
  }

  // ---- 표 밖의 경계 사례 ----

  @Test
  void historyFiltersByProduct() {
    List<SaleRecord> rows = f.sales.history(day0, day0.plusDays(6), p2);
    assertEquals(1, rows.size());
    assertEquals(p2, rows.get(0).productId());
  }

  @Test
  void historySingleDayIncludesWholeDay() {
    // 양 끝 날짜를 포함합니다. 23:59:59 주문도 그날에 들어가고, 다음 날 0시 주문은 빠집니다.
    int customer = f.customer("이가상");
    f.clock.set(day0.atTime(23, 59, 59));
    f.orders.place(customer, List.of(new OrderLine(p1, 1)));
    f.clock.set(day0.plusDays(1).atStartOfDay());
    f.orders.place(customer, List.of(new OrderLine(p1, 1)));

    assertEquals(3, f.sales.history(day0, day0, null).size());
    assertEquals(1, f.sales.history(day0.plusDays(1), day0.plusDays(1), null).size());
  }

  @Test
  void historyRequiresDates() {
    assertEquals(
        "from",
        assertThrows(ValidationException.class, () -> f.sales.history(null, day0, null)).field());
    assertEquals(
        "to",
        assertThrows(ValidationException.class, () -> f.sales.history(day0, null, null)).field());
  }

  @Test
  void historyRejectsBadProductId() {
    ValidationException e =
        assertThrows(ValidationException.class, () -> f.sales.history(day0, day0, 0));
    assertEquals("productId", e.field());
  }

  @Test
  void historyOnEmptyDbIsEmpty() {
    W2Fixture empty = new W2Fixture();
    assertTrue(empty.sales.history(day0.minusDays(30), day0, null).isEmpty());
  }
}
