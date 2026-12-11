package market.ui.pages.orders;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.JLabel;
import javax.swing.JPanel;
import market.domain.Order;
import market.domain.OrderItem;
import market.domain.OrderStatus;
import market.ui.Formats;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.DataTable;

/** 고른 주문의 상세와 상태 변경 단추입니다. */
public final class OrderDetailPanel extends Card {
  private static final long serialVersionUID = 1L;

  private final JLabel head = new JLabel("주문을 고르면 상세가 보입니다");
  private final DataTable<OrderItem> items =
      new DataTable<>(
          List.of(
              Column.<OrderItem>text("상품", OrderItem::productName, 44),
              Column.<OrderItem>number("수량", OrderItem::quantity, 18),
              Column.<OrderItem>number("단가", OrderItem::unitPrice, 38)));
  private final Button advance = new Button("배송 시작", "truck", ButtonKind.SECONDARY);
  private final Button cancel = new Button("주문 취소", "circle-x", ButtonKind.DANGER);
  private transient Order order;

  /**
   * 상세 패널을 만듭니다.
   *
   * @param onChange (주문, 바꿀 상태)를 받는 동작
   */
  public OrderDetailPanel(BiConsumer<Order, OrderStatus> onChange) {
    super("주문 상세");
    setPreferredSize(new Dimension(380, 400));
    items.setRowKey(OrderItem::id);
    advance.addActionListener(e -> onChange.accept(order, next(order.status())));
    cancel.addActionListener(e -> onChange.accept(order, OrderStatus.CANCELLED));
    JPanel body = new JPanel(new BorderLayout(0, 8));
    body.setOpaque(false);
    body.add(head, BorderLayout.NORTH);
    body.add(items, BorderLayout.CENTER);
    body.add(PageSupport.row(advance, cancel), BorderLayout.SOUTH);
    add(body, BorderLayout.CENTER);
    show(null);
  }

  /**
   * 주문을 보입니다.
   *
   * @param o 주문. null이면 안내만 보입니다
   */
  public void show(Order o) {
    order = o;
    if (o == null) {
      head.setText("주문을 고르면 상세가 보입니다");
      items.setRows(List.of());
    } else {
      head.setText(
          "#"
              + o.id()
              + "  "
              + o.customerName()
              + " · "
              + o.status().label()
              + " · "
              + Formats.won(o.totalAmount()));
      items.setRows(o.items());
    }
    OrderStatus to = o == null ? null : next(o.status());
    advance.setEnabled(to != null);
    advance.setText(to == OrderStatus.DELIVERED ? "배송 완료" : "배송 시작");
    cancel.setEnabled(
        o != null && (o.status() == OrderStatus.PAID || o.status() == OrderStatus.SHIPPED));
  }

  private static OrderStatus next(OrderStatus s) {
    if (s == OrderStatus.PAID) {
      return OrderStatus.SHIPPED;
    }
    return s == OrderStatus.SHIPPED ? OrderStatus.DELIVERED : null;
  }
}
