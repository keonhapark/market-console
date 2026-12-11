package market.ui.pages;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import javax.swing.SwingUtilities;
import market.TestDb;
import market.app.AppContext;
import market.ui.shell.Page;
import market.ui.shell.PageRegistry;
import market.util.Clock;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** W2 화면 네 개가 등록되고, 보였다 사라지는 과정에서 예외가 없는지 확인합니다. */
@Tag("db")
class W2PagesTest {
  @Test
  void registersAndShowsOrderPages() throws Exception {
    AppContext ctx = new AppContext(TestDb.fresh(), Clock.system());
    SwingUtilities.invokeAndWait(() -> {
      PageRegistry r = new PageRegistry();
      Pages.registerAll(r, ctx);
      for (String id : new String[] {"orders", "stockins", "sales", "simulator"}) {
        Page p = r.find(id).orElseThrow();
        assertNotNull(p.view());
        assertSame(p.view(), p.view());
        p.onShow();
        p.onHide();
      }
    });
  }
}
