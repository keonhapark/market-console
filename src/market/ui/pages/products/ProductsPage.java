package market.ui.pages.products;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import market.app.AppContext;
import market.domain.Category;
import market.domain.Product;
import market.domain.ProductQuery;
import market.domain.ProductSort;
import market.error.AppException;
import market.error.ValidationException;
import market.event.CategoriesChanged;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.ui.components.Align;
import market.ui.components.Badge;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Column;
import market.ui.components.ConfirmDialog;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.FormDialog;
import market.ui.components.SearchField;
import market.ui.components.Toast;
import market.ui.components.Tone;
import market.ui.components.Ui;
import market.ui.pages.common.FormInputs;
import market.ui.pages.common.LoadPanel;
import market.ui.pages.common.MoneyText;
import market.ui.pages.common.Reloader;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.ui.theme.Theme;

/** 상품 화면(A01~A04, A06, A13, 기존 등록·수정·삭제·검색)입니다. 정렬과 필터는 모두 서버(SQL)에서 합니다. */
public final class ProductsPage implements Page {
  private static final int GAP = 8;
  private static final int FILTER_DELAY_MS = 300;

  private final AppContext ctx;
  private final JPanel view = new JPanel(new BorderLayout(0, 12));
  private final SearchField search = new SearchField("상품명 검색");
  private final DefaultComboBoxModel<ProductForm.Choice> categoryModel =
      new DefaultComboBoxModel<>();
  private final JComboBox<ProductForm.Choice> categoryBox = new JComboBox<>(categoryModel);
  private final JTextField minPrice = new JTextField(6);
  private final JTextField maxPrice = new JTextField(6);
  private final JTextField maxStock = new JTextField(4);
  private final JCheckBox belowSafety = new JCheckBox("안전재고 미만");
  private final JLabel filterError = new JLabel(" ");
  private final DataTable<Product> table;
  private final LoadPanel body;
  private final Reloader<Data> reloader;
  private final Timer filterDelay = new Timer(FILTER_DELAY_MS, e -> reload());
  private final List<Runnable> subscriptions = new ArrayList<>();

  private List<Category> categories = List.of();
  private Integer categoryId;
  private ProductSort sort = ProductSort.ID;
  private boolean ascending = true;
  private boolean fillingCategories;

  /** 화면 데이터입니다. */
  private record Data(List<Category> categories, List<Product> products) {}

  /**
   * 화면을 만듭니다.
   *
   * @param ctx 서비스 조립
   */
  public ProductsPage(AppContext ctx) {
    this.ctx = ctx;
    this.table = buildTable();
    this.body = new LoadPanel(table, this::reload);
    this.reloader = new Reloader<>(this::loadTask, this::show, body::showError);
    filterDelay.setRepeats(false);
    view.setOpaque(false);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
    JPanel top = new JPanel(new GridLayout(0, 1, 0, GAP));
    top.setOpaque(false);
    top.add(filterRow());
    top.add(actionRow());
    view.add(top, BorderLayout.NORTH);
    view.add(body.view(), BorderLayout.CENTER);
  }

  private DataTable<Product> buildTable() {
    DataTable<Product> t =
        new DataTable<>(
            List.of(
                Column.<Product>number("ID", Product::id, 7).sortable(ProductSort.ID),
                Column.<Product>text("이름", Product::name, 34).sortable(ProductSort.NAME),
                Column.<Product>text(
                    "카테고리", p -> p.categoryName() == null ? "미분류" : p.categoryName(), 18),
                // 공용 표의 금액 형식은 정수로 반올림하므로 직접 만든 문자열을 오른쪽 정렬로 보여 줍니다.
                new Column<Product>(
                    "가격", p -> MoneyText.won(p.price()), 16, Align.RIGHT, ProductSort.PRICE, null),
                Column.<Product>number("재고", Product::stock, 11).sortable(ProductSort.STOCK),
                new Column<Product>(
                    "상태", p -> null, 14, Align.CENTER, null, ProductsPage::stockBadge)));
    t.setEmptyState(new EmptyState("package", "상품이 없습니다", "필터를 바꾸거나 새 상품을 등록해 주세요"));
    t.onSortRequested((key, asc) -> {
      sort = (ProductSort) key;
      ascending = asc;
      reload();
    });
    t.onRowActivated(p -> openDetails(p.id()));
    t.addBulkAction("선택 CSV 저장", this::exportRows);
    t.addBulkAction("선택 삭제", this::delete);
    return t;
  }

