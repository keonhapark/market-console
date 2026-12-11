package market.ui.pages.customers;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import market.app.AppContext;
import market.domain.Customer;
import market.domain.CustomerDraft;
import market.domain.Order;
import market.domain.OrderQuery;
import market.domain.OrderStatus;
import market.error.AppException;
import market.event.CustomersChanged;
import market.event.EventBus;
import market.event.OrdersChanged;
import market.service.CustomerService;
import market.service.OrderService;
import market.ui.components.Align;
import market.ui.components.Badge;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.ConfirmDialog;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.FormDialog;
import market.ui.components.FormField;
import market.ui.components.SearchField;
import market.ui.components.Toast;
import market.ui.components.Tone;
import market.ui.components.Ui;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.util.CsvColumn;
import market.util.CsvExporter;

/**
 * 고객 관리 화면(A11, A13 고객 CSV)입니다. 검색, 목록, 등록·수정 대화상자, 삭제, CSV 저장을 하고, 고객을 고르면 최근 주문 5건을 보여 줍니다.
 *
 * <p>DB 호출은 모두 {@link Ui#async}로 하고, 불러오기가 실패하면 빈 목록 대신 오류 상태와 "다시 시도" 버튼을 보여 줍니다.
 */
public final class CustomersPage implements Page {
  /** 최근 주문 패널에 보여 줄 주문 수. */
  static final int RECENT_ORDERS = 5;

  private static final DateTimeFormatter CSV_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  private final CustomerService customers;
  private final OrderService orders;
  private final EventBus events;

  private final JPanel view = new JPanel(new BorderLayout(0, 16));
  private final SearchField search = new SearchField("이름·이메일·전화번호 검색");
  private final DataTable<Customer> table = new DataTable<>(customerColumns());
  private final EmptyState emptyList = new EmptyState("users", "고객이 없습니다", "새 고객을 추가해 보세요");
  private final EmptyState noMatch = new EmptyState("search", "검색 결과가 없습니다", "다른 검색어로 찾아보세요");
  private EmptyState listError;
  private final Button editButton = new Button("수정", "pencil", ButtonKind.SECONDARY);
  private final Button deleteButton = new Button("삭제", "trash-2", ButtonKind.DANGER);

  private final CardLayout recentCards = new CardLayout();
  private final JPanel recentBody = new JPanel(recentCards);
  private final DataTable<Order> recentTable = new DataTable<>(orderColumns());
  private EmptyState recentError = new EmptyState("triangle-alert", "", "");

  private String keyword = "";
  private Integer recentFor;

  /** 늦게 도착한 이전 응답이 새 결과를 덮지 않도록 요청마다 번호를 매깁니다. */
  private int listSeq;

  private int recentSeq;
  private Runnable unsubCustomers;
  private Runnable unsubOrders;

  /**
   * 화면을 만듭니다.
   *
   * @param ctx 서비스 조립
   */
  public CustomersPage(AppContext ctx) {
    this(ctx.customers(), ctx.orders(), ctx.events());
  }

  /** 서비스를 직접 받아 만듭니다(테스트용). */
  CustomersPage(CustomerService customers, OrderService orders, EventBus events) {
    this.customers = customers;
    this.orders = orders;
    this.events = events;
    view.setOpaque(false);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
    view.add(toolbar(), BorderLayout.NORTH);
    view.add(body(), BorderLayout.CENTER);
    table.setEmptyState(emptyList);
    search.onSearch(q -> {
      keyword = q;
      reload();
    });
    table.onRowActivated(this::openEdit);
    table
        .table()
        .getSelectionModel()
        .addListSelectionListener(e -> {
          if (!e.getValueIsAdjusting()) {
            selectionChanged();
          }
        });
    selectionChanged();
  }

  private JComponent toolbar() {
    JPanel bar = new JPanel(new BorderLayout(12, 0));
    bar.setOpaque(false);
    search.setPreferredSize(new Dimension(320, search.getPreferredSize().height));
    bar.add(search, BorderLayout.WEST);
    JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
    actions.setOpaque(false);
    Button csv = new Button("CSV 저장", "download", ButtonKind.SECONDARY);
    csv.addActionListener(e -> exportCsv());
    editButton.addActionListener(
        e -> table.selected().stream().findFirst().ifPresent(this::openEdit));
    deleteButton.addActionListener(
        e -> table.selected().stream().findFirst().ifPresent(this::confirmDelete));
    Button add = new Button("고객 추가", "plus", ButtonKind.PRIMARY);
    add.addActionListener(e -> openCreate());
    actions.add(csv);
    actions.add(editButton);
    actions.add(deleteButton);
    actions.add(add);
    bar.add(actions, BorderLayout.EAST);
    return bar;
  }

