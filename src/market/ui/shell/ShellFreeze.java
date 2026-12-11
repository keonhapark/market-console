package market.ui.shell;

import market.ui.glass.GlassRenderer;

/** 화면 전환과 사이드바 접기·펼치기 애니메이션이 겹쳐도 유리 배경 재계산이 중간에 풀리지 않도록 묶어 둡니다. */
final class ShellFreeze {

  private static boolean routerActive;
  private static boolean sidebarActive;
  private static boolean scrollActive;

  private ShellFreeze() {}

  static void setRouter(boolean active) {
    routerActive = active;
    sync();
  }

  static void setSidebar(boolean active) {
    sidebarActive = active;
    sync();
  }

  static void setScroll(boolean active) {
    scrollActive = active;
    sync();
  }

  static void reset() {
    routerActive = false;
    sidebarActive = false;
    scrollActive = false;
    GlassRenderer.setFrozen(false);
  }

  private static void sync() {
    GlassRenderer.setFrozen(routerActive || sidebarActive || scrollActive);
  }
}
