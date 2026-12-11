package market.ui.components.charts;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import market.ui.Formats;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;

/** 도넛 차트 아래에 붙이는 범례입니다. 항목마다 계열색 점, 이름, 비율, 금액을 보여 줍니다. */
public final class DonutLegend extends JPanel {

  private static final long serialVersionUID = 1L;
  private static final int DOT = 10;

  /** 빈 범례를 만듭니다. */
  public DonutLegend() {
    super(new GridLayout(0, 1, 0, 6));
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
  }

  /**
   * 항목을 바꿉니다. 비율은 values 합계 기준이며, 합계가 0이면 0%로 표시합니다.
   *
   * @param labels 항목 이름(도넛 조각 순서)
   * @param values 항목 값(원 단위 금액)
   */
  public void setItems(List<String> labels, List<Double> values) {
    removeAll();
    double total = values.stream().mapToDouble(Double::doubleValue).sum();
    for (int i = 0; i < labels.size(); i++) {
      double v = values.get(i);
      double pct = total > 0 ? v * 100 / total : 0;
      JPanel row = new JPanel(new BorderLayout(8, 0));
      row.setOpaque(false);
      JLabel name = new JLabel(labels.get(i), dot(DonutChart.colorAt(i)), JLabel.LEADING);
      name.setFont(Fonts.regular(12));
      JLabel num =
          new JLabel(
              String.format(Locale.KOREA, "%.1f%%  ·  %s", pct, Formats.won(v)), JLabel.TRAILING);
      num.setFont(Fonts.regular(12));
      num.setForeground(Theme.tokens().textMuted());
      row.add(name, BorderLayout.WEST);
      row.add(num, BorderLayout.EAST);
      add(row);
    }
    revalidate();
    repaint();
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
}
