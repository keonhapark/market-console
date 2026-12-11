package market.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class NavigatorTest {

  /** 받은 인자와 그때 onShow가 몇 번 불렸는지 기록하는 화면입니다. */
  private static final class ArgPage extends FakePage {
    final List<String> events = new ArrayList<>();

    ArgPage(String id) {
      super(id, NavGroup.OPERATIONS);
    }

    @Override
    public void onArgument(Object arg) {
      events.add("arg:" + arg);
    }

    @Override
    public void onShow() {
      super.onShow();
      events.add("show");
    }
  }

  @Test
  void navigatePassesArgumentBeforeShow() throws Exception {
    AtomicReference<AppShell> shell = new AtomicReference<>();
    ArgPage orders = new ArgPage("orders");
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      r.register(new FakePage("products", NavGroup.OPERATIONS));
      r.register(orders);
      shell.set(new AppShell(null, r));
      shell.get().navigate("products");

      Navigator.navigate("orders", "상품 7");
      assertSame(orders, shell.get().currentPage());
      assertEquals(List.of("arg:상품 7", "show"), orders.events);

      // 이미 보이는 화면이면 인자만 전달하고 onShow는 다시 부르지 않습니다.
      Navigator.navigate("orders", "상품 8");
      assertEquals(List.of("arg:상품 7", "show", "arg:상품 8"), orders.events);

      // 인자 없이 이동하면 onArgument를 부르지 않습니다.
      Navigator.navigate("products");
      Navigator.navigate("orders");
      assertEquals(List.of("arg:상품 7", "show", "arg:상품 8", "show"), orders.events);
      assertThrows(IllegalArgumentException.class, () -> Navigator.navigate("없음", 1));
    });
  }

  @Test
  void offEdtCallRunsOnEdt() throws Exception {
    AtomicReference<AppShell> shell = new AtomicReference<>();
    CountDownLatch shownOnEdt = new CountDownLatch(1);
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      r.register(new FakePage("a", NavGroup.OPERATIONS));
      r.register(
          new FakePage("b", NavGroup.OPERATIONS) {
            @Override
            public void onShow() {
              super.onShow();
              if (SwingUtilities.isEventDispatchThread()) {
                shownOnEdt.countDown();
              }
            }
          });
      shell.set(new AppShell(null, r));
      shell.get().navigate("a");
    });
    Navigator.navigate("b");
    assertEquals(true, shownOnEdt.await(3, TimeUnit.SECONDS));
    SwingUtilities.invokeAndWait(() -> assertEquals("b", shell.get().currentPage().id()));
  }
}
