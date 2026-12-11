package market.ui.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.JComponent;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import market.error.DataAccessException;
import market.service.CustomerService;
import market.service.OrderService;
import market.service.ProductService;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.ui.shell.PageRegistry;
import org.junit.jupiter.api.Test;

/** 명령 팔레트 화면 테스트. 키 입력은 입력칸에 실제로 묶인 동작을 불러 확인합니다. */
class CommandPaletteTest {
  private final List<String> ran = new ArrayList<>();

  private CommandRegistry registry() {
    CommandRegistry r = new CommandRegistry();
    for (String id : new String[] {"first", "second", "third", "fourth"}) {
      r.add(new Command(id, "명령 " + id, "", "zap", () -> ran.add(id)));
    }
    return r;
  }

  /** 모든 호출이 DB 연결 실패를 던지는 가짜 서비스입니다. */
  private static <T> T down(Class<T> type) {
    return type.cast(
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (p, m, a) -> {
              throw new DataAccessException("데이터베이스에 연결할 수 없습니다.", null);
            }));
  }

  private CommandPalette palette() {
    PaletteSearch search =
        new PaletteSearch(
            registry(),
            down(ProductService.class),
            down(CustomerService.class),
            down(OrderService.class));
    return new CommandPalette(search, item -> ran.add("data:" + item.title()));
  }

  private static void press(JTextField field, int key) {
    Object binding = field.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(key, 0));
    assertNotNull(binding, "키가 묶여 있지 않습니다: " + key);
    field.getActionMap().get(binding).actionPerformed(new ActionEvent(field, 0, ""));
  }

  private static void edt(Runnable r) throws InterruptedException, InvocationTargetException {
    SwingUtilities.invokeAndWait(r);
  }

  private static void await(BooleanSupplier condition) throws Exception {
    long deadline = System.nanoTime() + 5_000_000_000L;
    while (System.nanoTime() < deadline) {
      AtomicReference<Boolean> ok = new AtomicReference<>();
      edt(() -> ok.set(condition.getAsBoolean()));
      if (ok.get()) {
        return;
      }
      Thread.sleep(20);
    }
    fail("조건이 5초 안에 참이 되지 않았습니다");
  }

  @Test
  void keyboardNavigation() throws Exception {
    edt(() -> {
      CommandPalette p = palette();
      press(p.field(), KeyEvent.VK_DOWN);
      press(p.field(), KeyEvent.VK_DOWN);
      press(p.field(), KeyEvent.VK_ENTER);
    });
    assertEquals(List.of("third"), ran);
  }

  @Test
  void escCloses() throws Exception {
    edt(() -> {
      PageRegistry pages = new PageRegistry();
      pages.register(new BlankPage());
      AppShell shell = new AppShell(null, pages);
      AtomicReference<CommandPalette> made = new AtomicReference<>();
      shell.setCommandPalette(() -> {
        made.set(palette());
        return made.get();
      });
      shell.openCommandPalette();
      // 팔레트 → 유리 패널 → 무대 순으로 붙어 있습니다.
      assertNotNull(made.get().getParent().getParent());
      press(made.get().field(), KeyEvent.VK_ESCAPE);
      assertNull(made.get().getParent().getParent());
    });
  }

  @Test
  void selectionStopsAtBothEnds() throws Exception {
    edt(() -> {
      CommandPalette p = palette();
      press(p.field(), KeyEvent.VK_UP);
      assertEquals(0, p.selectedIndex());
      for (int i = 0; i < 10; i++) {
        press(p.field(), KeyEvent.VK_DOWN);
      }
      assertEquals(3, p.selectedIndex());
    });
  }

  @Test
  void dbFailureKeepsCommandResults() throws Exception {
    AtomicReference<CommandPalette> made = new AtomicReference<>();
    edt(() -> {
      made.set(palette());
      made.get().field().setText("명령");
      // 명령 결과는 DB 조회를 기다리지 않고 바로 보입니다.
      assertEquals(4, made.get().items().size());
    });
    await(() -> made.get().status() != null);
    edt(() -> {
      assertEquals(4, made.get().items().size());
      assertTrue(made.get().status().contains("연결할 수 없습니다"));
      press(made.get().field(), KeyEvent.VK_ENTER);
    });
    assertEquals(List.of("first"), ran);
  }

  @Test
  void noResultsEnterDoesNothing() throws Exception {
    edt(() -> {
      CommandPalette p = palette();
      p.field().setText("z");
      assertTrue(p.items().isEmpty());
      press(p.field(), KeyEvent.VK_ENTER);
    });
    assertTrue(ran.isEmpty());
  }

  /** 셸을 만드는 데 필요한 빈 화면입니다. */
  private static final class BlankPage implements Page {
    private final javax.swing.JPanel view = new javax.swing.JPanel();

    @Override
    public String id() {
      return "blank";
    }

    @Override
    public String title() {
      return "빈 화면";
    }

    @Override
    public String icon() {
      return "zap";
    }

    @Override
    public NavGroup group() {
      return NavGroup.OPERATIONS;
    }

    @Override
    public JComponent view() {
      return view;
    }
  }
}
