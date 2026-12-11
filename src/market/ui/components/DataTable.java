package market.ui.components;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import market.domain.ProductSort;
import market.ui.Formats;
import market.ui.glass.GlassStyle;
import market.ui.glass.GlassSurface;
import market.ui.motion.Animation;
import market.ui.motion.Animator;
import market.ui.motion.SpringSpec;
import market.ui.theme.Fonts;
import market.ui.theme.Icons;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/**
 * 목록 화면의 표입니다. 정렬은 서버가 합니다: 정렬 키가 있는 열 머리글을 누르면 {@link #onSortRequested} 콜백이 (키, 오름차순 여부)로 불리고, 화면은
 * 그 결과로 {@link #setRows}를 다시 부릅니다. 같은 머리글을 다시 누르면 방향이 바뀝니다.
 *
 * <p>렌더러가 없는 칸은 값 타입에 따라 표시합니다: {@link BigDecimal}은 "₩12,000", 그 밖의 숫자는 쉼표, {@link LocalDate}는
 * "2026-12-11", {@link LocalDateTime}은 "2026-12-11 14:05", null은 "—".
 *
 * <p>행을 고르면 아래쪽에 유리 일괄 작업 바가 올라옵니다({@link #addBulkAction}).
 *
 * @param <T> 행 타입
 */
public class DataTable<T> extends JPanel {

  private static final long serialVersionUID = 1L;
  private static final int ROW_HEIGHT = 44;

  /** 열의 최소 폭(px)입니다. 창이 좁아 이 합보다 작아지면 가로로 스크롤됩니다. */
  private static final int MIN_COL_WIDTH = 72;

  private static final int BAR_GAP = 16;
  private static final DateTimeFormatter DATE_TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  private final transient List<Column<T>> cols;
  private final transient List<T> rows = new ArrayList<>();
  private transient Function<T, ?> rowKey = r -> r;
  private boolean restoring;

  /** 일괄 작업 바에 선택 변화를 알린 횟수입니다(테스트용). */
  private int selectionNotices;

  private final Model model;
  private final JTable table;
  private final JScrollPane scroll;
  private final JPanel content = new ContentPanel();
  private final JPanel emptyHolder = new JPanel(new BorderLayout());
  private final JLabel loading = new JLabel("불러오는 중…", SwingConstants.CENTER);
  private final BulkBar bulkBar = new BulkBar();
  private final transient List<BulkAction<T>> bulkActions = new ArrayList<>();

  private transient BiConsumer<Object, Boolean> sortListener;
  private transient Consumer<T> activateListener;
  private ProductSort sortKey;
  private boolean sortAsc;
  private String card = "table";
  private double barOffset = 1;
  private transient Animation barAnim;

  private record BulkAction<T>(String label, Consumer<List<T>> action) {}

  /**
   * 표를 만듭니다.
   *
   * @param cols 열 정의(1개 이상)
   */
  @SuppressWarnings("this-escape") // 생성 중 자식 배치와 리스너 등록만 합니다
  public DataTable(List<Column<T>> cols) {
    if (cols.isEmpty()) {
      throw new IllegalArgumentException("열이 하나 이상 있어야 합니다");
    }
    this.cols = List.copyOf(cols);
    this.model = new Model();
    this.table =
        new JTable(model) {
          private static final long serialVersionUID = 1L;

          // 뷰포트가 열 최소 폭의 합보다 좁으면 뷰포트에 맞추지 않고 가로로 스크롤합니다.
          @Override
          public boolean getScrollableTracksViewportWidth() {
            return getParent() instanceof JViewport vp && vp.getWidth() >= minTableWidth();
          }
        };
    this.scroll = new JScrollPane(table);
    setOpaque(false);
    setLayout(null);
    setupTable();
    emptyHolder.setOpaque(false);
    loading.setFont(Fonts.regular(13));
    content.setOpaque(false);
    content.add(scroll, "table");
    content.add(emptyHolder, "empty");
    content.add(loading, "loading");
    add(bulkBar);
    add(content);
    bulkBar.setVisible(false);
    // 바 뒤의 표가 바뀌면 유리를 다시 그립니다.
    scroll.getViewport().addChangeListener(e -> bulkBar.setDirty());
    model.addTableModelListener(e -> bulkBar.setDirty());
    recolor();
  }

  @Override
  public void updateUI() {
    super.updateUI();
    // 상위 생성자에서도 불리므로 필드가 아직 없을 수 있습니다.
    if (bulkBar != null) {
      recolor();
    }
  }

