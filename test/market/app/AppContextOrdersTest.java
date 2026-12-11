package market.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import market.TestDb;
import market.domain.CustomerDraft;
import market.domain.Order;
import market.domain.OrderLine;
import market.domain.Product;
import market.domain.ProductDraft;
import market.domain.StockInStatus;
import market.event.OrdersChanged;
import market.service.impl.OrderServiceImpl;
import market.service.impl.SalesServiceImpl;
import market.service.impl.SimulatorServiceImpl;
import market.service.impl.StockInServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** AppContext가 W2 서비스(주문·입고·판매 이력·시뮬레이터)에 자리표시자가 아닌 실제 구현을 조립하는지 확인합니다. */
@Tag("db")
class AppContextOrdersTest {
  @Test
  void w2ServicesAreRealAndWiredTogether() {
    AppContext ctx = new AppContext(TestDb.fresh(), Clock.system());
    assertInstanceOf(OrderServiceImpl.class, ctx.orders());
    assertInstanceOf(StockInServiceImpl.class, ctx.stockIns());
    assertInstanceOf(SalesServiceImpl.class, ctx.sales());
    assertInstanceOf(SimulatorServiceImpl.class, ctx.simulator());

    int[] published = {0};
    ctx.events().subscribe(OrdersChanged.class, e -> published[0]++);
    Product p =
        ctx.products()
            .create(new ProductDraft("텀블러", null, new BigDecimal("1000.00"), 5, null, 10, 3));
    int customer =
        ctx.customers().create(new CustomerDraft("김가상", "w2.ctx@example.com", null, null)).id();

    Order o = ctx.orders().place(customer, List.of(new OrderLine(p.id(), 2)));
    ctx.stockIns().receive(ctx.stockIns().plan(p.id(), 4, LocalDate.now(), null).id());

    assertEquals(7, ctx.products().get(p.id()).stock());
    assertEquals(1, published[0]);
    assertEquals(1, ctx.stockIns().list(StockInStatus.RECEIVED).size());
    LocalDate today = o.orderedAt().toLocalDate();
    assertEquals(1, ctx.sales().history(today, today, null).size());
    assertTrue(!ctx.simulator().isRunning());
  }
}
