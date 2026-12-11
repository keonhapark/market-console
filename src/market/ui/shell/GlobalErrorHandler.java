package market.ui.shell;

import java.util.logging.Level;
import java.util.logging.Logger;
import market.ui.components.Toast;
import market.ui.components.Ui;

/**
 * 잡히지 않은 예외를 받아 오류 토스트로 알립니다. EDT에서 난 예외도 여기로 오며, 앱은 계속 동작합니다(EDT는 Swing이 새로 띄웁니다). 같은 문구가 짧은 시간에
 * 반복되면 토스트를 한 번만 띄웁니다. 자세한 내용은 로그에 남깁니다.
 */
public final class GlobalErrorHandler implements Thread.UncaughtExceptionHandler {

  private static final Logger LOG = Logger.getLogger(GlobalErrorHandler.class.getName());

  /** 같은 문구의 토스트를 다시 띄우기까지의 간격(밀리초)입니다. */
  static final long REPEAT_MS = 1500;

  private final AppShell shell;
  private String lastMessage;
  private long lastAt;
  private volatile String lastLogKey;
  private volatile long lastLogAt;

  private GlobalErrorHandler(AppShell shell) {
    this.shell = shell;
  }

  /**
   * 기본 예외 처리기로 설치합니다.
   *
   * @param shell 토스트를 띄울 셸
   * @return 설치한 처리기
   */
  public static GlobalErrorHandler install(AppShell shell) {
    GlobalErrorHandler h = new GlobalErrorHandler(shell);
    Thread.setDefaultUncaughtExceptionHandler(h);
    return h;
  }

  @Override
  public void uncaughtException(Thread t, Throwable e) {
    // 그리기 중 예외처럼 같은 곳에서 계속 나는 예외는 짧은 시간 안에는 한 번만 로그에 남깁니다.
    StackTraceElement[] st = e.getStackTrace();
    String key = e.getClass().getName() + (st.length > 0 ? "@" + st[0] : "");
    long nowLog = System.currentTimeMillis();
    if (!key.equals(lastLogKey) || nowLog - lastLogAt >= REPEAT_MS) {
      LOG.log(Level.SEVERE, "처리되지 않은 예외(" + t.getName() + ")", e);
      lastLogKey = key;
      lastLogAt = nowLog;
    }
    String msg = Ui.messageFor(e);
    Ui.onEdt(() -> {
      long now = System.currentTimeMillis();
      if (msg.equals(lastMessage) && now - lastAt < REPEAT_MS) {
        return;
      }
      lastMessage = msg;
      lastAt = now;
      try {
        Toast.error(shell.toastHost(), msg);
      } catch (RuntimeException toastFailure) { // NOPMD: 알림이 실패해도 처리기가 다시 예외를 내지 않게 합니다
        LOG.log(Level.WARNING, "오류 토스트를 띄우지 못했습니다", toastFailure);
      }
    });
  }
}
