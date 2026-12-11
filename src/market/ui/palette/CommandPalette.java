package market.ui.palette;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import market.error.AppException;
import market.ui.components.Ui;
import market.ui.shell.CommandHook;
import market.ui.theme.Fonts;
import market.ui.theme.Icons;
import market.ui.theme.Theme;
import market.ui.theme.Tokens;

/**
 * 명령 팔레트 화면입니다(C3). 셸이 유리 패널에 담아 띄우고, 열 때마다 새로 만듭니다. 명령 결과는 입력 즉시 보여 주고, 상품·고객·주문은 입력이 150ms 멈춘 뒤
 * 백그라운드에서 조회합니다. 조회가 실패해도 명령 결과는 그대로 남고 아래에 이유를 보여 줍니다.
 */
public final class CommandPalette extends JPanel {
  private static final long serialVersionUID = 1L;
  private static final int DEBOUNCE_MS = 150;
  private static final int HEIGHT = 440;
  private static final String HINT = "↑↓ 이동 · Enter 실행 · Esc 닫기";

  /** 백그라운드 조회 결과. 실패하면 items는 null이고 error에 이유가 담깁니다. */
  private record Lookup(List<PaletteItem> items, String error) {}

  private final transient PaletteSearch search;
  private final transient Consumer<PaletteItem> openData;
  private final JTextField field = new JTextField();
  private final DefaultListModel<PaletteItem> model = new DefaultListModel<>();
  private final JList<PaletteItem> list = new JList<>(model);
  private final JLabel footer = new JLabel(HINT);
  private final Timer debounce;
  private String status;
  private int generation;

