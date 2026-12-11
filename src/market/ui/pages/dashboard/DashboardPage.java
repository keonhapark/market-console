package market.ui.pages.dashboard;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import market.app.AppContext;
import market.domain.DashboardKpi;
import market.domain.Order;
import market.domain.OrderQuery;
import market.domain.Risk;
import market.domain.SimEvent;
import market.domain.StockForecast;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.ui.Formats;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.EmptyState;
import market.ui.components.KpiCard;
import market.ui.components.SegmentedControl;
import market.ui.components.Tone;
import market.ui.components.Ui;
import market.ui.components.charts.LineChart;
import market.ui.pages.forecast.ForecastRows;
import market.ui.pages.forecast.StockInRegistration;
import market.ui.shell.NavGroup;
import market.ui.shell.Navigator;
import market.ui.shell.Page;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;

/**
 * 대시보드 화면입니다(A05, C1). 지표 카드 4개와, 상황에 따라 순서가 바뀌는 카드 4장(매출 추이, 재고 예측, 최근 주문, 실시간 주문)으로 이루어집니다. 화면의
 * 모든 숫자는 DB에서 옵니다.
 */
public final class DashboardPage implements Page {

  private static final int GAP = 20;
  private static final int RELOAD_DELAY_MS = 300;
  private static final int PREVIEW_ROWS = 3;
  private static final int RECENT_ROWS = 5;
  private static final int LIVE_ROWS = 5;
  private static final int[] RANGES = {14, 30, 90};

  /** 지표 카드를 두 줄(2×2)로 접는 너비입니다. */
  private static final int KPI_FOLD_BELOW = 900;

  private final Button simToggle = new Button("시작", "play", ButtonKind.GHOST);
  private final AppContext ctx;
  private final JPanel view = new JPanel(new BorderLayout(0, GAP));
  private final KpiCard sales = new KpiCard("오늘 매출");
  private final KpiCard orders = new KpiCard("오늘 주문");
  private final KpiCard average = new KpiCard("평균 객단가");
  private final KpiCard lowStock = new KpiCard("품절 임박 상품");
  private final JPanel kpiRow = new JPanel(new GridLayout(1, 4, GAP, GAP));
  private final CardBoard board = new CardBoard();
  private final LineChart trend = new LineChart();
  private final SegmentedControl range = new SegmentedControl("14일", "30일", "90일");
  private final JPanel forecastList = list();
  private final JPanel recentList = list();
  private final JPanel liveList = list();
  private final Button plan = new Button("추천 수량으로 입고 예정 등록", "truck", ButtonKind.PRIMARY);
  private final SectionBody trendBody;
  private final SectionBody forecastBody;
  private final SectionBody recentBody;
  private final SectionBody liveBody;

  private final Deque<SimEvent> events = new ArrayDeque<>();
  private final List<Runnable> subscriptions = new ArrayList<>();
  private final Timer reloadTimer = new Timer(RELOAD_DELAY_MS, e -> reload());

  private DashboardKpi kpi;
  private List<StockForecast> forecasts = List.of();
  private List<Order> recent = List.of();
  private int summaryGeneration;
  private int trendGeneration;
  private int recentGeneration;
  private boolean shown;

  /**
   * 대시보드를 만듭니다.
   *
   * @param ctx 서비스 조립
   */
  public DashboardPage(AppContext ctx) {
    this.ctx = ctx;
    reloadTimer.setRepeats(false);
    view.setOpaque(false);

    kpiRow.setOpaque(false);
    for (KpiCard k : List.of(sales, orders, average, lowStock)) {
      k.setValue("—", null, Tone.NEUTRAL);
      kpiRow.add(k);
    }
    view.add(kpiRow, BorderLayout.NORTH);

    trend.setPreferredSize(new Dimension(520, 240));
    trendBody =
        new SectionBody(
            trend,
            new EmptyState("chart-column", "아직 매출이 없습니다", "주문이 들어오면 추이를 보여 드립니다"),
            this::loadTrend);
    forecastBody =
        new SectionBody(
            forecastContent(),
            new EmptyState("package-search", "예측할 판매 기록이 없습니다", "주문이 쌓이면 남은 재고 일수를 보여 드립니다"),
            this::loadSummary);
    recentBody =
        new SectionBody(
            recentList,
            new EmptyState("receipt", "아직 주문이 없습니다", "새 주문을 등록하거나 시뮬레이터를 켜 보세요"),
            this::loadRecent);
    liveBody =
        new SectionBody(
            liveList,
            new EmptyState("radio", "시뮬레이터가 멈춰 있습니다", "시뮬레이터를 켜면 주문이 여기에 실시간으로 보입니다")
                .withAction("시뮬레이터 켜기", this::startSimulator),
            this::renderLive);

    board.addCard(CardPriority.SALES, trendCard());
    board.addCard(CardPriority.ORDERS, card("최근 주문", null, recentBody));
    board.addCard(CardPriority.FORECAST, card("재고 소진 예측", forecastLink(), forecastBody));
    simToggle.addActionListener(e -> toggleSimulator());
    board.addCard(CardPriority.LIVE, card("실시간 주문", simToggle, liveBody));
    view.add(board, BorderLayout.CENTER);

    range.setSelectedIndex(0);
    range.onChange(i -> loadTrend());
    plan.addActionListener(e ->
        StockInRegistration.confirmAndPlan(
            view, ctx, ForecastRows.preview(forecasts, PREVIEW_ROWS), plan));
    view.addComponentListener(
        new java.awt.event.ComponentAdapter() {
          @Override
          public void componentResized(java.awt.event.ComponentEvent e) {
            foldKpis(view.getWidth());
          }
        });
  }

