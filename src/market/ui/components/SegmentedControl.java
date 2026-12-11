package market.ui.components;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.IntConsumer;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/** 몇 개 중 하나를 고르는 토글입니다(예: 14일 / 30일 / 90일). 선택 표시는 스프링으로 미끄러집니다. 좌우 화살표로도 고릅니다. */
public final class SegmentedControl extends JComponent {

  private static final long serialVersionUID = 1L;
  private static final int PAD = 3;
  private static final int ITEM_PAD_X = 12;
  private static final int HEIGHT = 30;

  private final transient List<String> options;
  private int selected;
  private double indicator;
  private transient IntConsumer listener;
  private transient Animation anim;

  /**
   * 토글을 만듭니다. 처음에는 첫 항목이 선택됩니다.
   *
   * @param options 항목 이름들(1개 이상)
   */
  @SuppressWarnings("this-escape") // 생성 중 리스너 등록만 합니다
  public SegmentedControl(String... options) {
    if (options.length == 0) {
      throw new IllegalArgumentException("항목이 하나 이상 있어야 합니다");
    }
    this.options = List.of(options);
    setFont(Fonts.semibold(12));
    setFocusable(true);
    addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent e) {
            requestFocusInWindow();
            int w = itemWidth();
            if (w > 0) {
              setSelectedIndex(
                  Math.min(SegmentedControl.this.options.size() - 1, (e.getX() - PAD) / w));
            }
          }
        });
    addFocusListener(
        new FocusAdapter() {
          @Override
          public void focusGained(FocusEvent e) {
            repaint();
          }

          @Override
          public void focusLost(FocusEvent e) {
            repaint();
          }
        });
    addKeyListener(
        new KeyAdapter() {
          @Override
          public void keyPressed(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.VK_LEFT) {
              setSelectedIndex(Math.max(0, selected - 1));
            } else if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
              setSelectedIndex(Math.min(SegmentedControl.this.options.size() - 1, selected + 1));
            }
          }
        });
  }

  /** 선택한 항목 번호(0부터)입니다. */
  public int selectedIndex() {
    return selected;
  }

  /** 항목을 고릅니다. 바뀌었으면 리스너를 부릅니다. */
  public void setSelectedIndex(int i) {
    if (i < 0 || i >= options.size()) {
      throw new IllegalArgumentException("항목 번호가 범위를 벗어났습니다: " + i);
    }
    if (i == selected) {
      return;
    }
    selected = i;
    if (anim != null && anim.isRunning()) {
      // 연타해도 속도를 이어받아 부드럽게 방향을 틉니다.
      anim.retarget(i);
    } else {
      startIndicator(i);
    }
    if (listener != null) {
      listener.accept(i);
    }
  }

  private void startIndicator(int i) {
    anim =
        Animator.animate(
            indicator,
            i,
            SpringSpec.SNAPPY,
            v -> {
              indicator = v;
              repaint();
            },
            null);
  }

  @Override
  public AccessibleContext getAccessibleContext() {
    if (accessibleContext == null) {
      accessibleContext = new AccessibleSegmented();
    }
    return accessibleContext;
  }

  /** 화면 읽기 프로그램에 "선택한 항목(번호/개수)"을 알려 줍니다. */
  private final class AccessibleSegmented extends AccessibleJComponent {
    private static final long serialVersionUID = 1L;

    @Override
    public AccessibleRole getAccessibleRole() {
      return AccessibleRole.PAGE_TAB_LIST;
    }

    @Override
    public String getAccessibleName() {
      String own = super.getAccessibleName();
      String sel = options.get(selected) + " (" + (selected + 1) + "/" + options.size() + ")";
      return own == null ? sel : own + ": " + sel;
    }
  }

  /** 선택이 바뀌면 새 항목 번호를 받습니다. */
  public void onChange(IntConsumer l) {
    this.listener = l;
  }

  @Override
  public Dimension getPreferredSize() {
    FontMetrics fm = getFontMetrics(getFont());
    int max = 0;
    for (String o : options) {
      max = Math.max(max, fm.stringWidth(o));
    }
    return new Dimension((max + ITEM_PAD_X * 2) * options.size() + PAD * 2, HEIGHT);
  }

  @Override
  public Dimension getMaximumSize() {
    return getPreferredSize();
  }

  private int itemWidth() {
    return (getWidth() - PAD * 2) / options.size();
  }

  @Override
  protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      Tokens t = Theme.tokens();
      int h = getHeight();
      g.setColor(t.surfaceAlt());
      g.fillRoundRect(0, 0, getWidth(), h, t.radiusSm() * 2, t.radiusSm() * 2);
      int w = itemWidth();
      int x = PAD + (int) Math.round(indicator * w);
      g.setColor(Theme.isDark() ? t.border() : t.surface());
      g.fillRoundRect(x, PAD, w, h - PAD * 2, t.radiusSm() + 4, t.radiusSm() + 4);
      if (hasFocus()) {
        g.setColor(t.accent());
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(1, 1, getWidth() - 2, h - 2, t.radiusSm() * 2, t.radiusSm() * 2);
      }
      g.setFont(getFont());
      FontMetrics fm = g.getFontMetrics();
      for (int i = 0; i < options.size(); i++) {
        String o = options.get(i);
        g.setColor(i == selected ? t.text() : t.textMuted());
        int tx = PAD + i * w + (w - fm.stringWidth(o)) / 2;
        g.drawString(o, tx, (h + fm.getAscent() - fm.getDescent()) / 2);
      }
    } finally {
      g.dispose();
    }
  }
}
