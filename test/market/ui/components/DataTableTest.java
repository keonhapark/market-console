package market.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import market.domain.ProductSort;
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
}