  private JComponent body() {
    JPanel body = new JPanel(new BorderLayout(16, 0));
    body.setOpaque(false);
    Card list = new Card();
    list.add(table, BorderLayout.CENTER);
    body.add(list, BorderLayout.CENTER);
    Card recent = new Card("최근 주문");
    recent.setPreferredSize(new Dimension(380, 0));
    recentBody.setOpaque(false);
    recentBody.add(new EmptyState("user", "고객을 선택해 주세요", "목록에서 고객을 고르면 최근 주문 5건을 보여 드립니다"), "hint");
    recentBody.add(recentTable, "list");
    recentBody.add(recentError, "error");
    recentTable.setEmptyState(new EmptyState("receipt", "주문이 없습니다", "이 고객은 아직 주문하지 않았습니다"));
    recent.add(recentBody, BorderLayout.CENTER);
    body.add(recent, BorderLayout.EAST);
    return body;
  }

  private static List<Column<Customer>> customerColumns() {
    return List.of(
        Column.<Customer>number("ID", Customer::id, 7),
        Column.<Customer>text("이름", Customer::name, 14),
        Column.<Customer>text("이메일", Customer::email, 25),
        Column.<Customer>text("전화번호", Customer::phone, 16),
        Column.<Customer>text("주소", Customer::address, 22),
        Column.<Customer>text("등록일", Customer::createdAt, 16));
  }

  private static List<Column<Order>> orderColumns() {
    return List.of(
        Column.<Order>number("주문", o -> "#" + o.id(), 18),
        Column.<Order>text("일시", Order::orderedAt, 34),
        new Column<Order>(
            "상태", o -> o.status().label(), 22, Align.CENTER, null, CustomersPage::statusBadge),
        Column.<Order>number("금액", o -> won(o.totalAmount()), 26));
  }

  private static JComponent statusBadge(Order o) {
    return new Badge(o.status().label(), tone(o.status()));
  }

  /** 주문 상태별 배지 색입니다. */
  static Tone tone(OrderStatus s) {
    return switch (s) {
      case PAID -> Tone.ACCENT;
      case SHIPPED -> Tone.WARNING;
      case DELIVERED -> Tone.SUCCESS;
      case CANCELLED -> Tone.NEUTRAL;
    };
  }

  /** 금액을 반올림하지 않고 ₩와 천 단위 쉼표로 씁니다. 소수는 있을 때만 붙입니다(예: ₩12,000, ₩19.99). */
  static String won(BigDecimal v) {
    if (v == null) {
      return "—";
    }
    DecimalFormat f = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
    String s = f.format(v.abs());
    return (v.signum() < 0 ? "-₩" : "₩") + s;
  }

  /** 고객 목록을 다시 불러옵니다. 검색어가 있으면 검색 결과입니다. */
  void reload() {
    int seq = ++listSeq;
    String q = keyword;
    table.setLoading(true);
    Ui.async(
        () -> q.isEmpty() ? customers.list() : customers.search(q),
        rows -> {
          if (seq != listSeq) {
            return;
          }
          table.setEmptyState(q.isEmpty() ? emptyList : noMatch);
          table.setLoading(false);
          table.setRows(rows);
          selectionChanged();
        },
        e -> {
          if (seq != listSeq) {
            return;
          }
          showListError(e);
        });
  }

  private void showListError(Throwable e) {
    listError = errorState("고객 목록을 불러오지 못했습니다", e, this::reload);
    table.setEmptyState(listError);
    table.setLoading(false);
    table.setRows(List.of());
    selectionChanged();
  }

  /** 실패 이유와 "다시 시도" 버튼이 있는 오류 상태를 만듭니다. */
  private static EmptyState errorState(String title, Throwable e, Runnable retry) {
    return new EmptyState("triangle-alert", title, Ui.messageFor(e)).withAction("다시 시도", retry);
  }

  private void selectionChanged() {
    List<Customer> sel = table.selected();
    boolean one = sel.size() == 1;
    editButton.setEnabled(one);
    deleteButton.setEnabled(one);
    Integer id = one ? sel.get(0).id() : null;
    if (id == null) {
      recentFor = null;
      recentSeq++;
      recentCards.show(recentBody, "hint");
    } else if (!id.equals(recentFor)) {
      recentFor = id;
      reloadRecent();
    }
  }

  /** 고른 고객의 최근 주문 5건을 불러옵니다. 주문 서비스가 아직 없거나 실패하면 오류 상태를 보여 줍니다. */
  void reloadRecent() {
    Integer id = recentFor;
    if (id == null) {
      return;
    }
    int seq = ++recentSeq;
    recentCards.show(recentBody, "list");
    recentTable.setLoading(true);
    Ui.async(
        () -> orders.search(new OrderQuery(null, null, null, id, RECENT_ORDERS)),
        rows -> {
          if (seq != recentSeq) {
            return;
          }
          recentTable.setLoading(false);
          recentTable.setRows(rows);
        },
        e -> {
          if (seq != recentSeq) {
            return;
          }
          recentTable.setLoading(false);
          recentBody.remove(recentError);
          recentError = errorState("최근 주문을 불러오지 못했습니다", e, this::reloadRecent);
          recentBody.add(recentError, "error");
          recentCards.show(recentBody, "error");
          recentBody.revalidate();
        });
  }

  private void openCreate() {
    showForm("고객 추가", null);
  }

  private void openEdit(Customer c) {
    showForm("고객 수정", c);
  }