  /** 테마가 바뀌면 직접 정한 글자색을 다시 칠합니다. */
  private void recolor() {
    loading.setForeground(Theme.tokens().textMuted());
    bulkBar.recolor();
  }

  private void setupTable() {
    table.setRowHeight(ROW_HEIGHT);
    table.setShowVerticalLines(false);
    table.setShowHorizontalLines(true);
    table.setFillsViewportHeight(true);
    table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
    table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
    table.setFont(Fonts.regular(13));
    table.getTableHeader().setReorderingAllowed(false);
    table.getTableHeader().setFont(Fonts.semibold(12));
    table.getTableHeader().setDefaultRenderer(new HeaderRenderer());
    java.awt.FontMetrics hfm = table.getFontMetrics(Fonts.semibold(12));
    for (int i = 0; i < cols.size(); i++) {
      TableColumn tc = table.getColumnModel().getColumn(i);
      // 머리글(정렬 아이콘 포함)이 잘리지 않는 폭을 최소로 둡니다.
      int min = Math.max(MIN_COL_WIDTH, hfm.stringWidth(cols.get(i).header()) + 44);
      tc.setMinWidth(min);
      tc.setPreferredWidth(Math.max(min, Math.max(1, cols.get(i).widthPct()) * 10));
      tc.setCellRenderer(new CellRenderer(cols.get(i)));
    }
    scroll.setBorder(BorderFactory.createEmptyBorder());
    scroll.setOpaque(false);
    scroll.getViewport().setOpaque(false);
    table
        .getTableHeader()
        .addMouseListener(
            new MouseAdapter() {
              @Override
              public void mouseClicked(MouseEvent e) {
                int view = table.columnAtPoint(e.getPoint());
                if (view >= 0 && SwingUtilities.isLeftMouseButton(e)) {
                  requestSort(table.convertColumnIndexToModel(view));
                }
              }
            });
    table.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent e) {
            if (e.getClickCount() == 2 && table.rowAtPoint(e.getPoint()) >= 0) {
              activate(table.rowAtPoint(e.getPoint()));
            }
          }
        });
    table
        .getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "activateRow");
    table
        .getActionMap()
        .put(
            "activateRow",
            new AbstractAction() {
              private static final long serialVersionUID = 1L;

              @Override
              public void actionPerformed(java.awt.event.ActionEvent e) {
                activate(table.getSelectedRow());
              }
            });
    table
        .getSelectionModel()
        .addListSelectionListener(e -> {
          if (!e.getValueIsAdjusting() && !restoring) {
            selectionChanged();
          }
        });
  }

  /**
   * 행을 바꿉니다. 비어 있고 빈 상태 안내가 있으면 그것을 보여 줍니다. 새 목록에도 있는 행(키가 같은 행)은 선택을 유지하므로, 이벤트로 몇 초마다 새로 고쳐도 선택과
   * 일괄 작업 바가 사라지지 않습니다. 키는 {@link #setRowKey}로 정하고, 정하지 않으면 행 객체의 {@code equals}를 씁니다.
   */
  public void setRows(List<T> newRows) {
    Set<Object> keep = new HashSet<>();
    for (T r : selected()) {
      keep.add(rowKey.apply(r));
    }
    Object leadKey = null;
    int lead = table.getSelectionModel().getLeadSelectionIndex();
    if (lead >= 0 && lead < rows.size()) {
      leadKey = rowKey.apply(rows.get(table.convertRowIndexToModel(lead)));
    }
    ListSelectionModel sm = table.getSelectionModel();
    // JTable이 데이터 변경 때 선택을 지우므로, 지웠다 다시 고르는 동안에는 일괄 작업 바에 알리지 않고 끝에 한 번만 알립니다.
    restoring = true;
    try {
      rows.clear();
      rows.addAll(newRows);
      model.fireTableDataChanged();
      int leadRow = -1;
      for (int i = 0; i < rows.size(); i++) {
        Object k = rowKey.apply(rows.get(i));
        if (keep.contains(k)) {
          int view = table.convertRowIndexToView(i);
          sm.addSelectionInterval(view, view);
          if (k.equals(leadKey)) {
            leadRow = view;
          }
        }
      }
      if (leadRow >= 0) {
        sm.addSelectionInterval(leadRow, leadRow);
      }
    } finally {
      restoring = false;
    }
    selectionChanged();
    showCard(rows.isEmpty() && emptyHolder.getComponentCount() > 0 ? "empty" : "table");
  }

  /**
   * 새로 고침 사이에 같은 행을 알아보는 키를 정합니다. 보통 id입니다: {@code table.setRowKey(Product::id)}.
   *
   * @param key 행에서 키를 꺼내는 함수(null을 돌려주지 않음)
   */
  public void setRowKey(Function<T, ?> key) {
    this.rowKey = java.util.Objects.requireNonNull(key);
  }

  int selectionNotices() {
    return selectionNotices;
  }

  /** 가로 스크롤 없이 모든 열을 최소 폭으로 보일 수 있는 너비입니다. */
  int minTableWidth() {
    int sum = 0;
    for (int i = 0; i < table.getColumnModel().getColumnCount(); i++) {
      sum += table.getColumnModel().getColumn(i).getMinWidth();
    }
    return sum;
  }

  /** 지금 보이는 행들입니다. */
  public List<T> rows() {
    return List.copyOf(rows);
  }

  /** 선택한 행들입니다(위에서부터). */
  public List<T> selected() {
    List<T> out = new ArrayList<>();
    for (int i : table.getSelectedRows()) {
      out.add(rows.get(table.convertRowIndexToModel(i)));
    }
    return out;
  }

  /** 정렬 키가 있는 열 머리글을 누르면 (키, 오름차순 여부)를 받습니다. */
  public void onSortRequested(BiConsumer<Object, Boolean> l) {
    this.sortListener = l;
  }

  /** 행을 두 번 누르거나 Enter를 누르면 그 행을 받습니다. */
  public void onRowActivated(Consumer<T> l) {
    this.activateListener = l;
  }

  /** 행이 없을 때 보여 줄 안내를 정합니다. */
  public void setEmptyState(EmptyState empty) {
    emptyHolder.removeAll();
    emptyHolder.add(empty, BorderLayout.CENTER);
    if (rows.isEmpty() && !"loading".equals(card)) {
      showCard("empty");
    }
  }

  /** 불러오는 중 표시를 켜고 끕니다. 끄면 행 수에 맞는 화면으로 돌아갑니다. */
  public void setLoading(boolean on) {
    if (on) {
      showCard("loading");
    } else {
      showCard(rows.isEmpty() && emptyHolder.getComponentCount() > 0 ? "empty" : "table");
    }
  }

  /** 선택한 행에 적용할 일괄 작업 버튼을 더합니다. */
  public void addBulkAction(String label, Consumer<List<T>> action) {
    bulkActions.add(new BulkAction<>(label, action));
    bulkBar.rebuild();
  }

  /** 안쪽 JTable입니다(키보드 초점, 접근성 설정용). */
  public JTable table() {
    return table;
  }

  /** 지금 보이는 화면 이름입니다: table, empty, loading. */
  String visibleCard() {
    return card;
  }

  /** 열 머리글 클릭을 처리합니다. 정렬 키가 없는 열이면 아무것도 하지 않습니다. */
  void requestSort(int modelColumn) {
    ProductSort key = cols.get(modelColumn).sortKeyOrNull();
    if (key == null) {
      return;
    }
    sortAsc = key != sortKey || !sortAsc;
    sortKey = key;
    table.getTableHeader().repaint();
    if (sortListener != null) {
      sortListener.accept(key, sortAsc);
    }
  }

  private void activate(int viewRow) {
    if (viewRow >= 0 && activateListener != null) {
      activateListener.accept(rows.get(table.convertRowIndexToModel(viewRow)));
    }
  }

  private void showCard(String name) {
    card = name;
    ((CardLayout) content.getLayout()).show(content, name);
  }

  private void selectionChanged() {
    selectionNotices++;
    int n = table.getSelectedRowCount();
    bulkBar.setCount(n);
    boolean show = n > 0 && !bulkActions.isEmpty();
    double target = show ? 0 : 1;
    if (show) {
      bulkBar.setVisible(true);
    }
    // 바가 떠 있는 동안 맨 아래 행이 바에 가리지 않도록 스크롤 여백을 둡니다.
    int pad = show ? bulkBar.getPreferredSize().height + BAR_GAP : 0;
    scroll.setViewportBorder(pad == 0 ? null : BorderFactory.createEmptyBorder(0, 0, pad, 0));
    if (barAnim != null) {
      barAnim.cancel();
    }
    barAnim =
        Animator.animate(
            barOffset,
            target,
            SpringSpec.SNAPPY,
            v -> {
              barOffset = v;
              doLayout();
            },
            () -> bulkBar.setVisible(barOffset < 1));
  }

  @Override
  public void doLayout() {
    content.setBounds(0, 0, getWidth(), getHeight());
    var d = bulkBar.getPreferredSize();
    int hidden = d.height + BAR_GAP;
    int y = getHeight() - d.height - BAR_GAP + (int) Math.round(barOffset * hidden);
    bulkBar.setBounds((getWidth() - d.width) / 2, y, d.width, d.height);
  }

  @Override
  public boolean isOptimizedDrawingEnabled() {
    return false;
  }

  @Override
  public java.awt.Dimension getPreferredSize() {
    return content.getPreferredSize();
  }

  /** 선택한 행 배경: 표면색 위에 포인트 색을 12% 섞습니다. */
  private static Color selectionColor(Tokens t) {
    Color s = t.surface();
    Color a = t.accent();
    double k = 0.12;
    return new Color(
        (int) Math.round(s.getRed() + (a.getRed() - s.getRed()) * k),
        (int) Math.round(s.getGreen() + (a.getGreen() - s.getGreen()) * k),
        (int) Math.round(s.getBlue() + (a.getBlue() - s.getBlue()) * k));
  }

  private static String format(Object v) {
    if (v == null) {
      return "—";
    }
    if (v instanceof BigDecimal b) {
      // DB 값을 반올림하지 않고 그대로 보여 줍니다(공용 금액 규칙).
      return Formats.won(b);
    }
    if (v instanceof Double || v instanceof Float) {
      return String.format(Locale.KOREA, "%,.1f", ((Number) v).doubleValue());
    }
    if (v instanceof Number n) {
      return String.format(Locale.KOREA, "%,d", n.longValue());
    }
    if (v instanceof LocalDateTime t) {
      return DATE_TIME.format(t);
    }
    return v.toString();
  }

  private final class Model extends AbstractTableModel {
    private static final long serialVersionUID = 1L;

    @Override
    public int getRowCount() {
      return rows.size();
    }

    @Override
    public int getColumnCount() {
      return cols.size();
    }

    @Override
    public String getColumnName(int c) {
      return cols.get(c).header();
    }

    @Override
    public Object getValueAt(int r, int c) {
      return rows.get(r);
    }
  }

  private final class CellRenderer extends DefaultTableCellRenderer {
    private static final long serialVersionUID = 1L;
    private final transient Column<T> col;

    CellRenderer(Column<T> col) {
      this.col = col;
    }

    @Override
    @SuppressWarnings("unchecked") // 모델의 값은 언제나 행 객체(T)입니다
    public Component getTableCellRendererComponent(
        JTable t, Object value, boolean selected, boolean focus, int row, int column) {
      T rowObj = (T) value;
      Tokens tk = Theme.tokens();
      Color bg = selected ? selectionColor(tk) : tk.surface();
      if (col.rendererOrNull() != null) {
        JComponent child = col.rendererOrNull().apply(rowObj);
        JPanel p = new TooltipWrapper(child, flow(col.align()));
        p.setBackground(bg);
        return p;
      }
      super.getTableCellRendererComponent(
          t, format(col.value().apply(rowObj)), selected, false, row, column);
      setHorizontalAlignment(col.align().swing());
      setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
      setBackground(bg);
      setForeground(tk.text());
      setFont(col.align() == Align.RIGHT ? Fonts.numeric(13) : Fonts.regular(13));
      return this;
    }

    private int flow(Align a) {
      return switch (a) {
        case LEFT -> FlowLayout.LEADING;
        case CENTER -> FlowLayout.CENTER;
        case RIGHT -> FlowLayout.TRAILING;
      };
    }
  }

  /** 렌더러 컴포넌트를 감싸되, 툴팁과 읽기 이름은 안쪽 컴포넌트 것을 씁니다(표 칸의 배지·런웨이 막대 툴팁). */
  private static final class TooltipWrapper extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JComponent child;

    TooltipWrapper(JComponent child, int flowAlign) {
      super(new FlowLayout(flowAlign, 12, (ROW_HEIGHT - 22) / 2));
      this.child = child;
      add(child);
      getAccessibleContext().setAccessibleName(child.getAccessibleContext().getAccessibleName());
    }

    @Override
    public String getToolTipText(MouseEvent e) {
      doLayout();
      java.awt.Point p = SwingUtilities.convertPoint(this, e.getPoint(), child);
      MouseEvent inner =
          new MouseEvent(
              child,
              e.getID(),
              e.getWhen(),
              e.getModifiersEx(),
              p.x,
              p.y,
              e.getClickCount(),
              false);
      String own = child.getToolTipText(inner);
      return own != null ? own : child.getToolTipText();
    }
  }

  private final class HeaderRenderer extends JLabel implements TableCellRenderer {
    private static final long serialVersionUID = 1L;

    @Override
    public Component getTableCellRendererComponent(
        JTable t, Object value, boolean selected, boolean focus, int row, int column) {
      Tokens tk = Theme.tokens();
      Column<T> col = cols.get(t.convertColumnIndexToModel(column));
      setText(col.header());
      setFont(Fonts.semibold(12));
      setForeground(tk.textMuted());
      setHorizontalAlignment(col.align().swing());
      setHorizontalTextPosition(SwingConstants.LEADING);
      setBorder(
          BorderFactory.createCompoundBorder(
              BorderFactory.createMatteBorder(0, 0, 1, 0, tk.border()),
              BorderFactory.createEmptyBorder(10, 12, 10, 12)));
      boolean active = col.sortKeyOrNull() != null && col.sortKeyOrNull() == sortKey;
      setIcon(
          active ? Icons.get(sortAsc ? "chevron-up" : "chevron-down", 14, tk.textMuted()) : null);
      setCursor(
          col.sortKeyOrNull() == null
              ? Cursor.getDefaultCursor()
              : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      return this;
    }
  }

  /**
   * 표 콘텐츠 패널입니다. 카드 안에 있으면 작은 반경으로 표 머리글·행이 모서리를 넘지 않게 클립하고, 카드 밖에서 단독으로 쓰이면 카드와 같은 배경·테두리·큰 반경을
   * 그립니다.
   */
  private final class ContentPanel extends JPanel {
    private static final long serialVersionUID = 1L;

    ContentPanel() {
      super(new CardLayout());
      setOpaque(false);
    }

    private boolean inCard() {
      return SwingUtilities.getAncestorOfClass(Card.class, DataTable.this) != null;
    }

    @Override
    protected void paintComponent(Graphics g0) {
      if (inCard() || getWidth() <= 1 || getHeight() <= 1) {
        return;
      }
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Tokens t = Theme.tokens();
        double arc = t.radiusLg() * 2.0;
        g.setColor(t.surface());
        g.fill(
            new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1.0, getHeight() - 1.0, arc, arc));
      } finally {
        g.dispose();
      }
    }

    @Override
    protected void paintChildren(Graphics g0) {
      int w = getWidth();
      int h = getHeight();
      if (w <= 0 || h <= 0) {
        return;
      }
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Tokens t = Theme.tokens();
        boolean card = inCard();
        double arc = (card ? t.radiusSm() : t.radiusLg()) * 2.0;
        double inset = card ? 0.0 : 1.0;
        g.clip(
            new RoundRectangle2D.Double(
                inset,
                inset,
                Math.max(0.0, w - inset * 2.0),
                Math.max(0.0, h - inset * 2.0),
                arc,
                arc));
        super.paintChildren(g);
      } finally {
        g.dispose();
      }
    }

    @Override
    public void paint(Graphics g0) {
      super.paint(g0);
      if (inCard() || getWidth() <= 1 || getHeight() <= 1) {
        return;
      }
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Tokens t = Theme.tokens();
        double arc = t.radiusLg() * 2.0;
        g.setColor(t.border());
        g.draw(
            new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1.0, getHeight() - 1.0, arc, arc));
      } finally {
        g.dispose();
      }
    }
  }

  /** 선택 개수와 일괄 작업 버튼이 있는 유리 바입니다. */
  private final class BulkBar extends GlassSurface {
    private static final long serialVersionUID = 1L;
    private final JLabel count = new JLabel();

    BulkBar() {
      super(
          (g, area) -> {
            Graphics2D cg =
                (Graphics2D)
                    g.create(
                        content.getX(), content.getY(), content.getWidth(), content.getHeight());
            try {
              content.paint(cg);
            } finally {
              cg.dispose();
            }
          },
          GlassStyle.PILL,
          16);
      setLayout(new FlowLayout(FlowLayout.CENTER, 8, 6));
      count.setFont(Fonts.semibold(13));
    }

    void recolor() {
      count.setForeground(Theme.tokens().text());
    }

    void setCount(int n) {
      count.setText(n + "개 선택");
      setDirty();
    }

    void rebuild() {
      removeAll();
      recolor();
      add(count);
      for (BulkAction<T> a : bulkActions) {
        Button b = new Button(a.label(), ButtonKind.GHOST);
        b.addActionListener(e -> a.action().accept(selected()));
        add(b);
      }
      Button clear = new Button("선택 해제", ButtonKind.GHOST);
      clear.addActionListener(e -> table.clearSelection());
      add(clear);
      DataTable.this.doLayout();
    }
  }
}
