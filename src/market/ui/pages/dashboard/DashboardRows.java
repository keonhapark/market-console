package market.ui.pages.dashboard;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.format.DateTimeFormatter;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import market.domain.Order;
import market.domain.OrderStatus;
import market.domain.SimEvent;
import market.domain.StockForecast;
import market.ui.Formats;
import market.ui.components.Badge;
import market.ui.components.Tone;
import market.ui.components.charts.RunwayBar;
import market.ui.pages.forecast.ForecastRows;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;

/** 대시보드 카드 안의 한 줄들(재고 예측, 최근 주문, 실시간 주문)을 만듭니다. 좁은 칸에서도 읽히도록 표 대신 두 줄짜리 목록을 씁니다. */
final class DashboardRows {
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm");
  private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

  private DashboardRows() {}

  static JComponent forecast(StockForecast f) {
    JLabel name = label(f.productName(), 13, true, false);
    JLabel days = label(ForecastRows.daysText(f.daysLeft()) + " 남음", 13, true, false);
    days.setForeground(ForecastRows.tone(f.risk()).fg(Theme.tokens()));
    RunwayBar bar = new RunwayBar();
    bar.set(f.daysLeft() == null ? 0 : f.daysLeft(), ForecastRows.RUNWAY_MAX_DAYS, f.risk());
    JLabel hint =
        label(
            "추천 발주 "
                + f.recommendedQty()
                + "개 · 하루 평균 "
                + ForecastRows.avgText(f.avgDailySales())
                + "개 판매",
            12,
            false,
            true);
    JPanel p = column();
    p.add(split(name, days));
    p.add(bar);
    p.add(split(hint, null));
    return p;
  }

  static JComponent order(Order o) {
    String items =
        o.items().isEmpty()
            ? "상품 정보 없음"
            : o.items().get(0).productName()
                + (o.items().size() > 1 ? " 외 " + (o.items().size() - 1) + "건" : "");
    JLabel who = label(o.customerName() + " · " + items, 13, true, false);
    JLabel amount = label(Formats.won(o.totalAmount()), 13, true, false);
    JLabel when = label("#" + o.id() + " · " + TIME.format(o.orderedAt()), 12, false, true);
    JPanel p = column();
    p.add(split(who, amount));
    p.add(split(when, new Badge(statusLabel(o.status()), statusTone(o.status()))));
    return p;
  }

  static JComponent event(SimEvent e) {
    JLabel who = label(e.customerName() + " · " + e.summary(), 13, true, false);
    JLabel amount = label(e.accepted() ? Formats.won(e.amount()) : "", 13, true, false);
    String note = CLOCK.format(e.at()) + (e.accepted() ? "" : " · " + e.reason());
    JPanel p = column();
    p.add(split(who, amount));
    p.add(
        split(
            label(note, 12, false, true),
            new Badge(e.accepted() ? "접수" : "보류", e.accepted() ? Tone.SUCCESS : Tone.WARNING)));
    return p;
  }

  private static String statusLabel(OrderStatus s) {
    return s.label();
  }

  private static Tone statusTone(OrderStatus s) {
    return switch (s) {
      case PAID -> Tone.ACCENT;
      case SHIPPED -> Tone.WARNING;
      case DELIVERED -> Tone.SUCCESS;
      case CANCELLED -> Tone.DANGER;
    };
  }

  private static JPanel column() {
    JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setOpaque(false);
    return p;
  }

  /** 왼쪽 글자는 남는 폭을 쓰고(길면 말줄임), 오른쪽 요소는 제 폭을 지킵니다. */
  private static JPanel split(JComponent left, JComponent right) {
    JPanel row = new JPanel(new BorderLayout(8, 0));
    row.setOpaque(false);
    left.setMinimumSize(new java.awt.Dimension(0, left.getPreferredSize().height));
    row.add(left, BorderLayout.CENTER);
    if (right != null) {
      JPanel east = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
      east.setOpaque(false);
      east.add(right);
      row.add(east, BorderLayout.EAST);
    }
    return row;
  }

  private static JLabel label(String text, float size, boolean semibold, boolean muted) {
    JLabel l = new JLabel(text);
    l.setFont(semibold ? Fonts.semibold(size) : Fonts.regular(size));
    if (muted) {
      l.setForeground(Theme.tokens().textMuted());
    }
    return l;
  }
}