  private void showForm(String title, Customer current) {
    JTextField name = new JTextField(current == null ? "" : current.name(), 24);
    JTextField email = new JTextField(current == null ? "" : current.email(), 24);
    JTextField phone = new JTextField(current == null ? "" : nz(current.phone()), 24);
    JTextField address = new JTextField(current == null ? "" : nz(current.address()), 24);
    // onSubmit은 백그라운드에서 불리므로 텍스트 칸만 읽습니다.
    Function<FormDialog<Customer>, Customer> submit =
        f -> {
          CustomerDraft d =
              new CustomerDraft(
                  name.getText(), email.getText(), phone.getText(), address.getText());
          return current == null ? customers.create(d) : customers.update(current.id(), d);
        };
    FormDialog<Customer> dialog = new FormDialog<>(title, "저장", submit);
    dialog.add(new FormField("name", "이름", name));
    dialog.add(new FormField("email", "이메일", email));
    dialog.add(new FormField("phone", "전화번호 (010-1234-5678)", phone));
    dialog.add(new FormField("address", "주소", address));
    dialog
        .showDialog(view)
        .ifPresent(saved ->
            Toast.success(view, current == null ? "고객을 추가했습니다" : saved.name() + " 고객 정보를 저장했습니다"));
  }

  private void confirmDelete(Customer c) {
    if (!ConfirmDialog.confirm(view, "고객 삭제", c.name() + " 고객을 삭제합니다.\n되돌릴 수 없습니다.", "삭제", true)) {
      return;
    }
    Ui.async(
        () -> {
          customers.delete(c.id());
          return c;
        },
        done -> Toast.success(view, done.name() + " 고객을 삭제했습니다"));
  }

  private void exportCsv() {
    List<Customer> rows = table.rows();
    JFileChooser chooser = new JFileChooser();
    chooser.setSelectedFile(new java.io.File("customers.csv"));
    chooser.setFileFilter(new FileNameExtensionFilter("CSV 파일", "csv"));
    if (chooser.showSaveDialog(view) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    Path file = csvPath(chooser.getSelectedFile().toPath());
    Ui.async(
        () -> {
          writeCsv(file, rows);
          return rows.size();
        },
        n -> Toast.success(view, "고객 " + n + "명을 CSV로 저장했습니다"));
  }

  /** 확장자가 없으면 .csv를 붙입니다. */
  static Path csvPath(Path chosen) {
    String n = chosen.getFileName().toString();
    return n.toLowerCase(Locale.ROOT).endsWith(".csv") ? chosen : chosen.resolveSibling(n + ".csv");
  }

  /** 지금 목록(검색 결과 그대로)을 CSV로 씁니다. */
  static void writeCsv(Path file, List<Customer> rows) {
    try {
      CsvExporter.write(file, rows, csvColumns());
    } catch (IOException e) {
      throw new AppException("CSV 파일을 저장하지 못했습니다. 경로와 권한을 확인해 주세요.", e);
    }
  }

  private static List<CsvColumn<Customer>> csvColumns() {
    return List.of(
        new CsvColumn<>("ID", c -> String.valueOf(c.id())),
        new CsvColumn<>("이름", Customer::name),
        new CsvColumn<>("이메일", Customer::email),
        new CsvColumn<>("전화번호", c -> nz(c.phone())),
        new CsvColumn<>("주소", c -> nz(c.address())),
        new CsvColumn<>("등록일", c -> time(c.createdAt())));
  }

  private static String time(LocalDateTime t) {
    return t == null ? "" : CSV_TIME.format(t);
  }

  private static String nz(String s) {
    return s == null ? "" : s;
  }

  @Override
  public String id() {
    return "customers";
  }

  @Override
  public String title() {
    return "고객";
  }

  @Override
  public String icon() {
    return "users";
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
    reload();
    unsubscribe();
    unsubCustomers = events.subscribe(CustomersChanged.class, e -> Ui.onEdt(this::reload));
    unsubOrders = events.subscribe(OrdersChanged.class, e -> Ui.onEdt(this::reloadRecent));
  }

  @Override
  public void onHide() {
    unsubscribe();
  }

  private void unsubscribe() {
    if (unsubCustomers != null) {
      unsubCustomers.run();
      unsubCustomers = null;
    }
    if (unsubOrders != null) {
      unsubOrders.run();
      unsubOrders = null;
    }
  }

  // ---- 테스트용 조회 ----

  DataTable<Customer> table() {
    return table;
  }

  DataTable<Order> recentTable() {
    return recentTable;
  }

  EmptyState listError() {
    return listError;
  }

  EmptyState recentError() {
    return recentError;
  }

  /** 최근 주문 패널에 지금 보이는 상태("hint", "list", "error")입니다. */
  String recentCard() {
    for (java.awt.Component c : recentBody.getComponents()) {
      if (c.isVisible()) {
        return c == recentTable ? "list" : c == recentError ? "error" : "hint";
      }
    }
    return "hint";
  }

  boolean subscribed() {
    return unsubCustomers != null;
  }
}
