package market.ui.pages.segments;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.filechooser.FileNameExtensionFilter;
import market.app.AppContext;
import market.domain.CustomerSegment;
import market.domain.Segment;
import market.domain.SegmentSummary;
import market.error.AppException;
import market.event.CustomersChanged;
import market.event.EventBus;
import market.event.OrdersChanged;
import market.service.SegmentService;
import market.ui.components.Align;
import market.ui.components.Badge;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.SegmentedControl;
import market.ui.components.Toast;
import market.ui.components.Tone;
import market.ui.components.Ui;
import market.ui.components.charts.DonutChart;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.util.CsvColumn;
import market.util.CsvExporter;

/**
 * 고객 등급 분석 화면(C4)입니다. 등급별 카드 5개(고객 수, 매출 비중, CSV 저장), 매출 비중 도넛 차트, 등급 필터가 있는 고객 표(R/F/M 점수 배지)를 보여
 * 줍니다.
 *
 * <p>DB 호출은 {@link Ui#async}로 하고, 실패하면 오류 상태와 "다시 시도" 버튼을 보여 줍니다. 주문·고객이 바뀌면 다시 계산합니다.
 */
public final class SegmentsPage implements Page {
  /** 도넛 조각 순서입니다. 조각 색(DonutChart.colorAt)이 등급 배지 색과 맞도록 늘어놓습니다. */
  private static final List<Segment> DONUT_ORDER =
      List.of(Segment.VIP, Segment.NEW, Segment.LOYAL, Segment.AT_RISK, Segment.REGULAR);

  private static final DateTimeFormatter CSV_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  private final SegmentService service;
  private final EventBus events;

  private final CardLayout rootCards = new CardLayout();
  private final JPanel view = new JPanel(rootCards);
  private final Map<Segment, SegmentCard> cards = new EnumMap<>(Segment.class);
  private final DonutChart donut = new DonutChart();
  private final SegmentedControl filter;
  private final DataTable<CustomerSegment> table = new DataTable<>(columns());
  private EmptyState error = new EmptyState("triangle-alert", "", "");

  /** 마지막으로 불러온 고객별 등급입니다(필터와 CSV에 씁니다). */
  private List<CustomerSegment> all = List.of();

  private int seq;
  private Runnable unsubOrders;
  private Runnable unsubCustomers;

  /**
   * 화면을 만듭니다.
   *
   * @param ctx 서비스 조립
   */
  public SegmentsPage(AppContext ctx) {
    this(ctx.segments(), ctx.events());
  }

  /** 서비스를 직접 받아 만듭니다(테스트·스냅샷용). */
  SegmentsPage(SegmentService service, EventBus events) {
    this.service = service;
    this.events = events;
    String[] options = new String[Segment.values().length + 1];
    options[0] = "전체";
    for (Segment s : Segment.values()) {
      options[s.ordinal() + 1] = s.label();
    }
    filter = new SegmentedControl(options);
    filter.onChange(i -> applyFilter());
    table.setRowKey(CustomerSegment::customerId);
    table.setEmptyState(
        new EmptyState("crown", "등급을 매길 주문이 없습니다", "최근 180일 주문이 쌓이면 고객 등급을 보여 드립니다"));
    view.setOpaque(false);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
    view.add(content(), "content");
    view.add(error, "error");
    rootCards.show(view, "content");
  }

