package market.ui.pages.stats;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JComponent;
import javax.swing.JPanel;
import market.app.AppContext;
import market.domain.CategoryStats;
import market.domain.ProductStats;
import market.event.CategoriesChanged;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.ui.Formats;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.KpiCard;
import market.ui.components.Tone;
import market.ui.components.Ui;
import market.ui.components.charts.DonutChart;
import market.ui.components.charts.DonutLegend;
import market.ui.pages.common.LoadPanel;
import market.ui.pages.common.Reloader;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;

/** 상품 통계 화면(A05)입니다. 지표 4개와 카테고리별 재고 금액(도넛과 표)을 보여 줍니다. */
public final class StatsPage implements Page {
  private static final int GAP = 20;

  private final AppContext ctx;
  private final JPanel view = new JPanel(new BorderLayout());
  private final KpiCard count = new KpiCard("상품 수");
  private final KpiCard average = new KpiCard("평균 가격");
  private final KpiCard stock = new KpiCard("총재고");
  private final KpiCard value = new KpiCard("재고 금액");
  private final DonutChart donut = new DonutChart();
  private final DonutLegend legend = new DonutLegend();
  private final DataTable<CategoryStats> table;
  private final LoadPanel body;
  private final Reloader<Data> reloader;
  private final List<Runnable> subscriptions = new ArrayList<>();

  /** 화면 데이터입니다. */
  private record Data(ProductStats totals, List<CategoryStats> categories) {}

  /**
   * 화면을 만듭니다.
   *
   * @param ctx 서비스 조립
   */
  public StatsPage(AppContext ctx) {
    this.ctx = ctx;
    for (KpiCard k : List.of(count, average, stock, value)) {
      k.setValue("—", null, Tone.NEUTRAL);
    }
    this.table =
        new DataTable<>(
            List.of(
                Column.<CategoryStats>text("카테고리", CategoryStats::categoryName, 34),
                Column.<CategoryStats>number("상품 수", CategoryStats::productCount, 16),
                Column.<CategoryStats>number("총재고", CategoryStats::totalStock, 20),
                Column.<CategoryStats>number("재고 금액", CategoryStats::inventoryValue, 30)));
    table.setEmptyState(new EmptyState("chart-column", "집계할 상품이 없습니다", "상품을 등록하면 통계가 보입니다"));
    this.body = new LoadPanel(content(), this::reload);
    this.reloader =
        new Reloader<>(
            () -> () -> new Data(ctx.stats().productStats(), ctx.stats().categoryStats()),
            this::show,
            body::showError);
    view.setOpaque(false);
    view.add(body.view(), BorderLayout.CENTER);
  }

  private JPanel content() {
    JPanel kpis = new JPanel(new GridLayout(1, 4, GAP, 0));
    kpis.setOpaque(false);
    kpis.add(count);
    kpis.add(average);
    kpis.add(stock);
    kpis.add(value);

    Card chart = new Card("카테고리별 재고 금액");
    donut.setPreferredSize(new Dimension(240, 240));
    chart.add(donut, BorderLayout.CENTER);
    chart.add(legend, BorderLayout.SOUTH);

    Card list = new Card("카테고리별 집계");
    table.setPreferredSize(new Dimension(480, 320));
    list.add(table, BorderLayout.CENTER);

    JPanel lower = new JPanel(new BorderLayout(GAP, 0));
    lower.setOpaque(false);
    chart.setPreferredSize(new Dimension(320, 440));
    lower.add(chart, BorderLayout.WEST);
    lower.add(list, BorderLayout.CENTER);

    JPanel all = new JPanel(new BorderLayout(0, GAP));
    all.setOpaque(false);
    all.add(kpis, BorderLayout.NORTH);
    all.add(lower, BorderLayout.CENTER);
    return all;
  }

  private void reload() {
    reloader.reload();
  }

  private void show(Data data) {
    ProductStats s = data.totals();
    count.setValue(count(s.productCount()), null, Tone.NEUTRAL);
    average.setValue(Formats.won(s.averagePrice()), null, Tone.NEUTRAL);
    stock.setValue(count(s.totalStock()), null, Tone.NEUTRAL);
    value.setValue(Formats.won(s.inventoryValue()), null, Tone.NEUTRAL);
    List<CategoryStats> list = data.categories();
    List<String> names = list.stream().map(CategoryStats::categoryName).toList();
    List<Double> values = list.stream().map(c -> c.inventoryValue().doubleValue()).toList();
    donut.setSlices(names, values);
    legend.setItems(names, values);
    table.setRows(list);
    body.showContent();
  }

  private static String count(long v) {
    return String.format(Locale.KOREA, "%,d개", v);
  }

  /** 표를 돌려줍니다(테스트용). */
  DataTable<CategoryStats> table() {
    return table;
  }

  @Override
  public String id() {
    return "stats";
  }

  @Override
  public String title() {
    return "통계";
  }

  @Override
  public String icon() {
    return "chart-column";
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
    subscriptions.add(ctx.events().subscribe(ProductsChanged.class, e -> Ui.onEdt(this::reload)));
    subscriptions.add(ctx.events().subscribe(CategoriesChanged.class, e -> Ui.onEdt(this::reload)));
    subscriptions.add(ctx.events().subscribe(OrdersChanged.class, e -> Ui.onEdt(this::reload)));
    subscriptions.add(ctx.events().subscribe(StockInsChanged.class, e -> Ui.onEdt(this::reload)));
    reload();
  }

  @Override
  public void onHide() {
    subscriptions.forEach(Runnable::run);
    subscriptions.clear();
  }
}
