package market.ui.pages.orders;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import market.app.AppContext;
import market.domain.Order;
import market.domain.OrderQuery;
import market.domain.OrderStatus;
import market.error.ValidationException;
import market.event.OrdersChanged;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.ConfirmDialog;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.SegmentedControl;
import market.ui.components.Toast;
import market.ui.components.Ui;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.util.CsvColumn;

/** 주문 관리 화면(A12, A13)입니다. 상태·기간 필터, 목록, 상세, 새 주문, 상태 변경, CSV를 제공합니다. */
public final class OrdersPage implements Page {
  private static final int LIMIT = 500;

  private final AppContext ctx;
  private final SegmentedControl status =
      new SegmentedControl("전체", "결제 완료", "배송 중", "배송 완료", "취소");
  private final JTextField from = new JTextField(9);
  private final JTextField to = new JTextField(9);
  private final DataTable<Order> table =
      new DataTable<>(
          List.of(
              Column.<Order>number("주문", Order::id, 10),
              Column.<Order>text("일시", Order::orderedAt, 28),
              Column.<Order>text("고객", Order::customerName, 22),
              Column.<Order>text("상태", o -> o.status().label(), 16),
              Column.<Order>number("금액", Order::totalAmount, 24)));
  private final OrderDetailPanel detail = new OrderDetailPanel(this::change);
  private final RetryPanel view;
  private final Timer refresh = PageSupport.coalesce(this::reload);
  private Runnable unsubscribe;
  private Integer focusOrderId;
  private int sequence;

  /**
   * 주문 화면을 만듭니다.
   *
   * @param ctx 서비스
   */
  public OrdersPage(AppContext ctx) {
    this.ctx = ctx;
    table.setRowKey(Order::id);
    table.setEmptyState(new EmptyState("receipt", "주문이 없습니다", "조건을 바꾸거나 새 주문을 만들어 보세요"));
    table
        .table()
        .getSelectionModel()
        .addListSelectionListener(e -> {
          List<Order> sel = table.selected();
          detail.show(sel.isEmpty() ? null : sel.get(0));
        });
    status.onChange(i -> reload());
    from.addActionListener(e -> reload());
    to.addActionListener(e -> reload());

    Button apply = new Button("조회", "search", ButtonKind.SECONDARY);
    apply.addActionListener(e -> reload());
    Button create = new Button("새 주문", "plus", ButtonKind.PRIMARY);
    JPanel content = new JPanel(new BorderLayout(16, 12));
    content.setOpaque(false);
    create.addActionListener(e -> NewOrderDialog.open(ctx, content));
    Button csv = new Button("CSV", "download", ButtonKind.GHOST);
    csv.addActionListener(e -> export(content));
    content.add(
        PageSupport.row(status, new JLabel("기간"), from, new JLabel("~"), to, apply, create, csv),
        BorderLayout.NORTH);
    Card tableCard = new Card();
    tableCard.add(table, BorderLayout.CENTER);
    content.add(tableCard, BorderLayout.CENTER);
    content.add(detail, BorderLayout.EAST);
    view = new RetryPanel(content);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
  }

  @Override
  public String id() {
    return "orders";
  }

  @Override
  public String title() {
    return "주문";
  }

  @Override
  public String icon() {
    return "shopping-cart";
  }

  @Override
  public NavGroup group() {
    return NavGroup.OPERATIONS;
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void onShow() {
    unsubscribe =
        ctx.events()
            .subscribe(
                OrdersChanged.class,
                e ->
                    Ui.onEdt(() -> {
                      if (!refresh.isRunning()) {
                        refresh.start();
                      }
                    }));
    reload();
  }

  @Override
  public void onHide() {
    if (unsubscribe != null) {
      unsubscribe.run();
      unsubscribe = null;
    }
    refresh.stop();
  }

  @Override
  public void onArgument(Object arg) {
    // 명령 팔레트·대시보드에서 주문 번호나 주문을 넘기면 그 주문의 상세를 보입니다.
    Integer id = null;
    if (arg instanceof Integer i) {
      id = i;
    } else if (arg instanceof Order o) {
      id = o.id();
    }
    if (id != null) {
      focusOrderId = id;
      status.setSelectedIndex(0);
      from.setText("");
      to.setText("");
      if (unsubscribe != null) {
        reload();
      }
    }
  }

  private OrderQuery query() {
    int i = status.selectedIndex();
    OrderStatus s = i <= 0 ? null : OrderStatus.values()[i - 1];
    return new OrderQuery(
        s,
        PageSupport.parseDate("from", from.getText()),
        PageSupport.parseDate("to", to.getText()),
        null,
        LIMIT);
  }

  private void reload() {
    OrderQuery q;
    try {
      q = query();
    } catch (ValidationException e) {
      Toast.error(view, e.getMessage());
      return;
    }
    int mine = ++sequence;
    Integer focus = focusOrderId;
    focusOrderId = null;
    Ui.async(
        () -> {
          List<Order> rows = new ArrayList<>(ctx.orders().search(q));
          if (focus != null && rows.stream().noneMatch(o -> o.id() == focus)) {
            rows.add(0, ctx.orders().get(focus));
          }
          return rows;
        },
        rows -> {
          if (mine != sequence) {
            return;
          }
          view.showContent();
          table.setRows(rows);
          if (focus != null) {
            for (int i = 0; i < rows.size(); i++) {
              if (rows.get(i).id() == focus) {
                table.table().setRowSelectionInterval(i, i);
              }
            }
          }
          List<Order> sel = table.selected();
          detail.show(sel.isEmpty() ? null : sel.get(0));
        },
        error -> {
          // 입력 오류(기간 역전 등)는 토스트만으로 충분하고, 그 밖의 실패는 재시도 화면을 보입니다.
          if (mine == sequence && !(error instanceof ValidationException)) {
            view.showError(error, this::reload);
          }
        });
  }

  private void change(Order o, OrderStatus next) {
    if (next == OrderStatus.CANCELLED
        && !ConfirmDialog.confirm(view, "주문 취소", "취소하면 재고를 되돌립니다", "주문 취소", true)) {
      return;
    }
    Ui.async(
        () -> ctx.orders().changeStatus(o.id(), next),
        changed -> {
          Toast.success(view, "주문 #" + changed.id() + ": " + changed.status().label());
          reload();
        },
        error -> reload());
  }

  private void export(JComponent parent) {
    PageSupport.saveCsv(
        parent,
        "orders.csv",
        table.rows(),
        List.of(
            new CsvColumn<Order>("주문번호", o -> String.valueOf(o.id())),
            new CsvColumn<Order>("일시", o -> o.orderedAt().toString()),
            new CsvColumn<Order>("고객", Order::customerName),
            new CsvColumn<Order>("상태", o -> o.status().label()),
            new CsvColumn<Order>("금액", o -> o.totalAmount().toPlainString())));
  }
}
