package market.ui.pages.categories;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import market.app.AppContext;
import market.domain.Category;
import market.event.CategoriesChanged;
import market.event.ProductsChanged;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Column;
import market.ui.components.ConfirmDialog;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.FormDialog;
import market.ui.components.FormField;
import market.ui.components.Toast;
import market.ui.components.Ui;
import market.ui.pages.common.LoadPanel;
import market.ui.pages.common.Reloader;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;

/** 카테고리 화면(A07)입니다. 목록(상품 수 포함), 추가, 이름 변경, 삭제를 하고, 행을 열면 해당 상품을 봅니다. */
public final class CategoriesPage implements Page {
  private final AppContext ctx;
  private final Consumer<Category> openProducts;
  private final JPanel view = new JPanel(new BorderLayout(0, 12));
  private final DataTable<Category> table;
  private final LoadPanel body;
  private final Reloader<List<Category>> reloader;
  private final List<Runnable> subscriptions = new ArrayList<>();

  /**
   * 화면을 만듭니다.
   *
   * @param ctx 서비스 조립
   * @param openProducts 카테고리를 골랐을 때 그 상품을 보여 주는 동작
   */
  public CategoriesPage(AppContext ctx, Consumer<Category> openProducts) {
    this.ctx = ctx;
    this.openProducts = openProducts;
    this.table =
        new DataTable<>(
            List.of(
                Column.<Category>text("이름", Category::name, 50),
                Column.<Category>number("상품 수", Category::productCount, 20),
                Column.<Category>text("만든 시각", Category::createdAt, 30)));
    table.setEmptyState(new EmptyState("tags", "카테고리가 없습니다", "카테고리를 추가해 상품을 분류해 주세요"));
    table.onRowActivated(openProducts);
    this.body = new LoadPanel(table, this::reload);
    this.reloader =
        new Reloader<>(() -> () -> ctx.categories().list(), this::show, body::showError);
    view.setOpaque(false);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
    view.add(actions(), BorderLayout.NORTH);
    view.add(body.view(), BorderLayout.CENTER);
  }

  private JPanel actions() {
    Button add = new Button("카테고리 추가", "plus", ButtonKind.PRIMARY);
    add.addActionListener(e -> finish(createForm(), "카테고리를 추가했습니다"));
    Button rename = new Button("이름 변경", "pencil", ButtonKind.SECONDARY);
    rename.addActionListener(e -> withSelected(c -> finish(renameForm(c), "이름을 바꿨습니다")));
    Button remove = new Button("삭제", "trash-2", ButtonKind.DANGER);
    remove.addActionListener(e -> withSelected(this::delete));
    Button products = new Button("상품 보기", "package", ButtonKind.GHOST);
    products.addActionListener(e -> withSelected(openProducts));
    JPanel row = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
    row.setOpaque(false);
    row.add(add);
    row.add(rename);
    row.add(remove);
    row.add(products);
    return row;
  }

  FormDialog<Category> createForm() {
    JTextField name = new JTextField(24);
    FormDialog<Category> d =
        new FormDialog<>("카테고리 추가", "추가", f -> ctx.categories().create(name.getText()));
    d.add(new FormField("name", "이름", name));
    return d;
  }

  private FormDialog<Category> renameForm(Category c) {
    JTextField name = new JTextField(c.name(), 24);
    FormDialog<Category> d =
        new FormDialog<>("이름 변경", "저장", f -> ctx.categories().rename(c.id(), name.getText()));
    d.add(new FormField("name", "이름", name));
    return d;
  }

  private void finish(FormDialog<Category> dialog, String message) {
    dialog
        .showDialog(view)
        .ifPresent(c -> {
          Toast.success(view, message);
          reload();
        });
  }

  private void withSelected(Consumer<Category> action) {
    List<Category> selected = table.selected();
    if (selected.size() == 1) {
      action.accept(selected.get(0));
    } else {
      Toast.info(view, "카테고리를 하나 골라 주세요");
    }
  }

  private void delete(Category c) {
    if (!ConfirmDialog.confirm(view, "카테고리 삭제", "'" + c.name() + "' 카테고리를 삭제합니다", "삭제", true)) {
      return;
    }
    // 상품이 있으면 서비스가 ConflictException을 던지고, Ui.async가 그 이유를 토스트로 보여 줍니다.
    Ui.async(
        () -> {
          ctx.categories().delete(c.id());
          return c.name();
        },
        name -> {
          Toast.success(view, "'" + name + "' 카테고리를 삭제했습니다");
          reload();
        },
        e -> reload());
  }

  private void reload() {
    reloader.reload();
  }

  private void show(List<Category> list) {
    List<Integer> selected = table.selected().stream().map(Category::id).toList();
    table.setRows(list);
    for (int i = 0; i < list.size(); i++) {
      if (selected.contains(list.get(i).id())) {
        table.table().addRowSelectionInterval(i, i);
      }
    }
    body.showContent();
  }

  /** 표를 돌려줍니다(테스트용). */
  DataTable<Category> table() {
    return table;
  }

  @Override
  public String id() {
    return "categories";
  }

  @Override
  public String title() {
    return "카테고리";
  }

  @Override
  public String icon() {
    return "tags";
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
    subscriptions.add(ctx.events().subscribe(CategoriesChanged.class, e -> Ui.onEdt(this::reload)));
    subscriptions.add(ctx.events().subscribe(ProductsChanged.class, e -> Ui.onEdt(this::reload)));
    reload();
  }

  @Override
  public void onHide() {
    subscriptions.forEach(Runnable::run);
    subscriptions.clear();
  }
}
