package market.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class ResponsiveTest {

  /** 사이드바 애니메이션이 끝날 때까지(최대 3초) 기다린 뒤 폭을 돌려줍니다. */
  private static int settledWidth(AppShell shell, int expected) throws Exception {
    long end = System.currentTimeMillis() + 3000;
    int[] w = {-1};
    while (System.currentTimeMillis() < end) {
      SwingUtilities.invokeAndWait(() -> w[0] = shell.sidebar().currentWidth());
      if (w[0] == expected) {
        break;
      }
      Thread.sleep(20);
    }
    return w[0];
  }

  private static void resize(AppShell shell, int width) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      shell.root().setSize(width, 800);
      shell.root().doLayout();
    });
  }

  @Test
  void collapsesBelow1100() throws Exception {
    AtomicReference<AppShell> ref = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      r.register(new FakePage("a", NavGroup.OPERATIONS));
      ref.set(new AppShell(null, r));
    });
    AppShell shell = ref.get();
    resize(shell, 1400);
    assertEquals(Sidebar.EXPANDED, settledWidth(shell, Sidebar.EXPANDED));

    resize(shell, 1000);
    assertEquals(Sidebar.COLLAPSED, settledWidth(shell, Sidebar.COLLAPSED));
    assertTrue(shell.sidebar().isCollapsed());

    // 다시 넓어지면 저절로 펼칩니다.
    resize(shell, 1300);
    assertEquals(Sidebar.EXPANDED, settledWidth(shell, Sidebar.EXPANDED));

    // 사용자가 직접 접었다면 넓어도 그대로 둡니다.
    SwingUtilities.invokeAndWait(() -> shell.sidebar().setCollapsed(true));
    resize(shell, 1500);
    assertEquals(Sidebar.COLLAPSED, settledWidth(shell, Sidebar.COLLAPSED));
  }

  @Test
  void userCanExpandInNarrowWindow() throws Exception {
    AtomicReference<AppShell> ref = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      r.register(new FakePage("a", NavGroup.OPERATIONS));
      ref.set(new AppShell(null, r));
    });
    AppShell shell = ref.get();
    resize(shell, 1000);
    assertEquals(Sidebar.COLLAPSED, settledWidth(shell, Sidebar.COLLAPSED));

    // 좁은 창에서 직접 펼치면, 다시 레이아웃해도(같은 너비, 조금 다른 너비) 접히지 않습니다.
    SwingUtilities.invokeAndWait(() -> shell.sidebar().setCollapsed(false));
    resize(shell, 1000);
    resize(shell, 980);
    assertEquals(Sidebar.EXPANDED, settledWidth(shell, Sidebar.EXPANDED));
    assertTrue(!shell.sidebar().isCollapsed());
  }
}
