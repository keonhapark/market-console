package market.ui.pages.sales;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import market.app.AppContext;
import market.domain.DailySales;
import market.domain.SaleRecord;
import market.error.ValidationException;
import market.event.OrdersChanged;
import market.ui.Formats;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.Toast;
import market.ui.components.Ui;
import market.ui.components.charts.BarChart;
import market.ui.pages.orders.PageSupport;
import market.ui.pages.orders.RetryPanel;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.util.CsvColumn;

/** 판매 이력 화면(A10, A13)입니다. 기간 선택, 일별 합계 막대, 상세 표, CSV를 제공합니다. */
public final class SalesHistoryPage implements Page {
  /** 일별 합계를 볼 수 있는 최대 기간(AnalyticsService.daily의 상한). */
  private static final long MAX_DAYS = 366;

  private final AppContext ctx;
  private final JTextField from = new JTextField(9);
  private final JTextField to = new JTextField(9);
  private final JLabel summary = new JLabel(" ");
  private final BarChart chart = new BarChart();
  private final DataTable<SaleRecord> table =
      new DataTable<>(
          List.of(
              Column.<SaleRecord>text("일시", SaleRecord::orderedAt, 26),
              Column.<SaleRecord>number("주문", SaleRecord::orderId, 10),
              Column.<SaleRecord>text("상품", SaleRecord::productName, 32),
              Column.<SaleRecord>number("수량", SaleRecord::quantity, 10),
              Column.<SaleRecord>number("판매 금액", SaleRecord::amount, 22)));
  private final RetryPanel view;
  private final Timer refresh = PageSupport.coalesce(this::reload);
  private Runnable unsubscribe;
  private Integer productId;
  private int sequence;

  /** 조회 결과(상세와 일별 합계). */
  private record Result(List<SaleRecord> records, List<DailySales> daily) {}

  /**
   * 판매 이력 화면을 만듭니다.
   *
   * @param ctx 서비스
   */
  public SalesHistoryPage(AppContext ctx) {
    this.ctx = ctx;
    LocalDate today = ctx.clock().today();
    from.setText(today.minusDays(29).toString());
    to.setText(today.toString());
    table.setEmptyState(new EmptyState("history", "판매 내역이 없습니다", "기간을 바꿔 보세요"));
    from.addActionListener(e -> reload());
    to.addActionListener(e -> reload());
    Button apply = new Button("조회", "search", ButtonKind.SECONDARY);
    apply.addActionListener(e -> reload());
    Button all = new Button("전체 상품", ButtonKind.GHOST);
    all.addActionListener(e -> {
      productId = null;
      reload();
    });
    JPanel content = new JPanel(new BorderLayout(0, 12));
    content.setOpaque(false);
    Button csv = new Button("CSV", "download", ButtonKind.GHOST);
    csv.addActionListener(e -> export(content));
    Card chartCard = new Card("일별 매출 (전체 상품)");
    chart.setPreferredSize(new Dimension(600, 180));
    chartCard.add(chart, BorderLayout.CENTER);
    JPanel top = new JPanel(new BorderLayout(0, 8));
    top.setOpaque(false);
    top.add(
        PageSupport.row(new JLabel("기간"), from, new JLabel("~"), to, apply, all, csv, summary),
        BorderLayout.NORTH);
    top.add(chartCard, BorderLayout.CENTER);
    content.add(top, BorderLayout.NORTH);
    Card tableCard = new Card();
    tableCard.add(table, BorderLayout.CENTER);
    content.add(tableCard, BorderLayout.CENTER);
    view = new RetryPanel(content);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
  }

  @Override
  public String id() {
    return "sales";
  }

  @Override
  public String title() {
    return "판매 이력";
  }

  @Override
  public String icon() {
    return "history";
  }

  @Override
  public NavGroup group() {
    return NavGroup.INSIGHTS;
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
    // 상품 ID를 넘기면 그 상품의 판매만 보입니다.
    if (arg instanceof Integer id) {
      productId = id;
      if (unsubscribe != null) {
        reload();
      }
    }
  }

  private void reload() {
    LocalDate start;
    LocalDate end;
    try {
      start = PageSupport.parseDate("from", from.getText());
      end = PageSupport.parseDate("to", to.getText());
      if (start == null || end == null || start.isAfter(end)) {
        throw new ValidationException("from", "시작일과 종료일을 올바르게 입력해 주세요");
      }
      long back = ChronoUnit.DAYS.between(start, ctx.clock().today()) + 1;
      if (back > MAX_DAYS || end.isAfter(ctx.clock().today())) {
        throw new ValidationException("from", "최근 1년 안의 기간을 입력해 주세요");
      }
    } catch (ValidationException e) {
      Toast.error(view, e.getMessage());
      return;
    }
    Integer product = productId;
    int days = (int) Math.max(1, ChronoUnit.DAYS.between(start, ctx.clock().today()) + 1);
    int mine = ++sequence;
    Ui.async(
        () -> new Result(ctx.sales().history(start, end, product), ctx.analytics().daily(days)),
        result -> {
          if (mine == sequence) {
            show(result, start, end);
          }
        },
        error -> {
          if (mine == sequence) {
            view.showError(error, this::reload);
          }
        });
  }

  private void show(Result r, LocalDate start, LocalDate end) {
    view.showContent();
    table.setRows(r.records());
    BigDecimal total = BigDecimal.ZERO;
    for (SaleRecord s : r.records()) {
      total = total.add(s.amount());
    }
    summary.setText(r.records().size() + "건 · " + Formats.won(total));
    List<String> labels = new ArrayList<>();
    List<Double> values = new ArrayList<>();
    DateTimeFormatter day = DateTimeFormatter.ofPattern("M/d");
    for (DailySales d : r.daily()) {
      if (!d.date().isBefore(start) && !d.date().isAfter(end)) {
        labels.add(d.date().format(day));
        values.add(d.amount().doubleValue());
      }
    }
    chart.setBars(labels, values, labels.size() - 1);
  }

  private void export(Component parent) {
    PageSupport.saveCsv(
        parent,
        "sales.csv",
        table.rows(),
        List.of(
            new CsvColumn<SaleRecord>("일시", s -> s.orderedAt().toString()),
            new CsvColumn<SaleRecord>("주문번호", s -> String.valueOf(s.orderId())),
            new CsvColumn<SaleRecord>("상품", SaleRecord::productName),
            new CsvColumn<SaleRecord>("수량", s -> String.valueOf(s.quantity())),
            new CsvColumn<SaleRecord>("판매 금액", s -> s.amount().toPlainString())));
  }
}
