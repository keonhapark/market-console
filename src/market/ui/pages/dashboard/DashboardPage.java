package market.ui.pages.dashboard;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JPanel;
import market.app.AppContext;
import market.ui.components.Card;
import market.ui.components.EmptyState;
import market.ui.components.KpiCard;
import market.ui.components.SegmentedControl;
import market.ui.components.Tone;
import market.ui.components.charts.LineChart;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;

/**
 * 대시보드 화면의 배치입니다(지표 카드 4개, 매출 추이, 재고 예측 미리보기, 최근 주문). 데이터 연결은 W4가 이 클래스에 더합니다. 지금은 모든 칸이 빈 상태입니다.
 */
public final class DashboardPage implements Page {

  private static final int GAP = 20;

  private final AppContext ctx;
  private final JPanel view = new JPanel(new GridBagLayout());
  private final KpiCard sales = new KpiCard("오늘 매출");
  private final KpiCard orders = new KpiCard("오늘 주문");
  private final KpiCard average = new KpiCard("평균 주문 금액");
  private final KpiCard risk = new KpiCard("재고 위험 상품");
  private final LineChart trend = new LineChart();
  private final SegmentedControl range = new SegmentedControl("7일", "30일", "90일");

  /**
   * 대시보드를 만듭니다.
   *
   * @param ctx 서비스 조립(W4가 데이터 연결에 씁니다)
   */
  public DashboardPage(AppContext ctx) {
    this.ctx = ctx;
    view.setOpaque(false);
    for (KpiCard k : List.of(sales, orders, average, risk)) {
      k.setValue("—", null, Tone.NEUTRAL);
    }
    range.setSelectedIndex(1);
    trend.setPreferredSize(new Dimension(520, 240));
    trend.setSeries(List.of(), List.of(), null);
    layoutCards();
  }

  /** 서비스 조립입니다. */
  AppContext ctx() {
    return ctx;
  }

  private void layoutCards() {
    GridBagConstraints c = new GridBagConstraints();
    c.fill = GridBagConstraints.BOTH;
    c.insets = new Insets(0, 0, GAP, GAP);
    c.weightx = 1;
    c.gridy = 0;
    KpiCard[] kpis = {sales, orders, average, risk};
    for (int i = 0; i < kpis.length; i++) {
      c.gridx = i;
      c.insets = new Insets(0, 0, GAP, i == kpis.length - 1 ? 0 : GAP);
      view.add(kpis[i], c);
    }
    Card trendCard = new Card("매출 추이");
    JPanel rangeRow = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
    rangeRow.setOpaque(false);
    rangeRow.add(range);
    trendCard.add(rangeRow, BorderLayout.SOUTH);
    trendCard.add(trend, BorderLayout.CENTER);
    c.gridx = 0;
    c.gridy = 1;
    c.gridwidth = 3;
    c.weighty = 1;
    c.insets = new Insets(0, 0, GAP, GAP);
    view.add(trendCard, c);
    Card forecast = new Card("재고 예측 미리보기");
    forecast.add(
        new EmptyState("package-search", "예측할 판매 기록이 없습니다", "주문이 쌓이면 남은 재고 일수를 보여 드립니다"),
        BorderLayout.CENTER);
    c.gridx = 3;
    c.gridwidth = 1;
    c.insets = new Insets(0, 0, GAP, 0);
    view.add(forecast, c);
    Card recent = new Card("최근 주문");
    recent.add(
        new EmptyState("receipt", "아직 주문이 없습니다", "새 주문을 등록하거나 시뮬레이터를 켜 보세요"), BorderLayout.CENTER);
    recent.setPreferredSize(new Dimension(400, 280));
    c.gridx = 0;
    c.gridy = 2;
    c.gridwidth = 4;
    c.weighty = 0;
    c.insets = new Insets(0, 0, 0, 0);
    view.add(recent, c);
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
}
