package market.ui.pages.forecast;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import market.app.AppContext;
import market.domain.Risk;
import market.domain.StockForecast;
import market.error.ValidationException;
import market.event.OrdersChanged;
import market.event.ProductsChanged;
import market.event.StockInsChanged;
import market.ui.components.Align;
import market.ui.components.Badge;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.ConfirmDialog;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.KpiCard;
import market.ui.components.SegmentedControl;
import market.ui.components.Toast;
import market.ui.components.Tone;
import market.ui.components.Ui;
import market.ui.components.charts.RunwayBar;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.util.CsvExporter;

/** 재고 예측 화면(C1)입니다. 위험도 요약, 필터, 전체 예측 표, 입고 예정 일괄 등록, CSV 내보내기를 제공합니다. */
public final class ForecastPage implements Page {
  private static final String TABLE = "table";
  private static final String ERROR = "error";
  private static final int RELOAD_DELAY_MS = 300;

  private final AppContext ctx;
  private final JPanel view = new JPanel(new BorderLayout(0, 16));
  private final CardLayout deck = new CardLayout();
  private final JPanel body = new JPanel(deck);
  private final KpiCard critical = new KpiCard("긴급");
  private final KpiCard warning = new KpiCard("주의");
  private final KpiCard ok = new KpiCard("여유");
  private final KpiCard noSales = new KpiCard("판매 없음");
  private final SegmentedControl filter =
      new SegmentedControl(ForecastRows.FILTERS.toArray(String[]::new));
  private final Button csv = new Button("CSV 내보내기", "download", ButtonKind.SECONDARY);
  private final Button planAll = new Button("전체 입고 예정 등록", "truck", ButtonKind.PRIMARY);
  private final DataTable<StockForecast> table = new DataTable<>(columns());
  private final List<Runnable> subscriptions = new ArrayList<>();
  private final Timer reloadTimer = new Timer(RELOAD_DELAY_MS, e -> reload());
  private List<StockForecast> all = List.of();
  private int generation;
  private boolean loadedOnce;

  /**
   * 화면을 만듭니다.
   *
   * @param ctx 서비스 조립
   */
  public ForecastPage(AppContext ctx) {
    this.ctx = ctx;
    reloadTimer.setRepeats(false);
    view.setOpaque(false);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
    view.add(header(), BorderLayout.NORTH);
    table.setRowKey(StockForecast::productId);
    table.setEmptyState(
        new EmptyState("package-search", "보여 줄 상품이 없습니다", "등록된 상품이 없거나 이 위험도에 해당하는 상품이 없습니다"));
    table.addBulkAction(
        "선택 항목 입고 예정 등록", rows -> StockInRegistration.confirmAndPlan(view, ctx, rows, null));
    Card tableCard = new Card();
    tableCard.add(table, BorderLayout.CENTER);
    tableCard.add(note(), BorderLayout.SOUTH);
    body.setOpaque(false);
    body.add(tableCard, TABLE);
    Card errorCard = new Card();
    errorCard.add(
        new EmptyState("triangle-alert", "예측을 불러오지 못했습니다", "데이터베이스 연결을 확인한 뒤 다시 시도해 주세요")
            .withAction("다시 시도", this::reload),
        BorderLayout.CENTER);
    body.add(errorCard, ERROR);
    view.add(body, BorderLayout.CENTER);
    filter.onChange(i -> applyFilter());
    planAll.addActionListener(e -> StockInRegistration.confirmAndPlan(view, ctx, all, planAll));
    csv.addActionListener(e -> export());
    showSummary();
    setActions(false);
  }

  private JPanel header() {
    JPanel summary = new JPanel(new GridLayout(1, 4, 14, 0));
    summary.setOpaque(false);
    summary.add(critical);
    summary.add(warning);
    summary.add(ok);
    summary.add(noSales);
    JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
    actions.setOpaque(false);
    actions.add(csv);
    actions.add(planAll);
    JPanel toolbar = new JPanel(new BorderLayout());
    toolbar.setOpaque(false);
    JPanel left = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
    left.setOpaque(false);
    left.add(filter);
    toolbar.add(left, BorderLayout.CENTER);
    toolbar.add(actions, BorderLayout.EAST);
    JPanel head = new JPanel(new BorderLayout(0, 16));
    head.setOpaque(false);
    head.add(summary, BorderLayout.CENTER);
    head.add(toolbar, BorderLayout.SOUTH);
    return head;
  }

  private static JComponent note() {
    JLabel l =
        new JLabel(
            "<html>일평균은 최근 14일과 오늘 지금까지의 판매(취소 제외)를 기간 길이로 나눈 값입니다. 추천 수량은 일평균 × (리드타임 + 14일) +"
                + " 안전재고 - 재고 - 입고 예정이며, 0보다 작으면 0입니다.</html>");
    l.setFont(Fonts.regular(12));
    l.setForeground(Theme.tokens().textMuted());
    return l;
  }

