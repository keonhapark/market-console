package market.ui.pages.simulator;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.Timer;
import market.app.AppContext;
import market.ui.shell.AppShell;

/** 시뮬레이터와 앱 셸을 잇습니다. 화면(Page)은 셸을 모르므로, Main이 셸을 만든 직후 한 번 부릅니다. */
public final class ShellHooks {
  private static final int POLL_MILLIS = 500;

  private ShellHooks() {}

  /**
   * 실행 중이면 상단바에 LIVE를 표시하고, 창을 닫을 때 시뮬레이터를 멈춥니다. 화면 스레드에서 부릅니다.
   *
   * @param ctx 서비스
   * @param shell 앱 셸
   */
  public static void connect(AppContext ctx, AppShell shell) {
    // 정지에는 알림이 없으므로 실행 여부를 짧은 간격으로 확인합니다.
    Timer live =
        new Timer(
            POLL_MILLIS, e -> shell.setLiveIndicator(ctx.simulator().isRunning() ? "LIVE" : null));
    live.start();
    shell
        .frame()
        .addWindowListener(
            new WindowAdapter() {
              @Override
              public void windowClosing(WindowEvent e) {
                live.stop();
                ctx.simulator().stop();
              }
            });
  }
}
