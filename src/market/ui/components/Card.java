package market.ui.components;

import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/** 흰 바탕(다크는 표면색)·1px 테두리·큰 반경의 본문 카드입니다. 유리를 쓰지 않습니다. 기본 배치는 BorderLayout입니다. */
public class Card extends JPanel {

  private static final long serialVersionUID = 1L;

  /** 제목 없는 카드를 만듭니다. */
  public Card() {
    this(null);
  }

  /**
   * 제목이 있는 카드를 만듭니다. 제목은 NORTH에 들어갑니다.
   *
   * @param title 제목(null이면 없음)
   */
  @SuppressWarnings("this-escape") // 생성 중 자식 배치만 하고 하위 클래스 상태는 읽지 않습니다
  public Card(String title) {
    super(new BorderLayout(0, 12));
    setOpaque(false);
    int pad = Theme.tokens().space5();
    setBorder(BorderFactory.createEmptyBorder(pad, pad, pad, pad));
    if (title != null) {
      JLabel l = new JLabel(title);
      l.setFont(Fonts.semibold(16));
      add(l, BorderLayout.NORTH);
    }
  }

  @Override
  protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      Tokens t = Theme.tokens();
      double r = t.radiusLg() * 2.0;
      RoundRectangle2D shape =
          new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1.0, getHeight() - 1.0, r, r);
      g.setColor(t.surface());
      g.fill(shape);
      g.setColor(t.border());
      g.draw(shape);
    } finally {
      g.dispose();
    }
  }
}
