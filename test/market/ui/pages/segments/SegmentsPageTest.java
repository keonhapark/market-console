package market.ui.pages.segments;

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
import market.domain.CustomerSegment;
import market.domain.Segment;
import market.domain.SegmentSummary;
import market.event.EventBus;
import market.event.OrdersChanged;
import market.service.SegmentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 고객 등급 화면 테스트. 가짜 등급 서비스로 카드·필터·오류 상태·이벤트 구독을 확인합니다. */
class SegmentsPageTest {
  private static final LocalDateTime T = LocalDateTime.of(2026, 12, 1, 10, 0);

  private static CustomerSegment row(int id, Segment s, String amount) {
    return new CustomerSegment(id, "고객" + id, 5, 4, 3, 2, new BigDecimal(amount), T, T, s);
  }

  private static final List<CustomerSegment> ROWS =
      List.of(
          row(1, Segment.VIP, "1000.50"),
          row(2, Segment.VIP, "500.00"),
          row(3, Segment.AT_RISK, "300.00"),
          row(4, Segment.REGULAR, "200.00"));

  /** 고정 목록을 돌려주거나 failing이면 아직 없는 DAO처럼 실패하는 가짜 서비스입니다. */
  private static final class FakeSegments implements SegmentService {
    final AtomicInteger calls = new AtomicInteger();
    volatile boolean failing;
    volatile List<CustomerSegment> rows = ROWS;

    @Override
    public List<CustomerSegment> segments() {
      calls.incrementAndGet();
      if (failing) {
        throw new UnsupportedOperationException("AnalyticsDao.rfm은(는) 아직 구현되지 않았습니다");
      }
      return rows;
    }

    @Override
    public List<SegmentSummary> summary() {
      if (failing) {
        throw new UnsupportedOperationException();
      }
      // 화면 테스트라 서비스 계산을 흉내 낸 값입니다(실제 계산은 SegmentServiceTest가 확인합니다).
      BigDecimal total =
          rows.stream().map(CustomerSegment::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
      List<SegmentSummary> out = new ArrayList<>();
      for (Segment s : Segment.values()) {
        List<CustomerSegment> of = rows.stream().filter(r -> r.segment() == s).toList();
        BigDecimal rev =
            of.stream().map(CustomerSegment::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        double share = total.signum() == 0 ? 0.0 : rev.doubleValue() / total.doubleValue();
        out.add(new SegmentSummary(s, of.size(), rev, share));
      }
      return out;
    }
  }

  private final FakeSegments service = new FakeSegments();
  private final EventBus bus = new EventBus();

  private SegmentsPage show() throws Exception {
    SegmentsPage[] p = new SegmentsPage[1];
    onEdt(() -> {
      p[0] = new SegmentsPage(service, bus);
      p[0].onShow();
    });
    return p[0];
  }

  @Test
  void showsCardsAndTable() throws Exception {
    SegmentsPage p = show();
    await("표", () -> p.table().rows().size() == 4);
    onEdt(() -> {
      assertEquals("2명", p.countText(Segment.VIP));
      assertEquals("매출 비중 75.0%", p.shareText(Segment.VIP));
      assertEquals("0명", p.countText(Segment.NEW));
      assertEquals("매출 비중 0.0%", p.shareText(Segment.NEW));
      assertEquals("content", p.visibleCard());
    });
    onEdt(p::onHide);
  }

  @Test
  void filterShowsOnlyChosenSegment() throws Exception {
    SegmentsPage p = show();
    await("표", () -> p.table().rows().size() == 4);
    onEdt(() -> p.filter().setSelectedIndex(Segment.VIP.ordinal() + 1));
    onEdt(() -> assertEquals(List.of(ROWS.get(0), ROWS.get(1)), p.table().rows()));
    onEdt(() -> p.filter().setSelectedIndex(Segment.LOYAL.ordinal() + 1));
    onEdt(() -> assertTrue(p.table().rows().isEmpty()));
    onEdt(() -> p.filter().setSelectedIndex(0));
    onEdt(() -> assertEquals(4, p.table().rows().size()));
    onEdt(p::onHide);
  }

  @Test
  void noOrdersShowsZeroCardsNotError() throws Exception {
    service.rows = List.of();
    SegmentsPage p = show();
    await("빈 결과", () -> "0명".equals(p.countText(Segment.VIP)));
    onEdt(() -> {
      assertEquals("content", p.visibleCard());
      assertTrue(p.table().rows().isEmpty());
      for (Segment s : Segment.values()) {
        assertEquals("매출 비중 0.0%", p.shareText(s));
      }
    });
    onEdt(p::onHide);
  }

  @Test
  void failureShowsErrorAndRetryRecovers() throws Exception {
    service.failing = true;
    SegmentsPage p = show();
    await("오류 상태", () -> "error".equals(p.visibleCard()));
    assertEquals("고객 등급을 불러오지 못했습니다", p.error().title());
    service.failing = false;
    onEdt(p::reload);
    await("재시도 성공", () -> "content".equals(p.visibleCard()) && p.table().rows().size() == 4);
    onEdt(p::onHide);
  }

  @Test
  void ordersChangedReloadsUntilHidden() throws Exception {
    SegmentsPage p = show();
    await("표", () -> p.table().rows().size() == 4);
    int before = service.calls.get();
    bus.publish(new OrdersChanged());
    await("다시 계산", () -> service.calls.get() > before);
    onEdt(p::onHide);
    assertFalse(p.subscribed());
    int afterHide = service.calls.get();
    bus.publish(new OrdersChanged());
    Thread.sleep(100);
    assertEquals(afterHide, service.calls.get());
  }

  @Test
  void formatsKeepDecimals() {
    assertEquals("₩1,000.5", SegmentsPage.won(new BigDecimal("1000.50")));
    assertEquals("₩0", SegmentsPage.won(BigDecimal.ZERO));
    assertEquals("12.3%", SegmentsPage.percent(0.1234));
    assertEquals("0.0%", SegmentsPage.percent(0.0));
  }

  @Test
  void csvKeepsExactAmounts(@TempDir Path dir) throws Exception {
    Path file = dir.resolve("vip.csv");
    SegmentsPage.writeCsv(file, ROWS.subList(0, 2));
    String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    assertTrue(text.startsWith("﻿고객 ID,이름,등급,R,F,M,주문 수,매출,첫 주문,최근 주문\r\n"), text);
    assertTrue(
        text.contains("1,고객1,VIP,5,4,3,2,1000.50,2026-12-01 10:00,2026-12-01 10:00\r\n"), text);
  }
}
