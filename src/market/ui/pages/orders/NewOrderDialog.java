package market.ui.pages.orders;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import market.app.AppContext;
import market.domain.Customer;
import market.domain.Order;
import market.domain.OrderLine;
import market.domain.Product;
import market.domain.ProductQuery;
import market.error.ValidationException;
import market.ui.Formats;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Column;
import market.ui.components.DataTable;
import market.ui.components.FormDialog;
import market.ui.components.FormField;
import market.ui.components.Toast;
import market.ui.components.Ui;
import market.util.Inputs;

/** 새 주문 대화상자입니다. 고객을 고르고 상품을 담으면 합계가 바로 바뀌고, 재고가 모자란 줄에는 표시가 붙습니다. */
final class NewOrderDialog {

  /** 담은 상품 한 줄. */
  private record Line(Product product, int quantity) {
    BigDecimal amount() {
      return product.price().multiply(BigDecimal.valueOf(quantity));
    }

    String state() {
      return quantity > product.stock() ? "재고 부족(" + product.stock() + ")" : "가능";
    }
  }

  /** 저장 작업이 읽는 값. 화면 스레드에서만 새로 만듭니다. */
  private record Draft(Integer customerId, List<OrderLine> lines) {}

  private final List<Customer> customers;
  private final Map<Integer, Line> lines = new LinkedHashMap<>();
  private final DefaultListModel<Customer> customerModel = new DefaultListModel<>();
  private final JList<Customer> customerList = new JList<>(customerModel);
  private final JTextField customerSearch = new JTextField();
  private final JComboBox<Product> productBox;
  private final JTextField quantity = new JTextField("1", 5);
  private final DataTable<Line> table =
      new DataTable<>(
          List.of(
              Column.<Line>text("상품", l -> l.product().name(), 36),
              Column.<Line>number("수량", Line::quantity, 12),
              Column.<Line>number("금액", Line::amount, 24),
              Column.<Line>text("재고", Line::state, 28)));
  private final JLabel total = new JLabel();
  private volatile Draft draft = new Draft(null, List.of());

  private NewOrderDialog(List<Customer> customers, List<Product> products) {
    this.customers = customers;
    this.productBox = new JComboBox<>(new DefaultComboBoxModel<>(products.toArray(Product[]::new)));
    productBox.setRenderer(
        new DefaultListCellRenderer() {
          private static final long serialVersionUID = 1L;

          @Override
          public Component getListCellRendererComponent(
              JList<?> list, Object v, int i, boolean sel, boolean focus) {
            Object text =
                v instanceof Product p
                    ? p.name() + " · " + Formats.won(p.price()) + " · 재고 " + p.stock()
                    : v;
            return super.getListCellRendererComponent(list, text, i, sel, focus);
          }
        });
    customerList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    customerList.setCellRenderer(
        new DefaultListCellRenderer() {
          private static final long serialVersionUID = 1L;

          @Override
          public Component getListCellRendererComponent(
              JList<?> list, Object v, int i, boolean sel, boolean focus) {
            Object text = v instanceof Customer c ? c.name() + " · " + c.email() : v;
            return super.getListCellRendererComponent(list, text, i, sel, focus);
          }
        });
    customerList.addListSelectionListener(e -> snapshot());
    customerSearch
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                filterCustomers();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                filterCustomers();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {
                filterCustomers();
              }
            });
    table.setRowKey(l -> l.product().id());
    table.setPreferredSize(new Dimension(520, 180));
    filterCustomers();
    refreshLines();
  }

  /**
   * 고객·상품을 불러온 뒤 대화상자를 띄웁니다.
   *
   * @param ctx 서비스
   * @param parent 기준 컴포넌트
   */
  static void open(AppContext ctx, Component parent) {
    Ui.async(
        () -> Map.entry(ctx.customers().list(), ctx.products().search(ProductQuery.all())),
        data ->
            new NewOrderDialog(data.getKey(), data.getValue())
                .show(ctx, parent)
                .ifPresent(o -> Toast.success(parent, "주문 #" + o.id() + "을(를) 저장했습니다")));
  }

  private Optional<Order> show(AppContext ctx, Component parent) {
    FormDialog<Order> dialog =
        new FormDialog<>(
            "새 주문",
            "주문하기",
            f -> {
              Draft d = draft;
              if (d.customerId() == null) {
                throw new ValidationException("customerId", "고객을 골라 주세요");
              }
              return ctx.orders().place(d.customerId(), d.lines());
            });

    JPanel customer = new JPanel(new BorderLayout(0, 4));
    customer.setOpaque(false);
    customer.add(customerSearch, BorderLayout.NORTH);
    JScrollPane listScroll = new JScrollPane(customerList);
    listScroll.setPreferredSize(new Dimension(520, 110));
    customer.add(listScroll, BorderLayout.CENTER);
    dialog.add(new FormField("customerId", "고객 (이름·이메일로 검색)", customer));

    Button add = new Button("담기", "plus", ButtonKind.SECONDARY);
    add.addActionListener(e -> addLine(parent));
    Button remove = new Button("선택 줄 빼기", "minus", ButtonKind.GHOST);
    remove.addActionListener(e -> {
      table.selected().forEach(l -> lines.remove(l.product().id()));
      refreshLines();
    });
    JPanel picker = new JPanel(new BorderLayout(0, 4));
    picker.setOpaque(false);
    picker.add(PageSupport.row(productBox, quantity, add, remove), BorderLayout.NORTH);
    picker.add(table, BorderLayout.CENTER);
    picker.add(total, BorderLayout.SOUTH);
    dialog.add(new FormField("lines", "상품", picker));
    return dialog.showDialog(parent);
  }

  private void addLine(Component parent) {
    Product p = (Product) productBox.getSelectedItem();
    if (p == null) {
      return;
    }
    try {
      int q = Inputs.parseQuantity("quantity", quantity.getText());
      if (q < 1) {
        throw new ValidationException("quantity", "수량은 1 이상이어야 합니다");
      }
      lines.merge(p.id(), new Line(p, q), (a, b) -> new Line(p, a.quantity() + b.quantity()));
      refreshLines();
    } catch (ValidationException e) {
      Toast.error(parent, e.getMessage());
    }
  }

  private void filterCustomers() {
    String key = customerSearch.getText().strip().toLowerCase(Locale.ROOT);
    Customer selected = customerList.getSelectedValue();
    customerModel.clear();
    for (Customer c : customers) {
      if ((c.name() + " " + c.email()).toLowerCase(Locale.ROOT).contains(key)) {
        customerModel.addElement(c);
      }
    }
    customerList.setSelectedValue(selected, true);
    snapshot();
  }

  private void refreshLines() {
    table.setRows(new ArrayList<>(lines.values()));
    BigDecimal sum = BigDecimal.ZERO;
    for (Line l : lines.values()) {
      sum = sum.add(l.amount());
    }
    total.setText("합계 " + Formats.won(sum));
    snapshot();
  }

  private void snapshot() {
    Customer c = customerList.getSelectedValue();
    draft =
        new Draft(
            c == null ? null : c.id(),
            lines.values().stream()
                .map(l -> new OrderLine(l.product().id(), l.quantity()))
                .toList());
  }
}
