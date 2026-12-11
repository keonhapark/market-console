package market.console;

import market.app.AppContext;

/** 표준 입출력으로 콘솔 모드를 실행합니다. 표준 출력은 콘솔 패키지에서만 씁니다(ArchUnit 규칙). */
public final class ConsoleLauncher {
  private ConsoleLauncher() {}

  /**
   * 콘솔 메뉴를 실행합니다.
   *
   * @param ctx 준비된 앱 컨텍스트
   */
  public static void run(AppContext ctx) {
    new ConsoleApp(ctx.products(), System.in, System.out).run();
  }
}