  /**
   * 팔레트를 만듭니다.
   *
   * @param search 검색 로직
   * @param openData 상품·고객·주문 결과를 골랐을 때의 동작(EDT). 명령은 팔레트가 직접 실행합니다
   */
  @SuppressWarnings("this-escape") // 생성 중 자식 배치와 리스너 등록만 합니다
  public CommandPalette(PaletteSearch search, Consumer<PaletteItem> openData) {
    super(new BorderLayout(0, 8));
    this.search = search;
    this.openData = openData;
    debounce = new Timer(DEBOUNCE_MS, e -> lookup());
    debounce.setRepeats(false);
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));

    field.putClientProperty("JTextField.placeholderText", "명령, 상품, 고객, #주문번호 검색");
    field.putClientProperty("JTextField.leadingIcon", Icons.get("search", 16));
    field.putClientProperty("JComponent.minimumHeight", 38);
    field.setFont(Fonts.regular(15));
    field.getAccessibleContext().setAccessibleName("명령 팔레트 검색");

    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    list.setCellRenderer(new Row());
    list.setOpaque(false);
    list.setFocusable(false);
    list.addMouseMotionListener(
        new MouseMotionAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            int i = list.locationToIndex(e.getPoint());
            if (i >= 0) {
              list.setSelectedIndex(i);
            }
          }
        });
    list.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent e) {
            int i = list.locationToIndex(e.getPoint());
            if (i >= 0 && list.getCellBounds(i, i).contains(e.getPoint())) {
              list.setSelectedIndex(i);
              run();
            }
          }
        });

    JScrollPane scroll = new JScrollPane(list);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    scroll.setOpaque(false);
    scroll.getViewport().setOpaque(false);
    scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

    footer.setFont(Fonts.regular(12));
    footer.setForeground(Theme.tokens().textMuted());

    add(field, BorderLayout.NORTH);
    add(scroll, BorderLayout.CENTER);
    add(footer, BorderLayout.SOUTH);

    bind(KeyEvent.VK_DOWN, () -> move(1));
    bind(KeyEvent.VK_UP, () -> move(-1));
    bind(KeyEvent.VK_ENTER, this::run);
    bind(KeyEvent.VK_ESCAPE, () -> CommandHook.closeFrom(this));
    field
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                changed();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                changed();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {
                changed();
              }
            });
    show(search.commands(""), true);
  }

  private void bind(int key, Runnable r) {
    String name = "market.palette." + key;
    field.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), name);
    field
        .getActionMap()
        .put(
            name,
            new AbstractAction() {
              private static final long serialVersionUID = 1L;

              @Override
              public void actionPerformed(ActionEvent e) {
                r.run();
              }
            });
  }

  /** 입력이 바뀌면 명령은 바로 보여 주고 데이터 조회는 잠시 뒤에 시작합니다. 진행 중인 이전 조회 결과는 버립니다. */
  private void changed() {
    generation++;
    setStatus(null);
    show(search.commands(field.getText()), true);
    debounce.restart();
  }

  private void lookup() {
    int mine = generation;
    String query = field.getText();
    Ui.async(
        () -> {
          try {
            return new Lookup(search.search(query), null);
          } catch (AppException e) {
            // DB 장애는 팔레트 안에 표시합니다. 입력할 때마다 토스트가 쌓이지 않게 여기서 받습니다.
            return new Lookup(null, e.getMessage());
          }
        },
        r -> {
          if (mine != generation) {
            return;
          }
          if (r.error() == null) {
            show(r.items(), false);
          } else {
            setStatus(r.error());
          }
        });
  }

  /** 목록을 바꿉니다. reset이 아니면 사용자가 고른 항목을 유지합니다. */
  private void show(List<PaletteItem> items, boolean reset) {
    PaletteItem chosen = reset ? null : list.getSelectedValue();
    model.clear();
    items.forEach(model::addElement);
    int index = chosen == null ? 0 : Math.max(0, items.indexOf(chosen));
    if (!items.isEmpty()) {
      list.setSelectedIndex(index);
      list.ensureIndexIsVisible(index);
    }
  }

  private void setStatus(String message) {
    status = message;
    footer.setText(message == null ? HINT : message);
    footer.setForeground(message == null ? Theme.tokens().textMuted() : Theme.tokens().danger());
  }

  private void move(int delta) {
    if (model.isEmpty()) {
      return;
    }
    int next = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + delta));
    list.setSelectedIndex(next);
    list.ensureIndexIsVisible(next);
  }

  /** 고른 항목을 실행합니다. 팔레트를 먼저 닫아 이동한 화면에 초점이 가게 합니다. */
  private void run() {
    PaletteItem item = list.getSelectedValue();
    if (item == null) {
      return;
    }
    debounce.stop();
    CommandHook.closeFrom(this);
    if (item instanceof PaletteItem.CommandHit hit) {
      hit.command().action().run();
    } else {
      openData.accept(item);
    }
  }

  @Override
  public boolean requestFocusInWindow() {
    return field.requestFocusInWindow();
  }

  @Override
  public void removeNotify() {
    debounce.stop();
    generation++;
    super.removeNotify();
  }

  @Override
  public Dimension getPreferredSize() {
    // 셸은 열 때의 선호 높이로 패널을 잡으므로 결과 수와 상관없이 고정합니다.
    return new Dimension(super.getPreferredSize().width, HEIGHT);
  }

  /** 검색칸입니다(테스트용). */
  JTextField field() {
    return field;
  }

  /** 지금 보이는 결과입니다(테스트용). */
  List<PaletteItem> items() {
    return java.util.Collections.list(model.elements());
  }

  /** 고른 위치입니다(테스트용). */
  int selectedIndex() {
    return list.getSelectedIndex();
  }

  /** 조회 오류 문구입니다. 없으면 null입니다(테스트용). */
  String status() {
    return status;
  }

  /** 렌더러용 패널입니다. 창에 붙지 않은 상태(스냅샷 렌더링)에서도 자식이 배치되도록 크기가 정해질 때 바로 배치합니다. */
  private static final class Cell extends JPanel {
    private static final long serialVersionUID = 1L;

    Cell() {
      super(new BorderLayout());
    }

    @Override
    public void validate() {
      doLayout();
      for (Component c : getComponents()) {
        c.validate();
      }
    }
  }

  /** 결과 한 줄. 그룹이 바뀌는 첫 줄 위에는 그룹 제목을 그리고, 고른 줄 오른쪽에는 실행 키를 보여 줍니다. */
  private final class Row implements ListCellRenderer<PaletteItem> {
    @Override
    public Component getListCellRendererComponent(
        JList<? extends PaletteItem> l,
        PaletteItem item,
        int index,
        boolean selected,
        boolean focus) {
      Tokens t = Theme.tokens();
      JPanel cell = new Cell();
      cell.setOpaque(false);
      if (index == 0 || model.get(index - 1).group() != item.group()) {
        JLabel group = new JLabel(item.group().label());
        group.setFont(Fonts.semibold(11));
        group.setForeground(t.textMuted());
        group.setBorder(BorderFactory.createEmptyBorder(8, 10, 4, 10));
        cell.add(group, BorderLayout.NORTH);
      }
      JPanel row = new Cell();
      row.setLayout(new BorderLayout(10, 0));
      row.setOpaque(selected);
      row.setBackground(t.accentSoft());
      row.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
      JLabel title = new JLabel(item.title(), Icons.get(iconOf(item), 16), JLabel.LEADING);
      title.setIconTextGap(10);
      title.setForeground(t.text());
      row.add(title, BorderLayout.CENTER);
      String detail = item.detail();
      JLabel right = new JLabel(selected ? (detail + "   Enter").strip() : detail);
      right.setFont(Fonts.regular(12));
      right.setForeground(t.textMuted());
      row.add(right, BorderLayout.EAST);
      cell.add(row, BorderLayout.CENTER);
      return cell;
    }

    private String iconOf(PaletteItem item) {
      return switch (item.group()) {
        case COMMAND -> ((PaletteItem.CommandHit) item).command().icon();
        case PRODUCT -> "package";
        case CUSTOMER -> "user";
        case ORDER -> "receipt";
      };
    }
  }
}
