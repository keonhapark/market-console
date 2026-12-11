package market.ui.shell;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.AbstractAction;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Icons;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/**
 * 왼쪽 메뉴입니다. 펼침 240px과 접힘 72px 사이를 스프링으로 오갑니다. 접히면 묶음 이름과 메뉴 글자가 사라지고, 아이콘에 마우스를 올리면 화면 이름이 툴팁으로
 * 보입니다. 메뉴는 Tab으로 초점을 옮기고 Enter·Space로 엽니다.
 */
public final class Sidebar extends JComponent {

  private static final long serialVersionUID = 1L;

  /** 펼친 폭입니다. */
  public static final int EXPANDED = 240;

  /** 접은 폭입니다. */
  public static final int COLLAPSED = 72;

  private static final int PAD = 12;
  private static final int BRAND_H = 64;
  private static final int ITEM_H = 40;
  private static final int GROUP_H = 32;
  private static final int ICON = 18;

  private final transient List<Entry> entries = new ArrayList<>();
  private final transient Consumer<String> onSelect;
  private String activeId;
  private String hoverId;
  private boolean collapsed;
  private int scrollY;
  private double width = EXPANDED;
  private transient Animation anim;
  private final transient List<Runnable> widthListeners = new ArrayList<>();

  /** 사이드바의 한 줄: 묶음 제목이거나 메뉴입니다. */
  private record Entry(NavGroup group, Page page, int y, int h) {}