  private JComponent content() {
    JPanel root = new JPanel(new BorderLayout(0, 20));
    root.setOpaque(false);
    JPanel row = new JPanel(new GridLayout(1, Segment.values().length, 16, 0));
    row.setOpaque(false);
    for (Segment s : Segment.values()) {
      SegmentCard c = new SegmentCard(s);
      cards.put(s, c);
      row.add(c.card);
    }
    root.add(row, BorderLayout.NORTH);
    JPanel lower = new JPanel(new BorderLayout(20, 0));
    lower.setOpaque(false);
    Card donutCard = new Card("매출 비중");
    donut.setPreferredSize(new Dimension(200, 220));
    donutCard.add(donut, BorderLayout.CENTER);
    JPanel donutWrap = new JPanel(new BorderLayout());
    donutWrap.setOpaque(false);
    donutWrap.add(donutCard, BorderLayout.NORTH);
    lower.add(donutWrap, BorderLayout.WEST);
    Card tableCard = new Card("고객");
    JPanel filterRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
    filterRow.setOpaque(false);
    filterRow.add(filter);
    JPanel tableBody = new JPanel(new BorderLayout(0, 12));
    tableBody.setOpaque(false);
    tableBody.add(filterRow, BorderLayout.NORTH);
    tableBody.add(table, BorderLayout.CENTER);
    tableCard.add(tableBody, BorderLayout.CENTER);
    lower.add(tableCard, BorderLayout.CENTER);
    root.add(lower, BorderLayout.CENTER);
    return root;
  }

  private static List<Column<CustomerSegment>> columns() {
    return List.of(
        Column.<CustomerSegment>text("고객", CustomerSegment::customerName, 15),
        new Column<CustomerSegment>(
            "등급", s -> s.segment().label(), 16, Align.CENTER, null, SegmentsPage::segmentBadge),
        new Column<CustomerSegment>(
            "R · F · M",
            s -> s.recency() + "/" + s.frequency() + "/" + s.monetary(),
            29,
            Align.CENTER,
            null,
            SegmentsPage::scoreBadges),
        Column.<CustomerSegment>number("주문 수", CustomerSegment::orderCount, 14),
        Column.<CustomerSegment>number("매출", CustomerSegment::totalAmount, 26));
  }

  /** R, F, M 점수 배지 세 개를 한 칸에 놓습니다. */
  private static JComponent scoreBadges(CustomerSegment s) {
    JPanel p = new JPanel(new FlowLayout(FlowLayout.CENTER, 3, 0));
    p.setOpaque(false);
    p.add(scoreBadge("R", s.recency()));
    p.add(scoreBadge("F", s.frequency()));
    p.add(scoreBadge("M", s.monetary()));
    p.setToolTipText(
        "최근성 " + s.recency() + " · 빈도 " + s.frequency() + " · 금액 " + s.monetary() + "점 (1~5)");
    return p;
  }

  private static JComponent segmentBadge(CustomerSegment s) {
    return new Badge(s.segment().label(), tone(s.segment()));
  }

  /** 점수 배지 하나입니다. 4점 이상은 성공색, 2점 이하는 주의색입니다. */
  static Badge scoreBadge(String axis, int score) {
    Tone t = score >= 4 ? Tone.SUCCESS : score <= 2 ? Tone.WARNING : Tone.NEUTRAL;
    return new Badge(axis + score, t);
  }

  /** 등급별 배지 색입니다. */
  static Tone tone(Segment s) {
    return switch (s) {
      case VIP -> Tone.ACCENT;
      case AT_RISK -> Tone.DANGER;
      case NEW -> Tone.SUCCESS;
      case LOYAL -> Tone.WARNING;
      case REGULAR -> Tone.NEUTRAL;
    };
  }

  /** 금액을 반올림하지 않고 ₩와 천 단위 쉼표로 씁니다. 소수는 있을 때만 붙입니다. */
  static String won(BigDecimal v) {
    if (v == null) {
      return "—";
    }
    DecimalFormat f = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
    return (v.signum() < 0 ? "-₩" : "₩") + f.format(v.abs());
  }

  /** 매출 비중(0~1)을 소수 첫째 자리 백분율로 씁니다. */
  static String percent(double share) {
    return String.format(Locale.ROOT, "%.1f%%", share * 100);
  }

  /** 등급과 요약을 다시 불러옵니다. */
  void reload() {
    int mine = ++seq;
    // 이미 불러온 결과가 있으면 로딩 표시 없이 갱신합니다(시뮬레이터가 주문을 계속 넣어도 깜박이지 않게).
    table.setLoading(all.isEmpty());
    Ui.async(
        () -> new Loaded(service.segments(), service.summary()),
        loaded -> {
          if (mine == seq) {
            show(loaded);
          }
        },
        e -> {
          if (mine == seq) {
            showError(e);
          }
        });
  }