  static JComponent stockBadge(Product p) {
    if (p.stock() == 0) {
      return new Badge("품절", Tone.DANGER);
    }
    return p.stock() < p.safetyStock()
        ? new Badge("부족", Tone.WARNING)
        : new Badge("정상", Tone.SUCCESS);
  }

  private JPanel filterRow() {
    categoryModel.addElement(new ProductForm.Choice(null, "모든 카테고리"));
    categoryBox.addActionListener(e -> {
      if (!fillingCategories) {
        int i = categoryBox.getSelectedIndex();
        categoryId = i < 0 ? null : categoryModel.getElementAt(i).id();
        reload();
      }
    });
    search.setColumns(13); // 최소 창 너비(960px)에서도 필터 한 줄이 잘리지 않는 너비입니다.
    search.onSearch(q -> reload());
    belowSafety.setOpaque(false);
    belowSafety.addActionListener(e -> reload());
    DocumentListener typing =
        new DocumentListener() {
          @Override
          public void insertUpdate(DocumentEvent e) {
            filterDelay.restart();
          }

          @Override
          public void removeUpdate(DocumentEvent e) {
            filterDelay.restart();
          }

          @Override
          public void changedUpdate(DocumentEvent e) {
            filterDelay.restart();
          }
        };
    for (JTextField f : List.of(minPrice, maxPrice, maxStock)) {
      f.getDocument().addDocumentListener(typing);
    }
    JPanel row = row();
    row.add(search);
    row.add(categoryBox);
    row.add(new JLabel("가격"));
    row.add(minPrice);
    row.add(new JLabel("~"));
    row.add(maxPrice);
    row.add(new JLabel("재고 ≤"));
    row.add(maxStock);
    row.add(belowSafety);
    return row;
  }

  private JPanel actionRow() {
    Button add = new Button("새 상품", "plus", ButtonKind.PRIMARY);
    add.addActionListener(
        e -> finishSave(ProductForm.create(ctx.products(), categories), "상품을 등록했습니다"));
    Button price = new Button("가격·재고 수정", "pencil", ButtonKind.SECONDARY);
    price.addActionListener(e -> withOneSelected(p -> openPriceAndStock(p.id())));
    Button details = new Button("상세 수정", "pencil", ButtonKind.SECONDARY);
    details.addActionListener(e -> withOneSelected(p -> openDetails(p.id())));
    Button remove = new Button("삭제", "trash-2", ButtonKind.DANGER);
    remove.addActionListener(e -> {
      if (table.selected().isEmpty()) {
        Toast.info(view, "삭제할 상품을 골라 주세요");
      } else {
        delete(table.selected());
      }
    });
    Button csv = new Button("CSV 내보내기", "download", ButtonKind.GHOST);
    csv.addActionListener(e -> exportAll());
    filterError.setForeground(Theme.tokens().danger());
    JPanel row = row();
    row.add(add);
    row.add(price);
    row.add(details);
    row.add(remove);
    row.add(csv);
    row.add(filterError);
    return row;
  }

  private static JPanel row() {
    JPanel p = new JPanel(new FlowLayout(FlowLayout.LEADING, GAP, 0));
    p.setOpaque(false);
    return p;
  }

  /** 지금 필터 칸의 값으로 검색 조건을 만듭니다. 형식이 틀리면 ValidationException입니다. */
  ProductQuery query() {
    String min = minPrice.getText().strip();
    String max = maxPrice.getText().strip();
    String stock = maxStock.getText().strip();
    return new ProductQuery(
        search.getText().strip(),
        min.isEmpty() ? null : FormInputs.money("minPrice", "최저가", min),
        max.isEmpty() ? null : FormInputs.money("maxPrice", "최고가", max),
        stock.isEmpty() ? null : FormInputs.quantity("maxStock", "재고 기준", stock),
        belowSafety.isSelected(),
        categoryId,
        sort,
        ascending);
  }

