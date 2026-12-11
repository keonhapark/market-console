package market.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import market.ui.glass.GlassRenderer;
import market.ui.motion.Animator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RouterTest {

  private boolean prevReduced;

  @BeforeEach
  void saveMotionSetting() {
    prevReduced = Animator.isReducedMotion();
    Animator.reducedMotion(true);
    ShellFreeze.reset();
  }

  @AfterEach
  void restoreMotionSetting() {
    Animator.reducedMotion(prevReduced);
    ShellFreeze.reset();
  }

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
  void pageCallbackErrorDoesNotBlockNavigation() throws Exception {
    Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
    List<Throwable> reported = new ArrayList<>();
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> reported.add(e));
    try {
      SwingUtilities.invokeAndWait(() -> {
        PageRegistry r = new PageRegistry();
        FakePage broken =
            new FakePage("broken", NavGroup.OPERATIONS) {
              @Override
              public void onShow() {
                super.onShow();
                throw new IllegalStateException("onShow 실패");
              }

              @Override
              public void onHide() {
                super.onHide();
                throw new IllegalStateException("onHide 실패");
              }
            };
        FakePage ok = new FakePage("ok", NavGroup.OPERATIONS);
        r.register(broken);
        r.register(ok);
        Router router = new Router(r);
        List<String> seen = new ArrayList<>();
        router.addListener(p -> seen.add(p.id()));

        router.navigate("broken");
        assertSame(broken, router.current());
        assertEquals(List.of("broken"), seen);

        // onHide가 실패해도 다른 화면으로 떠날 수 있습니다.
        router.navigate("ok");
        assertSame(ok, router.current());
        assertTrue(SwingUtilities.isDescendingFrom(ok.view, router.view()));
        assertEquals(List.of("broken", "ok"), seen);
      });
      assertEquals(2, reported.size());
    } finally {
      Thread.setDefaultUncaughtExceptionHandler(before);
    }
  }

  @Test
  void viewOrOnShowFailureCanBeRetriedWithSameId() throws Exception {
    Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
    List<Throwable> reported = new ArrayList<>();
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> reported.add(e));
    try {
      SwingUtilities.invokeAndWait(() -> {
        int[] viewFails = {1};
        int[] showFails = {1};
        PageRegistry r = new PageRegistry();
        FakePage home = new FakePage("home", NavGroup.OPERATIONS);
        FakePage lazyView =
            new FakePage("lazy", NavGroup.OPERATIONS) {
              @Override
              public javax.swing.JComponent view() {
                if (viewFails[0]-- > 0) {
                  throw new IllegalStateException("view 실패");
                }
                return super.view();
              }
            };
        FakePage flakyShow =
            new FakePage("flaky", NavGroup.OPERATIONS) {
              @Override
              public void onShow() {
                super.onShow();
                if (showFails[0]-- > 0) {
                  throw new IllegalStateException("onShow 실패");
                }
              }
            };
        r.register(home);
        r.register(lazyView);
        r.register(flakyShow);
        Router router = new Router(r);
        List<String> seen = new ArrayList<>();
        router.addListener(p -> seen.add(p.id()));
        router.navigate("home");

        // view()가 실패해도 전환은 끝나고(리스너 통지, 이전 화면은 내려감) 안내 화면이 보입니다.
        router.navigate("lazy");
        assertSame(lazyView, router.current());
        assertTrue(router.currentFailed());
        assertEquals(List.of("home", "lazy"), seen);
        assertEquals(1, home.hidden);
        assertTrue(!SwingUtilities.isDescendingFrom(home.view, router.view()));
        assertEquals(0, lazyView.shown);
        // 같은 id로 다시 누르면 다시 시도합니다.
        router.navigate("lazy");
        assertTrue(!router.currentFailed());
        assertTrue(SwingUtilities.isDescendingFrom(lazyView.view, router.view()));
        assertEquals(1, lazyView.shown);
        // 성공한 뒤에는 같은 id를 다시 불러도 아무것도 하지 않습니다.
        router.navigate("lazy");
        assertEquals(1, lazyView.shown);

        // onShow가 실패한 화면도 같은 id로 다시 시도할 수 있고, onHide는 부르지 않습니다.
        router.navigate("flaky");
        assertTrue(router.currentFailed());
        router.navigate("flaky");
        assertEquals(2, flakyShow.shown);
        assertEquals(0, flakyShow.hidden);
        assertTrue(!router.currentFailed());
      });
      assertEquals(2, reported.size());
    } finally {
      Thread.setDefaultUncaughtExceptionHandler(before);
    }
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

  @Test
  void freezesGlassDuringTransitionAndUnfreezesWhenSettled() throws Exception {
    Animator.reducedMotion(false);
    PageRegistry r = new PageRegistry();
    r.register(new FakePage("a", NavGroup.OPERATIONS));
    r.register(new FakePage("b", NavGroup.INSIGHTS));
    Router router = new Router(r);
    SwingUtilities.invokeAndWait(() -> {
      router.navigate("a");
      assertTrue(GlassRenderer.isFrozen(), "전환 시작 직후 유리가 고정됩니다");
    });
    waitUntilUnfrozen();
    assertFalse(GlassRenderer.isFrozen(), "전환이 끝나면 유리가 풀립니다");

    SwingUtilities.invokeAndWait(() -> {
      router.navigate("b");
      assertTrue(GlassRenderer.isFrozen());
    });
    waitUntilUnfrozen();
    assertFalse(GlassRenderer.isFrozen());
  }

  @Test
  void shellFreezeUnfreezesOnlyWhenBothRouterAndSidebarFinish() {
    ShellFreeze.setRouter(true);
    ShellFreeze.setSidebar(true);
    assertTrue(GlassRenderer.isFrozen());
    ShellFreeze.setRouter(false);
    assertTrue(GlassRenderer.isFrozen(), "사이드바 애니메이션이 남아 있으면 고정을 유지합니다");
    ShellFreeze.setSidebar(false);
    assertFalse(GlassRenderer.isFrozen());
  }

  private static void waitUntilUnfrozen() throws Exception {
    long deadline = System.currentTimeMillis() + 3000;
    while (System.currentTimeMillis() < deadline) {
      boolean[] frozen = new boolean[1];
      SwingUtilities.invokeAndWait(() -> frozen[0] = GlassRenderer.isFrozen());
      if (!frozen[0]) {
        return;
      }
      Thread.sleep(20);
    }
  }
}
