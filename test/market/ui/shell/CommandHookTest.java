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

      shell.setCommandPalette(() -> {
        JButton b = new JButton("대시보드로 이동");
        inside.set(b);
        return b;
      });
      shell.openCommandPalette();
      assertTrue(shell.commandHook().isOpen());
      CommandHook.closeFrom(inside.get());
      assertFalse(shell.commandHook().isOpen());

      shell.setLiveIndicator("LIVE · 2배속");
      assertEquals("LIVE · 2배속", shell.topBar().liveText());
      shell.setLiveIndicator(null);
      assertNull(shell.topBar().liveText());
    });
  }
}