  /** 다시 불러옵니다. 필터 값이 잘못되면 DB를 부르지 않고 이유를 보여 줍니다. */
  void reload() {
    filterError.setForeground(Theme.tokens().danger());
    try {
      ProductQuery q = query();
      if (q.minPrice() != null
          && q.maxPrice() != null
          && q.minPrice().compareTo(q.maxPrice()) > 0) {
        throw new ValidationException("minPrice", "최저가가 최고가보다 큽니다");
      }
      filterError.setText(" ");
      reloader.reload();
    } catch (ValidationException e) {
      filterError.setText(e.getMessage());
    }
  }

  private java.util.function.Supplier<Data> loadTask() {
    ProductQuery q;
    try {
      q = query();
    } catch (ValidationException e) {
      // 입력 중인 값이 잠깐 잘못된 상태에서 다시 불러올 때입니다. 실패로 처리해 이유를 알립니다.
      return () -> {
        throw e;
      };
    }
    return () -> new Data(ctx.categories().list(), ctx.products().search(q));
  }

  private void show(Data data) {
    fillCategories(data.categories());
    List<Integer> selected = table.selected().stream().map(Product::id).toList();
    table.setRows(data.products());
    // 자동 새로 고침이 선택을 지우지 않도록 같은 ID를 다시 고릅니다.
    for (int i = 0; i < data.products().size(); i++) {
      if (selected.contains(data.products().get(i).id())) {
        table.table().addRowSelectionInterval(i, i);
      }
    }
    body.showContent();
  }

  private void fillCategories(List<Category> list) {
    categories = list;
    fillingCategories = true;
    try {
      categoryModel.removeAllElements();
      categoryModel.addElement(new ProductForm.Choice(null, "모든 카테고리"));
      list.forEach(c -> categoryModel.addElement(new ProductForm.Choice(c.id(), c.name())));
      int index = 0;
      for (int i = 1; i < categoryModel.getSize(); i++) {
        if (Objects.equals(categoryModel.getElementAt(i).id(), categoryId)) {
          index = i;
        }
      }
      categoryBox.setSelectedIndex(index);
    } finally {
      fillingCategories = false;
    }
  }

  /**
   * 이 카테고리의 상품만 보도록 필터를 겁니다(카테고리 화면에서 부릅니다).
   *
   * @param id 카테고리 ID, null이면 전체
   */
  public void filterByCategory(Integer id) {
    categoryId = id;
    search.setText("");
    minPrice.setText("");
    maxPrice.setText("");
    maxStock.setText("");
    belowSafety.setSelected(false);
    fillCategories(categories);
    reload();
  }

  private void withOneSelected(java.util.function.Consumer<Product> action) {
    List<Product> selected = table.selected();
    if (selected.size() == 1) {
      action.accept(selected.get(0));
    } else {
      Toast.info(view, "수정할 상품을 하나만 골라 주세요");
    }
  }

  private void openPriceAndStock(int id) {
    // 표의 값이 낡았을 수 있어, 폼은 지금 DB 값으로 엽니다.
    Ui.async(
        () -> ctx.products().get(id),
        p -> finishSave(ProductForm.priceAndStock(ctx.products(), p), "가격·재고를 저장했습니다"),
        e -> reload());
  }

  private void openDetails(int id) {
    Ui.async(
        () -> ctx.products().get(id),
        p -> finishSave(ProductForm.details(ctx.products(), p, categories), "상품 정보를 저장했습니다"),
        e -> reload());
  }

  private void finishSave(FormDialog<Boolean> dialog, String message) {
    dialog.showDialog(view).ifPresent(saved -> afterSave(saved, message));
  }

