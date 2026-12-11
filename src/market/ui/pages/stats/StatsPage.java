package market.ui.pages.stats;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import market.app.AppContext;
import market.domain.CategoryStats;
import market.domain.ProductStats;
import market.event.CategoriesChanged;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.ui.components.Align;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.KpiCard;
import market.ui.components.Tone;
import market.ui.components.Ui;
import market.ui.components.charts.DonutChart;
import market.ui.pages.common.LoadPanel;
import market.ui.pages.common.MoneyText;
import market.ui.pages.common.Reloader;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.ui.theme.Fonts;

/** 상품 통계 화면(A05)입니다. 지표 4개와 카테고리별 재고 금액(도넛과 표)을 보여 줍니다. */
public final class StatsPage implements Page {
  private static final int GAP = 20;
  private static final int DOT = 10;

  private final AppContext ctx;
  private final JPanel view = new JPanel(new BorderLayout());
  private final KpiCard count = new KpiCard("상품 수");
  private final KpiCard average = new KpiCard("평균 가격");
  private final KpiCard stock = new KpiCard("총재고");
  private final KpiCard value = new KpiCard("재고 금액");
  private final DonutChart donut = new DonutChart();
  private final JPanel legend = new JPanel(new GridLayout(0, 1, 0, 6));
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
                new Column<CategoryStats>(
                    "재고 금액", s -> MoneyText.won(s.inventoryValue()), 30, Align.RIGHT, null, null)));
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
    legend.setOpaque(false);
    legend.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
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
    count.setValue(MoneyText.count(s.productCount()) + "개", null, Tone.NEUTRAL);
    average.setValue(MoneyText.won(s.averagePrice()), null, Tone.NEUTRAL);
    stock.setValue(MoneyText.count(s.totalStock()) + "개", null, Tone.NEUTRAL);
    value.setValue(MoneyText.won(s.inventoryValue()), null, Tone.NEUTRAL);
    List<CategoryStats> list = data.categories();
    donut.setSlices(
        list.stream().map(CategoryStats::categoryName).toList(),
        list.stream().map(c -> c.inventoryValue().doubleValue()).toList());
    legend.removeAll();
    for (int i = 0; i < list.size(); i++) {
      // 글자는 기본색으로 두고 점만 계열색으로 그립니다(옅은 계열색 글자는 다크에서 읽기 어렵습니다).
      JLabel item =
          new JLabel(list.get(i).categoryName(), dot(DonutChart.colorAt(i)), JLabel.LEADING);
      item.setFont(Fonts.regular(12));
      legend.add(item);
    }
    legend.revalidate();
    table.setRows(list);
    body.showContent();
  }

  private static Icon dot(Color color) {
    return new Icon() {
      @Override
      public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(color);
        g2.fillOval(x, y, DOT, DOT);
        g2.dispose();
      }

      @Override
      public int getIconWidth() {
        return DOT;
      }

      @Override
      public int getIconHeight() {
        return DOT;
      }
    };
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