  /** 한 번에 불러온 등급 목록과 요약입니다. */
  private record Loaded(List<CustomerSegment> segments, List<SegmentSummary> summary) {}

  private void show(Loaded loaded) {
    all = loaded.segments();
    List<String> labels = new ArrayList<>();
    List<Double> values = new ArrayList<>();
    Map<Segment, Double> revenue = new EnumMap<>(Segment.class);
    for (SegmentSummary s : loaded.summary()) {
      cards.get(s.segment()).set(s);
      revenue.put(s.segment(), s.revenue().doubleValue());
    }
    for (Segment s : DONUT_ORDER) {
      labels.add(s.label());
      values.add(revenue.getOrDefault(s, 0.0));
    }
    donut.setSlices(labels, values);
    table.setLoading(false);
    applyFilter();
    rootCards.show(view, "content");
  }

  private void showError(Throwable e) {
    table.setLoading(false);
    view.remove(error);
    error =
        new EmptyState("triangle-alert", "고객 등급을 불러오지 못했습니다", Ui.messageFor(e))
            .withAction("다시 시도", this::reload);
    view.add(error, "error");
    rootCards.show(view, "error");
    view.revalidate();
  }

  private void applyFilter() {
    int i = filter.selectedIndex();
    table.setRows(i == 0 ? all : rowsOf(Segment.values()[i - 1]));
  }

  private List<CustomerSegment> rowsOf(Segment s) {
    return all.stream().filter(c -> c.segment() == s).toList();
  }

