package market.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import market.domain.ProductSort;
import market.ui.theme.Theme;
import market.ui.theme.ThemeMode;
import org.junit.jupiter.api.Test;

class DataTableTest {

  private record Item(int id, String name, BigDecimal price) {}

  private static DataTable<Item> table() {
    return new DataTable<>(
        List.of(
            Column.<Item>number("ID", Item::id, 10),
            Column.<Item>text("이름", Item::name, 60).sortable(ProductSort.NAME),
            Column.<Item>number("가격", Item::price, 30).sortable(ProductSort.PRICE)));
  }

  @Test
  void sortHeaderCallsBack() throws Exception {
    List<Object> calls = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> {
      DataTable<Item> t = table();
      t.onSortRequested((key, asc) -> calls.add(key + ":" + asc));
      t.requestSort(2);
      t.requestSort(2);
      t.requestSort(0); // 정렬 키 없는 열은 무시합니다
      t.requestSort(1); // 다른 열은 오름차순부터 시작합니다
    });
    assertEquals(List.of("PRICE:true", "PRICE:false", "NAME:true"), calls);
  }

  @Test
  void emptyShowsEmptyState() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      DataTable<Item> t = table();
      EmptyState empty = new EmptyState("package", "상품이 없습니다", "새 상품을 추가해 보세요");
      t.setEmptyState(empty);
      t.setRows(List.of());
      assertEquals("empty", t.visibleCard());
      t.setRows(List.of(new Item(1, "사과", new BigDecimal("1200.00"))));
      assertEquals("table", t.visibleCard());
      t.setLoading(true);
      assertEquals("loading", t.visibleCard());
      t.setLoading(false);
      assertEquals("table", t.visibleCard());
    });
  }

  @Test
  void selectedReturnsRowsAndFormatsMoney() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      DataTable<Item> t = table();
      Item a = new Item(1, "사과", new BigDecimal("12000.00"));
      Item b = new Item(2, "배", new BigDecimal("3500.00"));
      t.setRows(List.of(a, b));
      t.table().setRowSelectionInterval(1, 1);
      assertEquals(List.of(b), t.selected());
      var c =
          (javax.swing.JLabel)
              t.table()
                  .getCellRenderer(0, 2)
                  .getTableCellRendererComponent(t.table(), a, false, false, 0, 2);
      assertEquals("₩12,000", c.getText());
    });
  }

  private static String cellText(DataTable<Item> t, int row, int col) {
    Object v = t.table().getValueAt(row, col);
    var c =
        (javax.swing.JLabel)
            t.table()
                .getCellRenderer(row, col)
                .getTableCellRendererComponent(t.table(), v, false, false, row, col);
    return c.getText();
  }

  @Test
  void moneyShownAsStoredWithoutRounding() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      DataTable<Item> t = table();
      t.setRows(
          List.of(
              new Item(1, "반 원", new BigDecimal("12000.50")),
              new Item(2, "음수", new BigDecimal("-1500.25")),
              new Item(3, "정수", new BigDecimal("12000.00"))));
      assertEquals("₩12,000.50", cellText(t, 0, 2));
      assertEquals("-₩1,500.25", cellText(t, 1, 2));
      assertEquals("₩12,000", cellText(t, 2, 2));
    });
  }

  @Test
  void refreshKeepsSelectionByKey() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      DataTable<Item> t = table();
      t.setRowKey(Item::id);
      t.addBulkAction("입고 예정", sel -> {});
      t.setRows(
          List.of(
              new Item(1, "사과", new BigDecimal("1000")),
              new Item(2, "배", new BigDecimal("2000")),
              new Item(3, "감", new BigDecimal("3000"))));
      t.table().setRowSelectionInterval(0, 0);
      t.table().addRowSelectionInterval(2, 2);
      int before = t.selectionNotices();
      // 값이 바뀐 새 객체, 순서도 바뀜, 2번은 사라지고 4번이 생김
      t.setRows(
          List.of(
              new Item(3, "감", new BigDecimal("3100")),
              new Item(4, "귤", new BigDecimal("500")),
              new Item(1, "사과", new BigDecimal("900"))));
      assertEquals(List.of(3, 1), t.selected().stream().map(Item::id).toList());
      // 일괄 작업 바에는 중간의 0개 상태 없이 최종 상태만 한 번 알립니다.
      assertEquals(before + 1, t.selectionNotices());
    });
  }

  @Test
  void narrowViewportScrollsHorizontally() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      DataTable<Item> t = table();
      t.setRows(List.of(new Item(1, "사과", new BigDecimal("1000"))));
      javax.swing.JViewport vp = (javax.swing.JViewport) t.table().getParent();
      vp.setSize(t.minTableWidth() - 10, 200);
      assertTrue(!t.table().getScrollableTracksViewportWidth(), "좁으면 가로 스크롤");
      vp.setSize(t.minTableWidth() + 200, 200);
      assertTrue(t.table().getScrollableTracksViewportWidth(), "넓으면 뷰포트에 맞춤");
    });
  }

  @Test
  void standaloneTableClipsCornersOutsideRoundedRadius() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
      DataTable<Item> t = table();
      t.setRows(List.of(new Item(1, "사과", new BigDecimal("1000"))));
      t.table().setRowSelectionInterval(0, 0);
      t.setSize(400, 200);
      t.doLayout();
      t.table().getTableHeader().setSize(400, 36);
      t.table().setSize(400, 164);

      BufferedImage img = new BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = img.createGraphics();
      t.paint(g);
      g.dispose();

      // 둥근 모서리(반경 radiusLg=14px) 바깥 (0, 0), (399, 0), (0, 199), (399, 199)은 투명해야 합니다.
      assertEquals(0, (img.getRGB(0, 0) >>> 24) & 0xFF, "좌상단 모서리 클립");
      assertEquals(0, (img.getRGB(399, 0) >>> 24) & 0xFF, "우상단 모서리 클립");
      assertEquals(0, (img.getRGB(0, 199) >>> 24) & 0xFF, "좌하단 모서리 클립");
      assertEquals(0, (img.getRGB(399, 199) >>> 24) & 0xFF, "우하단 모서리 클립");
      // 내부 중앙은 표면색으로 불투명하게 그려집니다.
      assertEquals(255, (img.getRGB(200, 100) >>> 24) & 0xFF);
    });
  }

  @Test
  void tableInsideCardClipsHeaderWithoutOuterBorder() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
      Card card = new Card();
      DataTable<Item> t = table();
      t.setRows(List.of(new Item(1, "사과", new BigDecimal("1000"))));
      card.add(t, BorderLayout.CENTER);
      card.setSize(440, 240);
      card.doLayout();
      t.doLayout();

      BufferedImage img = new BufferedImage(440, 240, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = img.createGraphics();
      card.paint(g);
      g.dispose();

      // 카드 바깥 모서리는 투명하고, 카드 내부 안쪽(20, 20)의 표 좌상단 (20, 20)은 카드 표면색이어야 합니다.
      assertEquals(0, (img.getRGB(0, 0) >>> 24) & 0xFF);
      assertEquals(Theme.tokens().surface().getRGB(), img.getRGB(20, 20));
      assertEquals(Color.WHITE.getRGB(), Theme.tokens().surface().getRGB());
    });
  }
}