  /**
   * 사이드바를 만듭니다.
   *
   * @param pages 사이드바 순서의 화면들
   * @param onSelect 메뉴를 고르면 화면 id를 받습니다
   */
  @SuppressWarnings("this-escape") // 생성 중 리스너 등록과 배치 계산만 합니다
  public Sidebar(List<Page> pages, Consumer<String> onSelect) {
    this.onSelect = onSelect;
    int y = BRAND_H + 8;
    NavGroup last = null;
    for (Page p : pages) {
      if (p.group() != last) {
        entries.add(new Entry(p.group(), null, y, GROUP_H));
        y += GROUP_H;
        last = p.group();
      }
      entries.add(new Entry(p.group(), p, y, ITEM_H));
      y += ITEM_H + 2;
    }
    setFocusable(true);
    setToolTipText("");
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            String id = pageAt(e.getY());
            if ((id == null) != (hoverId == null) || id != null && !id.equals(hoverId)) {
              hoverId = id;
              setCursor(
                  id == null
                      ? Cursor.getDefaultCursor()
                      : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
              repaint();
            }
          }

          @Override
          public void mouseExited(MouseEvent e) {
            hoverId = null;
            repaint();
          }

          @Override
          public void mouseClicked(MouseEvent e) {
            if (e.getY() > getHeight() - toggleHeight()) {
              setCollapsed(!collapsed);
              return;
            }
            String id = pageAt(e.getY());
            if (id != null) {
              onSelect.accept(id);
            }
          }
        };
    addMouseListener(mouse);
    // 화면이 많거나 창이 낮아 메뉴가 넘치면 휠로 스크롤합니다.
    addMouseWheelListener(e -> {
      int next = Math.max(0, Math.min(maxScroll(), scrollY + e.getUnitsToScroll() * 8));
      if (next != scrollY) {
        scrollY = next;
        repaint();
      }
    });
    addMouseMotionListener(mouse);
    bindKeys();
    updateAccessibleName();
  }

  private void bindKeys() {
    getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), "next");
    getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0), "prev");
    getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open");
    getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "open");
    getActionMap().put("next", action(() -> moveFocus(1)));
    getActionMap().put("prev", action(() -> moveFocus(-1)));
    getActionMap()
        .put(
            "open",
            action(() -> {
              if (hoverId != null) {
                onSelect.accept(hoverId);
              }
            }));
  }

  private static AbstractAction action(Runnable r) {
    return new AbstractAction() {
      private static final long serialVersionUID = 1L;

      @Override
      public void actionPerformed(java.awt.event.ActionEvent e) {
        r.run();
      }
    };
  }

  /** 키보드로 메뉴 사이를 옮깁니다. 고른 줄은 마우스를 올린 것처럼 표시됩니다. */
  private void moveFocus(int dir) {
    List<String> ids = new ArrayList<>();
    for (Entry e : entries) {
      if (e.page() != null) {
        ids.add(e.page().id());
      }
    }
    if (ids.isEmpty()) {
      return;
    }
    String from = hoverId != null ? hoverId : activeId;
    int i = from == null ? -1 : ids.indexOf(from);
    hoverId = ids.get(Math.floorMod(i + dir, ids.size()));
    reveal(hoverId);
    updateAccessibleName();
    repaint();
  }

  @Override
  public AccessibleContext getAccessibleContext() {
    if (accessibleContext == null) {
      accessibleContext = new AccessibleSidebar();
    }
    return accessibleContext;
  }

  /** 화면 읽기 프로그램용: 메뉴 목록 역할입니다. 이름은 고른 메뉴를 따라 바뀝니다. */
  private final class AccessibleSidebar extends AccessibleJComponent {
    private static final long serialVersionUID = 1L;

    @Override
    public AccessibleRole getAccessibleRole() {
      return AccessibleRole.LIST;
    }
  }

  /** 지금 화면을 표시합니다. */
  public void setActive(String pageId) {
    activeId = pageId;
    updateAccessibleName();
    repaint();
  }

  /** 접혀 있거나 접히는 중이면 true입니다. */
  public boolean isCollapsed() {
    return collapsed;
  }

  /** 지금 폭(애니메이션 중이면 중간값)입니다. */
  public int currentWidth() {
    return (int) Math.round(width);
  }

  /** 폭이 바뀔 때마다 불립니다(셸이 배치를 다시 합니다). */
  public void addWidthListener(Runnable r) {
    widthListeners.add(r);
  }

  /** 스프링으로 접거나 폅니다. */
  public void setCollapsed(boolean c) {
    if (c == collapsed && anim == null) {
      return;
    }
    collapsed = c;
    double target = c ? COLLAPSED : EXPANDED;
    if (anim != null && anim.isRunning()) {
      // 연타해도 지금 속도를 이어받아 방향만 틉니다.
      anim.retarget(target);
      return;
    }
    ShellFreeze.setSidebar(true);
    boolean started = false;
    try {
      anim =
          Animator.animate(
              width,
              target,
              SpringSpec.SNAPPY,
              v -> {
                width = v;
                revalidate();
                for (Runnable r : widthListeners) {
                  r.run();
                }
                repaint();
              },
              () -> {
                anim = null;
                ShellFreeze.setSidebar(false);
              });
      started = true;
    } finally {
      if (!started) {
        ShellFreeze.setSidebar(false);
      }
    }
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(currentWidth(), 600);
  }

  @Override
  public String getToolTipText(MouseEvent e) {
    if (e.getY() > getHeight() - toggleHeight()) {
      return collapsed ? "메뉴 펼치기" : "메뉴 접기";
    }
    if (!collapsed) {
      return null;
    }
    String id = pageAt(e.getY());
    for (Entry en : entries) {
      if (en.page() != null && en.page().id().equals(id)) {
        return en.page().title();
      }
    }
    return null;
  }

  private String pageAt(int screenY) {
    if (screenY < BRAND_H || screenY >= menuLimit()) {
      return null; // 머리(로고)나 접기 단추 영역
    }
    int y = screenY + scrollY;
    for (Entry e : entries) {
      if (e.page() != null && y >= e.y() && y < e.y() + e.h()) {
        return e.page().id();
      }
    }
    return null;
  }

  /** 메뉴를 그릴 수 있는 아래 한계(접기 단추 위)입니다. */
  private int menuLimit() {
    return getHeight() - toggleHeight();
  }

  /** 메뉴가 넘칠 때 스크롤할 수 있는 최대 거리입니다. */
  private int maxScroll() {
    int bottom = entries.isEmpty() ? 0 : entries.get(entries.size() - 1).y() + ITEM_H + 8;
    return Math.max(0, bottom - menuLimit());
  }

  /** 키보드로 고른 메뉴가 보이도록 스크롤합니다. */
  private void reveal(String id) {
    for (Entry e : entries) {
      if (e.page() != null && e.page().id().equals(id)) {
        if (e.y() - scrollY < BRAND_H) {
          scrollY = Math.max(0, e.y() - BRAND_H - GROUP_H);
        } else if (e.y() + e.h() - scrollY > menuLimit()) {
          scrollY = Math.min(maxScroll(), e.y() + e.h() - menuLimit() + 8);
        }
        return;
      }
    }
  }

  private static int toggleHeight() {
    return ITEM_H + PAD * 2;
  }

  /** 화면 읽기 프로그램이 읽을 이름: 지금 고른 메뉴를 알려 줍니다. */
  private void updateAccessibleName() {
    String target = hoverId != null ? hoverId : activeId;
    for (Entry e : entries) {
      if (e.page() != null && e.page().id().equals(target)) {
        getAccessibleContext().setAccessibleName("메뉴: " + e.page().title());
        return;
      }
    }
    getAccessibleContext().setAccessibleName("메뉴");
  }

  /** 펼친 정도(0 접힘 ~ 1 펼침)입니다. 글자를 흐리게 할 때 씁니다. */
  private double openness() {
    return Math.max(0, Math.min(1, (width - COLLAPSED) / (double) (EXPANDED - COLLAPSED)));
  }

  @Override
  protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      Tokens t = Theme.tokens();
      g.setColor(t.surface());
      g.fillRect(0, 0, getWidth(), getHeight());
      g.setColor(t.border());
      g.fillRect(getWidth() - 1, 0, 1, getHeight());
      double open = openness();
      paintBrand(g, t, open);
      // 메뉴는 로고 아래와 접기 단추 위 사이에만 그리고, 넘치면 스크롤한 만큼 올립니다.
      scrollY = Math.min(scrollY, maxScroll());
      Graphics2D menu = (Graphics2D) g.create();
      try {
        menu.clipRect(0, BRAND_H, getWidth(), Math.max(0, menuLimit() - BRAND_H));
        menu.translate(0, -scrollY);
        for (Entry e : entries) {
          if (e.page() == null) {
            paintGroup(menu, t, e, open);
          } else {
            paintItem(menu, t, e, open);
          }
        }
      } finally {
        menu.dispose();
      }
      paintToggle(g, t, open);
    } finally {
      g.dispose();
    }
  }

  private void paintBrand(Graphics2D g, Tokens t, double open) {
    int s = 32;
    int x = (COLLAPSED - s) / 2;
    int y = (BRAND_H - s) / 2;
    g.setColor(t.accent());
    g.fillRoundRect(x, y, s, s, 10, 10);
    Icon ic = Icons.get("shopping-cart", 18, t.onAccent());
    ic.paintIcon(this, g, x + (s - 18) / 2, y + (s - 18) / 2);
    if (open > 0.05) {
      g.setFont(Fonts.bold(16));
      g.setColor(withAlpha(t.text(), open));
      FontMetrics fm = g.getFontMetrics();
      g.drawString("마켓 콘솔", x + s + 12, BRAND_H / 2 + (fm.getAscent() - fm.getDescent()) / 2);
    }
  }

  private void paintGroup(Graphics2D g, Tokens t, Entry e, double open) {
    if (open < 0.05) {
      // 접혔을 때는 묶음 사이를 짧은 선으로 나눕니다.
      g.setColor(t.border());
      g.fillRect(PAD + 12, e.y() + e.h() / 2, COLLAPSED - (PAD + 12) * 2, 1);
      return;
    }
    g.setFont(Fonts.semibold(11));
    g.setColor(withAlpha(t.textMuted(), open));
    g.drawString(e.group().label(), PAD + 12, e.y() + e.h() - 10);
  }

  private void paintItem(Graphics2D g, Tokens t, Entry e, double open) {
    boolean active = e.page().id().equals(activeId);
    boolean hover = e.page().id().equals(hoverId);
    int x = PAD;
    int w = getWidth() - PAD * 2;
    if (active || hover) {
      g.setColor(active ? t.accentSoft() : t.surfaceAlt());
      g.fillRoundRect(x, e.y(), w, e.h(), 10, 10);
    }
    Color fg = active ? t.accent() : t.textMuted();
    int iconX = (COLLAPSED - ICON) / 2;
    Icons.get(e.page().icon(), ICON, fg).paintIcon(this, g, iconX, e.y() + (e.h() - ICON) / 2);
    if (open > 0.05) {
      g.setFont(active ? Fonts.semibold(14) : Fonts.regular(14));
      g.setColor(withAlpha(active ? t.text() : t.textMuted(), open));
      FontMetrics fm = g.getFontMetrics();
      g.drawString(
          e.page().title(),
          iconX + ICON + 14,
          e.y() + (e.h() + fm.getAscent() - fm.getDescent()) / 2);
    }
  }

  private void paintToggle(Graphics2D g, Tokens t, double open) {
    int y = getHeight() - ITEM_H - PAD;
    String icon = collapsed ? "panel-left-open" : "panel-left-close";
    int iconX = (COLLAPSED - ICON) / 2;
    Icons.get(icon, ICON, t.textMuted()).paintIcon(this, g, iconX, y + (ITEM_H - ICON) / 2);
    if (open > 0.05) {
      g.setFont(Fonts.regular(13));
      g.setColor(withAlpha(t.textMuted(), open));
      FontMetrics fm = g.getFontMetrics();
      g.drawString("메뉴 접기", iconX + ICON + 14, y + (ITEM_H + fm.getAscent() - fm.getDescent()) / 2);
    }
  }

  private static Color withAlpha(Color c, double a) {
    return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(c.getAlpha() * a));
  }
}
