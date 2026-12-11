package market.ui.palette;

import market.app.AppContext;
import market.app.Preferences;
import market.ui.components.Toast;
import market.ui.components.Ui;
import market.ui.pages.settings.UiSettings;
import market.ui.shell.AppShell;
import market.ui.shell.Page;

/** 기본 명령을 등록하고 셸에 명령 팔레트를 붙입니다(C3). {@code Pages.registerAll}과 셸 생성 뒤에 한 번 부릅니다. */
public final class PaletteCommands {
  /** 팔레트에서 시뮬레이터를 켤 때의 속도(분당 주문 수)입니다. */
  private static final int SIMULATOR_RATE = 12;

  private PaletteCommands() {}

  /**
   * 화면 이동, 새 항목, 테마 전환, 시뮬레이터, 로그아웃 명령을 등록하고 팔레트를 붙입니다.
   *
   * @param shell 앱 셸
   * @param prefs 사용자 설정
   * @param logout 로그아웃 동작(EDT)
   * @return 명령 등록부(다른 명령을 더할 때 씁니다)
   */
  public static CommandRegistry install(AppShell shell, Preferences prefs, Runnable logout) {
    CommandRegistry r = new CommandRegistry();
    for (Page p : shell.registry().ordered()) {
      r.add(
          new Command(
              "go." + p.id(), "이동: " + p.title(), p.id(), p.icon(), () -> shell.navigate(p.id())));
    }
    addCreate(r, shell, "products", "새 상품", "new product", "package");
    addCreate(r, shell, "orders", "새 주문", "new order", "shopping-cart");
    r.add(
        new Command(
            "theme.toggle",
            "테마 전환",
            "theme dark light",
            "sun",
            () -> UiSettings.toggleTheme(prefs)));
    AppContext ctx = shell.ctx();
    r.add(
        new Command(
            "sim.start",
            "시뮬레이터 시작",
            "simulator start",
            "play",
            () -> simulator(() -> ctx.simulator().start(SIMULATOR_RATE), "시뮬레이터를 시작했습니다")));
    r.add(
        new Command(
            "sim.stop",
            "시뮬레이터 정지",
            "simulator stop",
            "pause",
            () -> simulator(() -> ctx.simulator().stop(), "시뮬레이터를 정지했습니다")));
    r.add(new Command("logout", "로그아웃", "logout signout", "log-out", logout));

    PaletteSearch search = new PaletteSearch(r, ctx.products(), ctx.customers(), ctx.orders());
    shell.setCommandPalette(() -> new CommandPalette(search, item -> open(shell, item)));
    return r;
  }

  private static void addCreate(
      CommandRegistry r,
      AppShell shell,
      String pageId,
      String title,
      String keywords,
      String icon) {
    shell
        .registry()
        .find(pageId)
        .filter(Creatable.class::isInstance)
        .ifPresent(page ->
            r.add(
                new Command(
                    "new." + pageId,
                    title,
                    keywords,
                    icon,
                    () -> {
                      shell.navigate(pageId);
                      ((Creatable) page).openCreate();
                    })));
  }

  /** 시뮬레이터 시작·정지는 최대 2초까지 걸릴 수 있어 EDT 밖에서 합니다. */
  private static void simulator(Runnable work, String done) {
    Ui.async(
        () -> {
          work.run();
          return done;
        },
        message -> Toast.success(null, message));
  }

  /** 데이터 결과를 고르면 해당 화면으로 갑니다. 화면이 아직 없으면 내용을 알림으로 보여 줍니다. */
  private static void open(AppShell shell, PaletteItem item) {
    String pageId =
        switch (item.group()) {
          case PRODUCT -> "products";
          case CUSTOMER -> "customers";
          case ORDER -> "orders";
          case COMMAND -> throw new IllegalStateException("명령은 팔레트가 실행합니다");
        };
    if (shell.registry().find(pageId).isPresent()) {
      shell.navigate(pageId);
    }
    Toast.info(null, item.title() + " · " + item.detail());
  }
}
