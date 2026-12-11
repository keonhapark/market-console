package market.ui.pages.simulator;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import market.app.AppContext;
import market.domain.SimEvent;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.Column;
import market.ui.components.DataTable;
import market.ui.components.EmptyState;
import market.ui.components.KpiCard;
import market.ui.components.Tone;
import market.ui.components.Ui;
import market.ui.pages.orders.PageSupport;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;

/** 실시간 주문 시뮬레이터 화면(C2)입니다. 시작·정지, 속도, 최근 50건 피드, 성공·거절·분당 처리량을 보입니다. */
public final class SimulatorPage implements Page {
  private static final int FEED = 50;
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

  private final AppContext ctx;
  private final JPanel view = new JPanel(new BorderLayout(0, 12));
  private final Button toggle = new Button("시작", "play", ButtonKind.PRIMARY);
  private final JSlider rate = new JSlider(1, 600, 60);
  private final JLabel rateLabel = new JLabel();
  private final KpiCard accepted = new KpiCard("성공 주문");
  private final KpiCard rejected = new KpiCard("거절");
  private final KpiCard throughput = new KpiCard("최근 1분 처리");
  private final DataTable<SimEvent> table =
      new DataTable<>(
          List.of(
              Column.<SimEvent>text("시각", e -> e.at().format(TIME), 12),
              Column.<SimEvent>text("고객", SimEvent::customerName, 14),
              Column.<SimEvent>text("주문", SimEvent::summary, 26),
              Column.<SimEvent>number("금액", SimEvent::amount, 14),
              Column.<SimEvent>text("결과", e -> e.accepted() ? "접수" : e.reason(), 34)));
  // 아래 상태는 모두 화면 스레드에서만 바꿉니다.
  private final Deque<SimEvent> feed = new ArrayDeque<>();
  private final Deque<Long> recent = new ArrayDeque<>();
  private int acceptedCount;
  private int rejectedCount;
  private final Timer tick = new Timer(1000, e -> refreshStatus());

  /**
   * 시뮬레이터 화면을 만듭니다. 다른 화면에 있는 동안의 주문도 세도록 구독은 앱이 끝날 때까지 유지합니다.
   *
   * @param ctx 서비스
   */
  public SimulatorPage(AppContext ctx) {
    this.ctx = ctx;
    view.setOpaque(false);
    view.putClientProperty(AppShell.FILL_VIEWPORT, true);
    table.setEmptyState(new EmptyState("radio", "아직 주문이 없습니다", "시작을 누르면 가상 주문이 들어옵니다"));
    rate.setOpaque(false);
    rate.addChangeListener(e -> {
      rateLabel.setText("분당 " + rate.getValue() + "건");
      if (ctx.simulator().isRunning()) {
        ctx.simulator().setRate(rate.getValue());
      }
    });
    rateLabel.setText("분당 " + rate.getValue() + "건");
    toggle.addActionListener(e -> toggle());
    JPanel kpis = new JPanel(new GridLayout(1, 3, 12, 0));
    kpis.setOpaque(false);
    kpis.add(accepted);
    kpis.add(rejected);
    kpis.add(throughput);
    JPanel top = new JPanel(new BorderLayout(0, 12));
    top.setOpaque(false);
    top.add(PageSupport.row(toggle, rate, rateLabel), BorderLayout.NORTH);
    top.add(kpis, BorderLayout.CENTER);
    view.add(top, BorderLayout.NORTH);
    Card tableCard = new Card();
    tableCard.add(table, BorderLayout.CENTER);
    view.add(tableCard, BorderLayout.CENTER);
    ctx.simulator().addListener(e -> SwingUtilities.invokeLater(() -> add(e)));
    refreshStatus();
  }

  @Override
  public String id() {
    return "simulator";
  }

  @Override
  public String title() {
    return "주문 시뮬레이터";
  }

  @Override
  public String icon() {
    return "radio";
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
    table.setRows(new ArrayList<>(feed));
    refreshStatus();
    tick.start();
  }

  @Override
  public void onHide() {
    tick.stop();
  }

  private void toggle() {
    if (!ctx.simulator().isRunning()) {
      ctx.simulator().start(rate.getValue());
      refreshStatus();
      return;
    }
    // stop()은 처리 중인 주문을 기다리므로 화면 스레드 밖에서 부릅니다.
    toggle.setEnabled(false);
    Ui.async(
        () -> {
          ctx.simulator().stop();
          return true;
        },
        ok -> {
          toggle.setEnabled(true);
          refreshStatus();
        },
        error -> toggle.setEnabled(true));
  }

  private void add(SimEvent e) {
    feed.addFirst(e);
    while (feed.size() > FEED) {
      feed.removeLast();
    }
    if (e.accepted()) {
      acceptedCount++;
      recent.addLast(System.nanoTime());
    } else {
      rejectedCount++;
    }
    if (view.isShowing()) {
      table.setRows(new ArrayList<>(feed));
      refreshStatus();
    }
  }

  private void refreshStatus() {
    long cutoff = System.nanoTime() - 60_000_000_000L;
    while (!recent.isEmpty() && recent.peekFirst() < cutoff) {
      recent.removeFirst();
    }
    accepted.setValue(acceptedCount + "건", null, Tone.SUCCESS);
    rejected.setValue(rejectedCount + "건", null, rejectedCount > 0 ? Tone.WARNING : Tone.NEUTRAL);
    throughput.setValue(recent.size() + "건", null, Tone.NEUTRAL);
    boolean running = ctx.simulator().isRunning();
    toggle.setText(running ? "정지" : "시작");
    toggle.setIconName(running ? "pause" : "play");
  }
}
