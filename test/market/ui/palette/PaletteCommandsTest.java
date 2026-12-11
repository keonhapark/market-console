package market.ui.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import market.app.AppContext;
import market.app.Preferences;
import market.ui.shell.AppShell;
import market.ui.shell.NavGroup;
import market.ui.shell.Page;
import market.ui.shell.PageRegistry;
import market.util.Clock;
import org.junit.jupiter.api.Test;

/** 기본 명령 등록 테스트. DB에는 접속하지 않습니다. */
class PaletteCommandsTest {

  private static class NamedPage implements Page {
    private final String id;
    private final String title;
    private final JPanel view = new JPanel();

    NamedPage(String id, String title) {
      this.id = id;
      this.title = title;
    }

    @Override
    public String id() {
      return id;
    }

    @Override
    public String title() {
      return title;
    }

    @Override
    public String icon() {
      return "package";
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

  private static final class CreatablePage extends NamedPage implements Creatable {
    int created;

    CreatablePage() {
      super("products", "상품");
    }

    @Override
    public void openCreate() {
      created++;
    }
  }

  private static AppContext offlineContext() {
    return new AppContext(
        () -> {
          throw new SQLException("테스트에서는 접속하지 않습니다", "08001");
        },
        Clock.system());
  }

  private static Command find(CommandRegistry r, String title) {
    return r.all().stream().filter(c -> c.title().equals(title)).findFirst().orElseThrow();
  }

  @Test
  void registersNavigationAndDefaultCommands() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      CreatablePage products = new CreatablePage();
      PageRegistry pages = new PageRegistry();
      pages.register(new NamedPage("dashboard", "대시보드"));
      pages.register(products);
      pages.register(new NamedPage("orders", "주문"));
      AppShell shell = new AppShell(offlineContext(), pages);
      int[] loggedOut = {0};
      CommandRegistry r = PaletteCommands.install(shell, new Preferences(), () -> loggedOut[0]++);
      List<String> titles = r.all().stream().map(Command::title).toList();
      assertTrue(
          titles.containsAll(
              List.of(
                  "이동: 대시보드",
                  "이동: 상품",
                  "이동: 주문",
                  "새 상품",
                  "테마 전환",
                  "시뮬레이터 시작",
                  "시뮬레이터 정지",
                  "로그아웃")));
      // 새 주문 창을 열 수 없는 화면에는 "새 주문"을 만들지 않습니다.
      assertFalse(titles.contains("새 주문"));

      shell.navigate("dashboard");
      find(r, "새 상품").action().run();
      assertEquals("products", shell.currentPage().id());
      assertEquals(1, products.created);
      find(r, "이동: 주문").action().run();
      assertEquals("orders", shell.currentPage().id());
      find(r, "로그아웃").action().run();
      assertEquals(1, loggedOut[0]);
    });
  }
}
