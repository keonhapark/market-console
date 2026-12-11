package market.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class EventBusTest {
  @Test
  void deliversOnceAndUnsubscribes() {
    EventBus bus = new EventBus();
    AtomicInteger n = new AtomicInteger();
    Runnable off = bus.subscribe(ProductsChanged.class, e -> n.incrementAndGet());
    bus.publish(new ProductsChanged());
    bus.publish(new OrdersChanged());
    assertEquals(1, n.get());
    off.run();
    bus.publish(new ProductsChanged());
    assertEquals(1, n.get());
  }

  @Test
  void failingHandlerDoesNotBlockOthers() {
    EventBus bus = new EventBus();
    AtomicInteger n = new AtomicInteger();
    bus.subscribe(
        OrdersChanged.class,
        e -> {
          throw new IllegalStateException("테스트용 실패");
        });
    bus.subscribe(OrdersChanged.class, e -> n.incrementAndGet());
    bus.publish(new OrdersChanged());
    assertEquals(1, n.get());
  }

  @Test
  void unsubscribedDuringPublishIsNotCalled() {
    EventBus bus = new EventBus();
    AtomicInteger n = new AtomicInteger();
    Runnable[] offB = new Runnable[1];
    bus.subscribe(OrdersChanged.class, e -> offB[0].run());
    offB[0] = bus.subscribe(OrdersChanged.class, e -> n.incrementAndGet());
    bus.publish(new OrdersChanged());
    assertEquals(0, n.get());
  }

  @Test
  void handlerMayUnsubscribeWhilePublishing() {
    EventBus bus = new EventBus();
    AtomicInteger n = new AtomicInteger();
    Runnable[] off = new Runnable[1];
    off[0] = bus.subscribe(CustomersChanged.class, e -> off[0].run());
    bus.subscribe(CustomersChanged.class, e -> n.incrementAndGet());
    bus.publish(new CustomersChanged());
    bus.publish(new CustomersChanged());
    assertEquals(2, n.get());
  }
}
