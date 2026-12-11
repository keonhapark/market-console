package market.ui.pages.customers;

import static market.ui.pages.PageTesting.await;
import static market.ui.pages.PageTesting.onEdt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import market.domain.Customer;
import market.domain.CustomerDraft;
import market.domain.Order;
import market.domain.OrderLine;
import market.domain.OrderQuery;
import market.domain.OrderStatus;
import market.error.DataAccessException;
import market.event.CustomersChanged;
import market.event.EventBus;
import market.service.CustomerService;
import market.service.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 고객 화면 테스트. 가짜 서비스로 목록·오류 상태·최근 주문·이벤트 구독을 확인합니다. */
class CustomersPageTest {
  private static final LocalDateTime T = LocalDateTime.of(2026, 12, 11, 10, 0);

  private static final List<Customer> TWO =
      List.of(
          new Customer(1, "김예시", "kim@example.com", "010-1111-2222", "서울", T),
          new Customer(2, "이예시", "lee@example.com", null, null, T));

  /** 목록을 돌려주거나, failNext가 남아 있으면 그만큼 실패하는 가짜 고객 서비스입니다. */
  private static final class FakeCustomers implements CustomerService {
    final AtomicInteger listCalls = new AtomicInteger();
    volatile int failNext;

    @Override
    public List<Customer> list() {
      listCalls.incrementAndGet();
      if (failNext > 0) {
        failNext--;
        throw new DataAccessException("데이터베이스에 연결할 수 없습니다.", null);
      }
      return TWO;
    }

    @Override
    public List<Customer> search(String keyword) {
      return TWO.stream().filter(c -> c.name().contains(keyword)).toList();
    }

    @Override
    public Customer create(CustomerDraft d) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Customer update(int id, CustomerDraft d) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void delete(int id) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Customer get(int id) {
      throw new UnsupportedOperationException();
    }
  }

  /** 최근 주문을 돌려주는 가짜 주문 서비스입니다. orders가 null이면 아직 없는 서비스처럼 실패합니다. */
  private static final class FakeOrders implements OrderService {
    final List<OrderQuery> queries = new ArrayList<>();
    volatile List<Order> orders;

    @Override
    public List<Order> search(OrderQuery q) {
      synchronized (queries) {
        queries.add(q);
      }
      if (orders == null) {
        throw new UnsupportedOperationException("OrderService.search은(는) 아직 구현되지 않았습니다");
      }
      return orders;
    }

    @Override
    public Order place(int customerId, List<OrderLine> lines) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Order cancel(int orderId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Order changeStatus(int orderId, OrderStatus next) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Order get(int id) {
      throw new UnsupportedOperationException();
    }
  }

  private final FakeCustomers customers = new FakeCustomers();
  private final FakeOrders orders = new FakeOrders();
  private final EventBus bus = new EventBus();

  private CustomersPage show() throws Exception {
    CustomersPage[] p = new CustomersPage[1];
    onEdt(() -> {
      p[0] = new CustomersPage(customers, orders, bus);
      p[0].onShow();
    });
    return p[0];
  }

  @Test
  void showLoadsRowsAndHideUnsubscribes() throws Exception {
    CustomersPage p = show();
    await("목록", () -> p.table().rows().size() == 2);
    assertTrue(p.subscribed());
    onEdt(p::onHide);
    assertFalse(p.subscribed());
    int before = customers.listCalls.get();
    bus.publish(new CustomersChanged());
    Thread.sleep(100);
    assertEquals(before, customers.listCalls.get(), "숨긴 뒤에는 이벤트로 다시 불러오지 않습니다");
  }

  @Test
  void customersChangedReloads() throws Exception {
    CustomersPage p = show();
    await("첫 목록", () -> p.table().rows().size() == 2);
    int before = customers.listCalls.get();
    bus.publish(new CustomersChanged());
    await("다시 불러오기", () -> customers.listCalls.get() > before);
    onEdt(p::onHide);
  }

  @Test
  void listFailureShowsErrorStateAndRetryRecovers() throws Exception {
    customers.failNext = 1;
    CustomersPage p = show();
    await("오류 상태", () -> p.listError() != null);
    assertEquals("고객 목록을 불러오지 못했습니다", p.listError().title());
    assertTrue(p.table().rows().isEmpty());
    onEdt(p::reload);
    await("재시도 성공", () -> p.table().rows().size() == 2);
    onEdt(p::onHide);
  }

  @Test
  void recentOrdersShowErrorWhenOrderServiceMissing() throws Exception {
    CustomersPage p = show();
    await("목록", () -> p.table().rows().size() == 2);
    assertEquals("hint", p.recentCard());
    onEdt(() -> p.table().table().setRowSelectionInterval(0, 0));
    await("최근 주문 오류", () -> "error".equals(p.recentCard()));
    assertEquals("최근 주문을 불러오지 못했습니다", p.recentError().title());
    onEdt(p::onHide);
  }

  @Test
  void recentOrdersQueryFiveForSelectedCustomer() throws Exception {
    orders.orders =
        List.of(new Order(10, 2, "이예시", T, OrderStatus.PAID, new BigDecimal("19.99"), List.of()));
    CustomersPage p = show();
    await("목록", () -> p.table().rows().size() == 2);
    onEdt(() -> p.table().table().setRowSelectionInterval(1, 1));
    await("최근 주문", () -> p.recentTable().rows().size() == 1);
    assertEquals("list", p.recentCard());
    OrderQuery q = orders.queries.get(orders.queries.size() - 1);
    assertEquals(2, q.customerId());
    assertEquals(CustomersPage.RECENT_ORDERS, q.limit());
    onEdt(() -> p.table().table().clearSelection());
    assertEquals("hint", p.recentCard());
    onEdt(p::onHide);
  }

  @Test
  void wonKeepsDecimalsWithoutRounding() {
    assertEquals("₩19.99", CustomersPage.won(new BigDecimal("19.99")));
    assertEquals("₩12,000", CustomersPage.won(new BigDecimal("12000.00")));
    assertEquals("₩1,234,567.5", CustomersPage.won(new BigDecimal("1234567.50")));
    assertEquals("-₩1,500.5", CustomersPage.won(new BigDecimal("-1500.50")));
    assertEquals("—", CustomersPage.won(null));
  }

  @Test
  void csvWritesRowsAndAddsExtension(@TempDir Path dir) throws Exception {
    assertEquals(dir.resolve("a.csv"), CustomersPage.csvPath(dir.resolve("a")));
    assertEquals(dir.resolve("b.CSV"), CustomersPage.csvPath(dir.resolve("b.CSV")));
    Path file = dir.resolve("customers.csv");
    CustomersPage.writeCsv(file, TWO);
    String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    assertTrue(text.startsWith("﻿ID,이름,이메일,전화번호,주소,등록일\r\n"), text);
    assertTrue(text.contains("1,김예시,kim@example.com,010-1111-2222,서울,2026-12-11 10:00\r\n"), text);
    assertTrue(text.contains("2,이예시,lee@example.com,,,2026-12-11 10:00\r\n"), text);
  }
}