  private void foldKpis(int width) {
    GridLayout g = (GridLayout) kpiRow.getLayout();
    int columns = width < KPI_FOLD_BELOW ? 2 : 4;
    if (g.getColumns() != columns) {
      g.setColumns(columns);
      g.setRows(4 / columns);
      kpiRow.revalidate();
    }
  }

  private static JPanel list() {
    JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setOpaque(false);
    return p;
  }

  private JComponent forecastContent() {
    JPanel p = new JPanel(new BorderLayout(0, 12));
    p.setOpaque(false);
    p.add(forecastList, BorderLayout.NORTH);
    p.add(plan, BorderLayout.SOUTH);
    p.setPreferredSize(new Dimension(300, 280));
    return p;
  }

  private static Button forecastLink() {
    Button link = new Button("전체 보기", ButtonKind.GHOST);
    link.addActionListener(e -> Navigator.navigate("forecast"));
    return link;
  }

  private static Card card(String title, JComponent action, JComponent body) {
    Card c = new Card();
    JLabel heading = new JLabel(title);
    heading.setFont(Fonts.semibold(16));
    JPanel head = new JPanel(new BorderLayout());
    head.setOpaque(false);
    head.add(heading, BorderLayout.CENTER);
    if (action != null) {
      JPanel east = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
      east.setOpaque(false);
      east.add(action);
      head.add(east, BorderLayout.EAST);
    }
    c.add(head, BorderLayout.NORTH);
    c.add(body, BorderLayout.CENTER);
    return c;
  }

  private Card trendCard() {
    return card("매출 추이", range, trendBody);
  }

  // ---- 데이터 ----

  private void reload() {
    loadSummary();
    loadTrend();
    loadRecent();
    renderLive();
  }

  /** 지표와 예측을 함께 불러옵니다. 지표의 "3일 안 소진" 문구와 카드 순서에 예측이 필요해서입니다. */
  private void loadSummary() {
    int mine = ++summaryGeneration;
    Ui.async(
        () -> new Summary(ctx.analytics().kpi(), ctx.forecast().forecast()),
        s -> {
          if (mine != summaryGeneration) {
            return;
          }
          kpi = s.kpi();
          forecasts = s.forecasts();
          showKpi();
          showForecast();
          reorderCards();
        },
        e -> {
          if (mine != summaryGeneration) {
            return;
          }
          kpi = null;
          forecasts = List.of();
          for (KpiCard k : List.of(sales, orders, average, lowStock)) {
            k.setValue("—", "불러오지 못했습니다", Tone.DANGER);
          }
          forecastBody.showError();
        });
  }

  private record Summary(DashboardKpi kpi, List<StockForecast> forecasts) {}

  private void loadTrend() {
    int mine = ++trendGeneration;
    int days = RANGES[Math.max(0, range.selectedIndex())];
    Ui.async(
        () -> DashboardMetrics.trend(ctx.analytics().daily(days * 2), days),
        t -> {
          if (mine != trendGeneration) {
            return;
          }
          if (t.empty()) {
            trendBody.showEmpty();
          } else {
            trend.setSeries(t.dates(), t.current(), t.previous());
            trendBody.showContent();
          }
        },
        e -> {
          if (mine == trendGeneration) {
            trendBody.showError();
          }
        });
  }

  private void loadRecent() {
    int mine = ++recentGeneration;
    Ui.async(
        () -> ctx.orders().search(new OrderQuery(null, null, null, null, RECENT_ROWS)),
        rows -> {
          if (mine != recentGeneration) {
            return;
          }
          recent = rows;
          showRecent();
        },
        e -> {
          if (mine == recentGeneration) {
            recentBody.showError();
          }
        });
  }

  // ---- 그리기 ----

  private void showKpi() {
    DashboardMetrics.Delta salesDelta =
        DashboardMetrics.delta(kpi.todaySales(), kpi.yesterdaySales());
    sales.setValue(Formats.won(kpi.todaySales()), salesDelta.text(), salesDelta.tone());
    DashboardMetrics.Delta orderDelta =
        DashboardMetrics.delta(
            java.math.BigDecimal.valueOf(kpi.todayOrders()),
            java.math.BigDecimal.valueOf(kpi.yesterdayOrders()));
    orders.setValue(kpi.todayOrders() + "건", orderDelta.text(), orderDelta.tone());
    DashboardMetrics.Delta avgDelta =
        DashboardMetrics.delta(
            kpi.averageOrderValue(),
            DashboardMetrics.average(kpi.yesterdaySales(), kpi.yesterdayOrders()));
    average.setValue(Formats.won(kpi.averageOrderValue()), avgDelta.text(), avgDelta.tone());
    int critical = ForecastRows.count(forecasts, Risk.CRITICAL);
    lowStock.setValue(
        kpi.lowStockCount() + "개",
        critical == 0 ? "3일 안 소진 예상 없음" : "3일 안 소진 예상 " + critical + "개",
        critical == 0 ? Tone.NEUTRAL : Tone.DANGER);
  }