  private void exportCsv(Segment s) {
    List<CustomerSegment> rows = rowsOf(s);
    JFileChooser chooser = new JFileChooser();
    chooser.setSelectedFile(new File("segment-" + s.name().toLowerCase(Locale.ROOT) + ".csv"));
    chooser.setFileFilter(new FileNameExtensionFilter("CSV 파일", "csv"));
    if (chooser.showSaveDialog(view) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    Path chosen = chooser.getSelectedFile().toPath();
    String name = chosen.getFileName().toString();
    Path file =
        name.toLowerCase(Locale.ROOT).endsWith(".csv")
            ? chosen
            : chosen.resolveSibling(name + ".csv");
    Ui.async(
        () -> {
          writeCsv(file, rows);
          return rows.size();
        },
        n -> Toast.success(view, s.label() + " 고객 " + n + "명을 CSV로 저장했습니다"));
  }

  /** 등급 고객 목록을 CSV로 씁니다. 금액은 반올림하지 않은 원래 값입니다. */
  static void writeCsv(Path file, List<CustomerSegment> rows) {
    try {
      CsvExporter.write(file, rows, csvColumns());
    } catch (IOException e) {
      throw new AppException("CSV 파일을 저장하지 못했습니다. 경로와 권한을 확인해 주세요.", e);
    }
  }

  private static List<CsvColumn<CustomerSegment>> csvColumns() {
    return List.of(
        new CsvColumn<>("고객 ID", s -> String.valueOf(s.customerId())),
        new CsvColumn<>("이름", CustomerSegment::customerName),
        new CsvColumn<>("등급", s -> s.segment().label()),
        new CsvColumn<>("R", s -> String.valueOf(s.recency())),
        new CsvColumn<>("F", s -> String.valueOf(s.frequency())),
        new CsvColumn<>("M", s -> String.valueOf(s.monetary())),
        new CsvColumn<>("주문 수", s -> String.valueOf(s.orderCount())),
        new CsvColumn<>("매출", s -> s.totalAmount().toPlainString()),
        new CsvColumn<>("첫 주문", s -> time(s.firstOrderAt())),
        new CsvColumn<>("최근 주문", s -> time(s.lastOrderAt())));
  }

  private static String time(LocalDateTime t) {
    return t == null ? "" : CSV_TIME.format(t);
  }

  /** 등급 카드 하나입니다(색 점, 이름, 고객 수, 매출 비중, 매출, CSV 버튼). */
  private final class SegmentCard {
    private final Card card = new Card();
    private final JLabel count = new JLabel("—");
    private final JLabel share = new JLabel("매출 비중 —");
    private final JLabel revenue = new JLabel("—");

    SegmentCard(Segment s) {
      JPanel body = new JPanel(new GridBagLayout());
      body.setOpaque(false);
      JPanel head = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
      head.setOpaque(false);
      head.add(new Dot(DONUT_ORDER.indexOf(s)));
      JLabel name = new JLabel(s.label());
      name.setFont(Fonts.semibold(14));
      head.add(name);
      // 숫자 글꼴에는 한글이 없어 "명"은 따로 둡니다.
      count.setFont(Fonts.numeric(26));
      JLabel unit = new JLabel("명");
      unit.setFont(Fonts.semibold(15));
      JPanel countRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
      countRow.setOpaque(false);
      countRow.add(count);
      countRow.add(unit);
      share.setFont(Fonts.regular(13));
      revenue.setFont(Fonts.regular(13));
      Button csv = new Button("CSV 저장", ButtonKind.GHOST);
      csv.setToolTipText("이 등급 고객 CSV로 저장");
      csv.addActionListener(e -> exportCsv(s));
      GridBagConstraints g = new GridBagConstraints();
      g.gridx = 0;
      g.weightx = 1;
      g.anchor = GridBagConstraints.LINE_START;
      g.insets = new Insets(0, 0, 6, 0);
      for (JComponent c : new JComponent[] {head, countRow, share, revenue}) {
        g.fill = GridBagConstraints.HORIZONTAL;
        body.add(c, g);
      }
      g.fill = GridBagConstraints.NONE;
      body.add(csv, g);
      card.add(body, BorderLayout.CENTER);
      Theme.addListener(this::recolor);
      recolor();
    }

    void set(SegmentSummary s) {
      count.setText(String.format(Locale.KOREA, "%,d", s.customerCount()));
      share.setText("매출 비중 " + percent(s.revenueShare()));
      revenue.setText(won(s.revenue()));
    }

    private void recolor() {
      share.setForeground(Theme.tokens().textMuted());
      revenue.setForeground(Theme.tokens().textMuted());
    }
  }

  /** 도넛 차트 조각과 같은 색의 작은 점입니다. */
  private static final class Dot extends JComponent {
    private static final long serialVersionUID = 1L;
    private final int index;

    Dot(int index) {
      this.index = index;
      setPreferredSize(new Dimension(10, 10));
    }

    @Override
    protected void paintComponent(Graphics g) {
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      Color c = DonutChart.colorAt(index);
      g2.setColor(c);
      g2.fillOval(0, 0, 10, 10);
      g2.dispose();
    }
  }

  @Override
  public String id() {
    return "segments";
  }

  @Override
  public String title() {
    return "고객 등급";
  }

  @Override
  public String icon() {
    return "crown";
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
    reload();
    unsubscribe();
    unsubOrders = events.subscribe(OrdersChanged.class, e -> Ui.onEdt(this::reload));
    unsubCustomers = events.subscribe(CustomersChanged.class, e -> Ui.onEdt(this::reload));
  }

  @Override
  public void onHide() {
    unsubscribe();
  }

  private void unsubscribe() {
    if (unsubOrders != null) {
      unsubOrders.run();
      unsubOrders = null;
    }
    if (unsubCustomers != null) {
      unsubCustomers.run();
      unsubCustomers = null;
    }
  }

  // ---- 테스트용 조회 ----

  DataTable<CustomerSegment> table() {
    return table;
  }

  SegmentedControl filter() {
    return filter;
  }

  /** 지금 보이는 상태("content" 또는 "error")입니다. */
  String visibleCard() {
    return error.isVisible() ? "error" : "content";
  }

  EmptyState error() {
    return error;
  }

  /** 등급 카드의 고객 수 글자입니다. */
  String countText(Segment s) {
    return cards.get(s).count.getText();
  }

  /** 등급 카드의 매출 비중 글자입니다. */
  String shareText(Segment s) {
    return cards.get(s).share.getText();
  }

  boolean subscribed() {
    return unsubOrders != null;
  }
}
