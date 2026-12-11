package market.ui.pages.settings;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JColorChooser;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import market.app.Preferences;
import market.ui.components.Button;
import market.ui.components.ButtonKind;
import market.ui.components.Card;
import market.ui.components.SegmentedControl;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.ui.theme.Theme;

/** 설정 화면입니다. 테마와 포인트 색은 고르면 바로 적용되고 {@code java.util.prefs}에 저장됩니다. */
public final class SettingsPage implements Page {
  private static final Preferences.ThemeMode[] MODES = {
    Preferences.ThemeMode.LIGHT, Preferences.ThemeMode.DARK, Preferences.ThemeMode.SYSTEM
  };
  private static final int[] PRESETS = {
    Preferences.DEFAULT_SEED_COLOR, 0x4F46E5, 0x0F9D8A, 0x10B981, 0xD97706, 0xDB2777
  };
  private static final String[] PRESET_NAMES = {"파랑", "인디고", "청록", "초록", "주황", "분홍"};
  private static final int GAP = 20;

  private final Preferences prefs;
  private final JPanel view = new JPanel();
  private final SegmentedControl mode = new SegmentedControl("라이트", "다크", "시스템");
  private final JCheckBox reduceGlass = new JCheckBox("유리 효과 줄이기");
  private final JCheckBox reduceMotion = new JCheckBox("모션 줄이기");
  private final List<Swatch> swatches = new ArrayList<>();
  private Runnable themeSubscription;

  /**
   * 설정 화면을 만듭니다.
   *
   * @param prefs 사용자 설정
   */
  public SettingsPage(Preferences prefs) {
    this.prefs = prefs;
    view.setOpaque(false);
    view.setLayout(new BoxLayout(view, BoxLayout.Y_AXIS));
    addCard(appearanceCard());
    addCard(effectsCard());
    sync();
    mode.onChange(i -> chooseMode(MODES[i]));
    reduceGlass.addActionListener(e -> {
      prefs.setReduceTransparency(reduceGlass.isSelected());
      UiSettings.applyEffects(prefs);
      view.repaint();
    });
    reduceMotion.addActionListener(e -> {
      prefs.setReduceMotion(reduceMotion.isSelected());
      UiSettings.applyEffects(prefs);
    });
  }

  private void addCard(Card card) {
    card.setAlignmentX(JComponent.LEFT_ALIGNMENT);
    view.add(card);
    view.add(Box.createVerticalStrut(GAP));
  }

  private Card appearanceCard() {
    Card card = new Card("화면");
    JPanel body = column();
    row(body, "테마", mode);
    JPanel colors = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
    colors.setOpaque(false);
    for (int i = 0; i < PRESETS.length; i++) {
      Swatch s = new Swatch(PRESETS[i], PRESET_NAMES[i]);
      s.addActionListener(e -> chooseColor(s.rgb));
      swatches.add(s);
      colors.add(s);
    }
    JButton custom = new Button("직접 선택", "palette", ButtonKind.SECONDARY);
    custom.addActionListener(e -> pickCustom());
    colors.add(custom);
    row(body, "포인트 색", colors);
    card.add(body, BorderLayout.CENTER);
    return card;
  }

  private Card effectsCard() {
    Card card = new Card("접근성");
    JPanel body = column();
    for (JCheckBox box : new JCheckBox[] {reduceGlass, reduceMotion}) {
      box.setOpaque(false);
      box.setAlignmentX(JComponent.LEFT_ALIGNMENT);
      body.add(box);
      body.add(Box.createVerticalStrut(6));
    }
    card.add(body, BorderLayout.CENTER);
    return card;
  }

  private static JPanel column() {
    JPanel p = new JPanel();
    p.setOpaque(false);
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    return p;
  }

  private static void row(JPanel body, String label, JComponent control) {
    JPanel line = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 6));
    line.setOpaque(false);
    line.setAlignmentX(JComponent.LEFT_ALIGNMENT);
    JLabel name = new JLabel(label);
    name.setPreferredSize(new Dimension(110, name.getPreferredSize().height));
    name.setLabelFor(control);
    line.add(name);
    line.add(control);
    body.add(line);
  }

  /** 테마 모드를 저장하고 바로 적용합니다. */
  void chooseMode(Preferences.ThemeMode m) {
    prefs.setThemeMode(m);
    UiSettings.apply(prefs);
    sync();
  }

  /** 포인트 색을 저장하고 바로 적용합니다. */
  void chooseColor(int rgb) {
    prefs.setSeedColor(rgb);
    UiSettings.apply(prefs);
    sync();
  }

  private void pickCustom() {
    if (GraphicsEnvironment.isHeadless()) {
      return;
    }
    Color picked = JColorChooser.showDialog(view, "포인트 색 고르기", new Color(prefs.seedColor()));
    if (picked != null) {
      chooseColor(picked.getRGB());
    }
  }

  /** 저장된 설정을 조작 요소에 반영합니다(팔레트에서 테마를 바꾼 경우 등). */
  private void sync() {
    for (int i = 0; i < MODES.length; i++) {
      if (MODES[i] == prefs.themeMode() && mode.selectedIndex() != i) {
        mode.setSelectedIndex(i);
      }
    }
    reduceGlass.setSelected(prefs.reduceTransparency());
    reduceMotion.setSelected(prefs.reduceMotion());
    for (Swatch s : swatches) {
      s.setSelected(s.rgb == prefs.seedColor());
    }
    view.repaint();
  }

  /** 테마 모드 선택 컨트롤입니다(테스트용). */
  SegmentedControl modeControl() {
    return mode;
  }

  /** 유리 효과 줄이기 체크 상자입니다(테스트용). */
  JCheckBox reduceGlass() {
    return reduceGlass;
  }

  /** 모션 줄이기 체크 상자입니다(테스트용). */
  JCheckBox reduceMotion() {
    return reduceMotion;
  }

  @Override
  public String id() {
    return "settings";
  }

  @Override
  public String title() {
    return "설정";
  }

  @Override
  public String icon() {
    return "settings";
  }

  @Override
  public NavGroup group() {
    return NavGroup.SYSTEM;
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void onShow() {
    onHide();
    themeSubscription = Theme.addListener(this::sync);
    sync();
  }

  @Override
  public void onHide() {
    if (themeSubscription != null) {
      themeSubscription.run();
      themeSubscription = null;
    }
  }

  /** 포인트 색 동그라미 버튼입니다. 고른 색에는 테두리를 둘러 줍니다. */
  private static final class Swatch extends JButton {
    private static final long serialVersionUID = 1L;
    private static final int SIZE = 28;
    private final int rgb;

    Swatch(int rgb, String name) {
      this.rgb = rgb;
      setPreferredSize(new Dimension(SIZE, SIZE));
      setToolTipText(name);
      getAccessibleContext().setAccessibleName("포인트 색 " + name);
      setContentAreaFilled(false);
      setBorderPainted(false);
      setFocusPainted(false);
      setBorder(BorderFactory.createEmptyBorder());
    }

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(rgb));
        g.fillOval(4, 4, SIZE - 8, SIZE - 8);
        if (isSelected() || isFocusOwner()) {
          g.setColor(Theme.tokens().text());
          g.drawOval(1, 1, SIZE - 3, SIZE - 3);
        }
      } finally {
        g.dispose();
      }
    }
  }
}