  private void showForecast() {
    List<StockForecast> top = ForecastRows.preview(forecasts, PREVIEW_ROWS);
    fill(forecastList, top.stream().map(DashboardRows::forecast).toList());
    plan.setEnabled(!ForecastRows.orderable(top).isEmpty());
    if (top.isEmpty()) {
      forecastBody.showEmpty();
    } else {
      forecastBody.showContent();
    }
  }

  private void showRecent() {
    fill(recentList, recent.stream().map(DashboardRows::order).toList());
    if (recent.isEmpty()) {
      recentBody.showEmpty();
    } else {
      recentBody.showContent();
    }
  }

  /** 대시보드에서 바로 시뮬레이터를 분당 60건으로 켭니다. 이미 켜져 있으면 아무것도 하지 않습니다. */
  private void startSimulator() {
    if (!ctx.simulator().isRunning()) {
      ctx.simulator().start(60);
    }
    refreshSimToggle();
    renderLive();
  }

  /** 대시보드에서 시뮬레이터를 켜고 끕니다. 끈 뒤에도 다시 켤 수 있습니다. */
  private void toggleSimulator() {
    if (!ctx.simulator().isRunning()) {
      startSimulator();
      return;
    }
    // stop()은 처리 중인 주문을 기다리므로 화면 스레드 밖에서 부릅니다.
    simToggle.setEnabled(false);
    Ui.async(
        () -> {
          ctx.simulator().stop();
          return true;
        },
        r -> {
          simToggle.setEnabled(true);
          refreshSimToggle();
        },
        error -> {
          simToggle.setEnabled(true);
          refreshSimToggle();
        });
  }

  private void refreshSimToggle() {
    boolean running = ctx.simulator().isRunning();
    simToggle.setText(running ? "정지" : "시작");
    simToggle.setIconName(running ? "pause" : "play");
  }

  private void renderLive() {
    fill(liveList, events.stream().map(DashboardRows::event).toList());
    if (events.isEmpty()) {
      liveBody.showEmpty();
    } else {
      liveBody.showContent();
    }
  }

  private static void fill(JPanel target, List<JComponent> rows) {
    target.removeAll();
    for (int i = 0; i < rows.size(); i++) {
      if (i > 0) {
        target.add(Box.createVerticalStrut(14));
      }
      rows.get(i).setAlignmentX(0);
      target.add(rows.get(i));
    }
    target.revalidate();
    target.repaint();
  }

  private void reorderCards() {
    if (kpi != null) {
      board.reorder(CardPriority.order(kpi, forecasts, ctx.simulator().isRunning()));
    }
  }

  // ---- 시뮬레이터 ----

  void onSimEvent(SimEvent e) {
    if (!shown) {
      return;
    }
    events.addFirst(e);
    while (events.size() > LIVE_ROWS) {
      events.removeLast();
    }
    renderLive();
    reorderCards();
  }

  @Override
  public String id() {
    return "dashboard";
  }

  @Override
  public String title() {
    return "대시보드";
  }

  @Override
  public String icon() {
    return "layout-dashboard";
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
    onHide();
    shown = true;
    subscriptions.add(ctx.events().subscribe(OrdersChanged.class, e -> reloadLater()));
    subscriptions.add(ctx.events().subscribe(ProductsChanged.class, e -> reloadLater()));
    subscriptions.add(ctx.events().subscribe(StockInsChanged.class, e -> reloadLater()));
    subscriptions.add(Theme.addListener(this::repaintRows));
    subscriptions.add(ctx.simulator().addListener(e -> Ui.onEdt(() -> onSimEvent(e))));
    refreshSimToggle();
    reload();
  }

  /** 줄 글자색은 만들 때 정해지므로 테마가 바뀌면 다시 만듭니다. */
  private void repaintRows() {
    showForecast();
    showRecent();
    renderLive();
  }

  /** 이벤트는 배경 스레드에서 몰려올 수 있어 EDT로 넘긴 뒤 잠깐 모았다가 한 번만 다시 불러옵니다. */
  private void reloadLater() {
    Ui.onEdt(() -> {
      if (shown) {
        reloadTimer.restart();
      }
    });
  }

  @Override
  public void onHide() {
    shown = false;
    subscriptions.forEach(Runnable::run);
    subscriptions.clear();
    reloadTimer.stop();
    summaryGeneration++;
    trendGeneration++;
    recentGeneration++;
  }
}