  private static List<Column<StockForecast>> columns() {
    return List.of(
        Column.<StockForecast>text("상품", StockForecast::productName, 24),
        Column.<StockForecast>number("재고", StockForecast::stock, 8),
        Column.<StockForecast>number("일평균", f -> ForecastRows.avgText(f.avgDailySales()), 9),
        new Column<StockForecast>(
            "남은 일수",
            f -> ForecastRows.daysText(f.daysLeft()),
            27,
            Align.LEFT,
            null,
            ForecastPage::runway),
        new Column<StockForecast>(
            "위험",
            f -> ForecastRows.label(f.risk()),
            12,
            Align.CENTER,
            null,
            f -> new Badge(ForecastRows.label(f.risk()), ForecastRows.tone(f.risk()))),
        Column.<StockForecast>number("입고 예정", StockForecast::incoming, 10),
        Column.<StockForecast>number("추천 수량", StockForecast::recommendedQty, 10));
  }

  private static JComponent runway(StockForecast f) {
    RunwayBar bar = new RunwayBar();
    bar.set(f.daysLeft() == null ? 0 : f.daysLeft(), ForecastRows.RUNWAY_MAX_DAYS, f.risk());
    JLabel days = new JLabel(ForecastRows.daysText(f.daysLeft()));
    days.setFont(Fonts.semibold(12));
    days.setForeground(ForecastRows.tone(f.risk()).fg(Theme.tokens()));
    JPanel cell = new JPanel(new BorderLayout(10, 0));
    cell.setOpaque(false);
    cell.add(bar, BorderLayout.CENTER);
    cell.add(days, BorderLayout.EAST);
    cell.setToolTipText(ForecastRows.daysText(f.daysLeft()) + " 남음");
    return cell;
  }

  private void reload() {
    int mine = ++generation;
    if (!loadedOnce) {
      table.setLoading(true);
      deck.show(body, TABLE);
    }
    Ui.async(
        () -> ctx.forecast().forecast(),
        rows -> {
          if (mine != generation) {
            return;
          }
          all = rows;
          loadedOnce = true;
          table.setLoading(false);
          deck.show(body, TABLE);
          showSummary();
          applyFilter();
          setActions(!rows.isEmpty());
        },
        e -> {
          if (mine != generation) {
            return;
          }
          table.setLoading(false);
          loadedOnce = false;
          deck.show(body, ERROR);
          setActions(false);
        });
  }

  private void applyFilter() {
    table.setRows(ForecastRows.filter(all, filter.selectedIndex()));
  }

  private void showSummary() {
    summaryCard(critical, Risk.CRITICAL, "3일 안에 소진", Tone.DANGER);
    summaryCard(warning, Risk.WARNING, "7일 안에 소진", Tone.WARNING);
    summaryCard(ok, Risk.OK, "7일 넘게 남음", Tone.NEUTRAL);
    summaryCard(noSales, Risk.NO_SALES, "최근 판매 0", Tone.NEUTRAL);
  }

  private void summaryCard(KpiCard card, Risk risk, String hint, Tone tone) {
    String value = loadedOnce ? ForecastRows.count(all, risk) + "개" : "—";
    card.setValue(value, hint, tone);
  }

  private void setActions(boolean on) {
    csv.setEnabled(on);
    planAll.setEnabled(on);
  }

  private void export() {
    JFileChooser chooser = new JFileChooser();
    chooser.setSelectedFile(new File("재고예측.csv"));
    if (chooser.showSaveDialog(view) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    File file = chooser.getSelectedFile();
    if (file.exists()
        && !ConfirmDialog.confirm(view, "파일 덮어쓰기", file.getName() + "을(를) 덮어쓸까요?", "덮어쓰기", true)) {
      return;
    }
    List<StockForecast> rows = table.rows();
    Ui.async(() -> write(file, rows), n -> Toast.success(view, n + "건을 저장했습니다"));
  }

  private static int write(File file, List<StockForecast> rows) {
    try {
      CsvExporter.write(file.toPath(), rows, ForecastRows.csvColumns());
      return rows.size();
    } catch (IOException e) {
      ValidationException wrapped =
          new ValidationException("file", "파일을 저장하지 못했습니다. 경로와 권한을 확인해 주세요");
      wrapped.initCause(e);
      throw wrapped;
    }
  }

  @Override
  public String id() {
    return "forecast";
  }

  @Override
  public String title() {
    return "재고 예측";
  }

  @Override
  public String icon() {
    return "trending-up";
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
    onHide();
    subscriptions.add(ctx.events().subscribe(OrdersChanged.class, e -> reloadLater()));
    subscriptions.add(ctx.events().subscribe(ProductsChanged.class, e -> reloadLater()));
    subscriptions.add(ctx.events().subscribe(StockInsChanged.class, e -> reloadLater()));
    reload();
  }

  /** 이벤트는 배경 스레드에서 오고 몰릴 수 있어, EDT로 넘긴 뒤 잠깐 모았다가 한 번만 다시 불러옵니다. */
  private void reloadLater() {
    Ui.onEdt(() -> {
      if (!subscriptions.isEmpty()) {
        reloadTimer.restart();
      }
    });
  }

  @Override
  public void onHide() {
    subscriptions.forEach(Runnable::run);
    subscriptions.clear();
    reloadTimer.stop();
    generation++;
  }
}
