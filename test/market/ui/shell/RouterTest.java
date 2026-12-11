package market.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class RouterTest {

  @Test
  void navigateShowsPageAndCallsOnShow() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      FakePage a = new FakePage("a", NavGroup.OPERATIONS);
      FakePage b = new FakePage("b", NavGroup.INSIGHTS);
      r.register(a);
      r.register(b);
      Router router = new Router(r);
      List<String> seen = new ArrayList<>();
      router.addListener(p -> seen.add(p.id()));

      router.navigate("a");
      assertSame(a, router.current());
      assertTrue(SwingUtilities.isDescendingFrom(a.view, router.view()));
      assertEquals(1, a.shown);

      router.navigate("b");
      assertSame(b, router.current());
      assertTrue(SwingUtilities.isDescendingFrom(b.view, router.view()));
      assertTrue(!SwingUtilities.isDescendingFrom(a.view, router.view()));
      assertEquals(1, a.hidden);
      assertEquals(1, b.shown);

      router.navigate("b"); // 같은 화면이면 다시 부르지 않습니다
      assertEquals(1, b.shown);
      assertEquals(List.of("a", "b"), seen);
      assertThrows(IllegalArgumentException.class, () -> router.navigate("없음"));
    });
  }

  @Test
  void registryRejectsDuplicateAndOrdersByGroup() {
    PageRegistry r = new PageRegistry();
    r.register(new FakePage("settings", NavGroup.SYSTEM));
    r.register(new FakePage("dashboard", NavGroup.OPERATIONS));
    r.register(new FakePage("forecast", NavGroup.INSIGHTS));
    r.register(new FakePage("orders", NavGroup.OPERATIONS));
    assertThrows(
        IllegalArgumentException.class,
        () -> r.register(new FakePage("orders", NavGroup.OPERATIONS)));
    assertEquals(
        List.of("dashboard", "orders", "forecast", "settings"),
        r.ordered().stream().map(Page::id).toList());
    assertEquals("orders", r.find("orders").orElseThrow().id());
    assertTrue(r.find("없음").isEmpty());
  }
}