  /** 저장 결과를 알리고 다시 불러옵니다. false는 그사이 재고가 바뀐 경우입니다. */
  void afterSave(boolean saved, String message) {
    if (saved) {
      Toast.success(view, message);
    } else {
      Toast.error(view, "다른 곳에서 재고가 바뀌었습니다. 새로 고친 값을 확인한 뒤 다시 시도해 주세요");
    }
    reload();
  }

  private void delete(List<Product> targets) {
    String what =
        targets.size() == 1 ? "'" + targets.get(0).name() + "' 상품" : "상품 " + targets.size() + "개";
    if (!ConfirmDialog.confirm(view, "상품 삭제", what + "을 삭제합니다. 되돌릴 수 없습니다", "삭제", true)) {
      return;
    }
    Ui.async(
        () -> deleteEach(targets),
        result -> {
          if (result.failed() == 0) {
            Toast.success(view, result.deleted() + "개를 삭제했습니다");
          } else {
            Toast.error(
                view, result.deleted() + "개 삭제, " + result.failed() + "개 실패: " + result.reason());
          }
          reload();
        },
        e -> reload());
  }

  /** 하나씩 삭제합니다. 참조 중인 상품이 있어도 나머지는 계속 삭제하고, 첫 실패 이유를 남깁니다. */
  DeleteResult deleteEach(List<Product> targets) {
    int deleted = 0;
    int failed = 0;
    String reason = null;
    for (Product p : targets.stream().sorted(Comparator.comparingInt(Product::id)).toList()) {
      try {
        ctx.products().delete(p.id());
        deleted++;
      } catch (AppException e) {
        failed++;
        if (reason == null) {
          reason = e.getMessage();
        }
      }
    }
    return new DeleteResult(deleted, failed, reason);
  }

  /** 일괄 삭제 결과입니다. */
  record DeleteResult(int deleted, int failed, String reason) {}

  private void exportAll() {
    ProductQuery q;
    try {
      q = query();
    } catch (ValidationException e) {
      Toast.error(view, e.getMessage());
      return;
    }
    Path file = chooseFile();
    if (file != null) {
      Ui.async(() -> ProductCsv.write(file, ctx.products().search(q)), this::exported);
    }
  }

  private void exportRows(List<Product> rows) {
    Path file = chooseFile();
    if (file != null) {
      Ui.async(() -> ProductCsv.write(file, rows), this::exported);
    }
  }

  private void exported(int count) {
    Toast.success(view, count + "건을 CSV로 저장했습니다");
  }

  private Path chooseFile() {
    JFileChooser chooser = new JFileChooser();
    chooser.setSelectedFile(new File("상품목록.csv"));
    if (chooser.showSaveDialog(view) != JFileChooser.APPROVE_OPTION) {
      return null;
    }
    File f = chooser.getSelectedFile();
    if (f.exists()
        && !ConfirmDialog.confirm(view, "파일 덮어쓰기", f.getName() + " 파일을 덮어씁니다", "덮어쓰기", true)) {
      return null;
    }
    return f.toPath();
  }

  /** 표를 돌려줍니다(테스트용). */
  DataTable<Product> table() {
    return table;
  }

  /** 오류 상태인지 알려 줍니다(테스트용). */
  boolean showingError() {
    return body.isError();
  }

  @Override
  public String id() {
    return "products";
  }

  @Override
  public String title() {
    return "상품";
  }

  @Override
  public String icon() {
    return "package";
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
    subscriptions.add(ctx.events().subscribe(ProductsChanged.class, e -> Ui.onEdt(this::reload)));
    subscriptions.add(ctx.events().subscribe(CategoriesChanged.class, e -> Ui.onEdt(this::reload)));
    subscriptions.add(ctx.events().subscribe(OrdersChanged.class, e -> Ui.onEdt(this::reload)));
    subscriptions.add(ctx.events().subscribe(StockInsChanged.class, e -> Ui.onEdt(this::reload)));
    reload();
  }

  @Override
  public void onHide() {
    filterDelay.stop();
    subscriptions.forEach(Runnable::run);
    subscriptions.clear();
  }
}
