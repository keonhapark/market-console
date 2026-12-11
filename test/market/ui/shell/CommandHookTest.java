package market.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class CommandHookTest {

  @Test
  void paletteOpensAndClosesFromInside() throws Exception {
    AtomicReference<JButton> inside = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      r.register(new FakePage("a", NavGroup.OPERATIONS));
      AppShell shell = new AppShell(null, r);
      shell.root().setSize(1200, 800);
      shell.root().doLayout();

      shell.openCommandPalette(); // 팔레트가 없으면 아무것도 하지 않습니다
      assertFalse(shell.commandHook().isOpen());
      // 닫혀 있을 때 Esc, 팔레트가 없을 때 Ctrl+K는 꺼진 액션이라 같은 창의 다른 키 동작을 가로채지 않습니다.
      javax.swing.ActionMap am = shell.root().getActionMap();
      assertFalse(am.get("market.commandPalette.close").isEnabled());
      assertFalse(am.get("market.commandPalette.open").isEnabled());

      shell.setCommandPalette(() -> {
        JButton b = new JButton("대시보드로 이동");
        inside.set(b);
        return b;
      });
      shell.openCommandPalette();
      assertTrue(shell.commandHook().isOpen());
      assertTrue(am.get("market.commandPalette.close").isEnabled());
      assertTrue(am.get("market.commandPalette.open").isEnabled());
      // 화면을 옮기면 팔레트는 닫힙니다.
      shell.navigate("a");
      assertFalse(shell.commandHook().isOpen());
      shell.openCommandPalette();
      CommandHook.closeFrom(inside.get());
      assertFalse(shell.commandHook().isOpen());

      shell.setLiveIndicator("LIVE · 2배속");
      assertEquals("LIVE · 2배속", shell.topBar().liveText());
      shell.setLiveIndicator(null);
      assertNull(shell.topBar().liveText());
    });
  }
}
