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
      assertTrue(empty.isVisible());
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
}
