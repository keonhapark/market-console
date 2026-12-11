package market.ui.pages.stockins;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.time.LocalDate;
import java.util.List;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;
import market.app.AppContext;
import market.domain.Product;
import market.domain.ProductQuery;
import market.domain.StockIn;
import market.domain.StockInStatus;
import market.event.StockInsChanged;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.FormDialog;
import market.ui.components.FormField;
import market.ui.components.QuantityField;
import market.ui.components.SegmentedControl;
import market.ui.components.Toast;
import market.ui.components.Ui;
import market.ui.pages.orders.PageSupport;
import market.ui.pages.orders.RetryPanel;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.util.CsvColumn;

/** 입고 관리 화면(A09)입니다. 예정·확정 목록, 입고 예정 등록, 확정, CSV를 제공합니다. */
public final class StockInsPage implements Page {
  private final AppContext ctx;
  private final SegmentedControl tabs = new SegmentedControl("예정", "확정");
  private final DataTable<StockIn> table =
      new DataTable<>(
          List.of(
              Column.<StockIn>number("번호", StockIn::id, 8),
              Column.<StockIn>text("상품", StockIn::productName, 28),
              Column.<StockIn>number("수량", StockIn::quantity, 10),
              Column.<StockIn>text("예정일", StockIn::expectedDate, 14),
              Column.<StockIn>text("입고 일시", StockIn::receivedAt, 18),
              Column.<StockIn>text("메모", StockIn::memo, 22)));
  private final Button receive = new Button("입고 확정", "check", ButtonKind.SECONDARY);
  private final RetryPanel view;
  private Runnable unsubscribe;
  private int sequence;

  /**
   * 입고 화면을 만듭니다.
   *
   * @param ctx 서비스
   */
  public StockInsPage(AppContext ctx) {
    this.ctx = ctx;
    table.setRowKey(StockIn::id);
    table.setEmptyState(new EmptyState("truck", "입고 내역이 없습니다", "입고 예정을 등록해 보세요"));
    table.table().getSelectionModel().addListSelectionListener(e -> updateButtons());
    tabs.onChange(i -> reload());
    receive.addActionListener(e -> receiveSelected());
    Button plan = new Button("입고 예정 등록", "plus", ButtonKind.PRIMARY);
    JPanel content = new JPanel(new BorderLayout(0, 12));
    content.setOpaque(false);
    plan.addActionListener(e -> openPlanDialog(content));
    Button csv = new Button("CSV", "download", ButtonKind.GHOST);
    csv.addActionListener(e -> export(content));
    content.add(PageSupport.row(tabs, plan, receive, csv), BorderLayout.NORTH);
    Card tableCard = new Card();
    tableCard.add(table, BorderLayout.CENTER);
    content.add(tableCard, BorderLayout.CENTER);
    view = new RetryPanel(content);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
    updateButtons();
  }

  @Override
  public String id() {
    return "stockins";
  }

  @Override
  public String title() {
    return "입고";
  }

  @Override
  public String icon() {
    return "truck";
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
    unsubscribe = ctx.events().subscribe(StockInsChanged.class, e -> Ui.onEdt(this::reload));
    reload();
  }

  @Override
  public void onHide() {
    if (unsubscribe != null) {
      unsubscribe.run();
      unsubscribe = null;
    }
  }

  private void reload() {
    StockInStatus s = tabs.selectedIndex() == 1 ? StockInStatus.RECEIVED : StockInStatus.PLANNED;
    int mine = ++sequence;
    Ui.async(
        () -> ctx.stockIns().list(s),
        rows -> {
          if (mine == sequence) {
            view.showContent();
            table.setRows(rows);
            updateButtons();
          }
        },
        error -> {
          if (mine == sequence) {
            view.showError(error, this::reload);
          }
        });
  }

  private void updateButtons() {
    List<StockIn> sel = table.selected();
    receive.setEnabled(!sel.isEmpty() && sel.get(0).status() == StockInStatus.PLANNED);
  }

  private void receiveSelected() {
    List<StockIn> sel = table.selected();
    if (sel.isEmpty()) {
      return;
    }
    StockIn s = sel.get(0);
    receive.setEnabled(false);
    Ui.async(
        () -> ctx.stockIns().receive(s.id()),
        done -> Toast.success(view, done.productName() + " " + done.quantity() + "개를 입고했습니다"),
        error -> reload());
  }

  private void openPlanDialog(Component parent) {
    Ui.async(
        () -> ctx.products().search(ProductQuery.all()),
        products -> showPlanDialog(parent, products));
  }

  private void showPlanDialog(Component parent, List<Product> products) {
    JComboBox<Product> box = new JComboBox<>(products.toArray(Product[]::new));
    box.setPreferredSize(new Dimension(320, 32));
    box.setRenderer(
        new DefaultListCellRenderer() {
          private static final long serialVersionUID = 1L;

          @Override
          public Component getListCellRendererComponent(
              JList<?> list, Object v, int i, boolean sel, boolean focus) {
            Object text = v instanceof Product p ? p.name() + " · 재고 " + p.stock() : v;
            return super.getListCellRendererComponent(list, text, i, sel, focus);
          }
        });
    // 저장 작업은 화면 스레드 밖에서 돌기 때문에 고른 상품 ID를 미리 담아 둡니다.
    int[] productId = {products.isEmpty() ? 0 : products.get(0).id()};
    box.addActionListener(e -> {
      if (box.getSelectedItem() instanceof Product p) {
        productId[0] = p.id();
      }
    });
    QuantityField quantity = new QuantityField("quantity");
    JTextField expected = new JTextField(LocalDate.now().plusDays(3).toString());
    JTextField memo = new JTextField();
    FormDialog<StockIn> dialog =
        new FormDialog<>(
            "입고 예정 등록",
            "등록",
            f ->
                ctx.stockIns()
                    .plan(
                        productId[0],
                        quantity.value(),
                        PageSupport.parseDate("expected", expected.getText()),
                        memo.getText()));
    dialog.add(new FormField("productId", "상품", box));
    dialog.add(new FormField("quantity", "수량", quantity));
    dialog.add(new FormField("expected", "예정일 (yyyy-MM-dd)", expected));
    dialog.add(new FormField("memo", "메모", memo));
    dialog.showDialog(parent).ifPresent(s -> Toast.success(parent, "입고 예정을 등록했습니다"));
  }

  private void export(Component parent) {
    PageSupport.saveCsv(
        parent,
        "stock-ins.csv",
        table.rows(),
        List.of(
            new CsvColumn<StockIn>("번호", s -> String.valueOf(s.id())),
            new CsvColumn<StockIn>("상품", StockIn::productName),
            new CsvColumn<StockIn>("수량", s -> String.valueOf(s.quantity())),
            new CsvColumn<StockIn>("상태", s -> s.status() == StockInStatus.PLANNED ? "예정" : "확정"),
            new CsvColumn<StockIn>(
                "예정일", s -> s.expectedDate() == null ? "" : s.expectedDate().toString()),
            new CsvColumn<StockIn>(
                "입고 일시", s -> s.receivedAt() == null ? "" : s.receivedAt().toString()),
            new CsvColumn<StockIn>("메모", s -> s.memo() == null ? "" : s.memo())));
  }
}
