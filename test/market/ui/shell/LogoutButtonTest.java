package market.ui.shell;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class LogoutButtonTest {

  @Test
  void logoutButtonAppearsOnlyWhenActionIsSet() throws Exception {
    AtomicReference<AppShell> ref = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      r.register(new FakePage("a", NavGroup.OPERATIONS));
      ref.set(new AppShell(null, r));
    });
    AppShell shell = ref.get();
    AtomicBoolean visible = new AtomicBoolean(true);
    SwingUtilities.invokeAndWait(() -> visible.set(shell.topBar().logoutVisible()));
    assertFalse(visible.get());

    SwingUtilities.invokeAndWait(() -> {
      shell.setLogoutAction(() -> {});
      visible.set(shell.topBar().logoutVisible());
    });
    assertTrue(visible.get());

    SwingUtilities.invokeAndWait(() -> {
      shell.setLogoutAction(null);
      visible.set(shell.topBar().logoutVisible());
    });
    assertFalse(visible.get());
  }
}
