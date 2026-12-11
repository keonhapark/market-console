package market.ui.login;

import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JDialog;
import javax.swing.WindowConstants;
import market.app.Preferences;
import market.service.AuthService;

/** 앱 시작과 로그아웃 뒤에 띄우는 로그인 창입니다(A14). */
public final class LoginDialog {
  private static final int MIN_WIDTH = 460;
  private static final int MIN_HEIGHT = 540;

  private LoginDialog() {}

  /**
   * 로그인 창을 모달로 띄우고 닫힐 때까지 기다립니다. EDT에서 부릅니다.
   *
   * @param auth 인증 서비스
   * @return 로그인했으면 세션, 창을 닫았으면 빈 값. 화면이 없는 환경에서는 언제나 빈 값
   */
  public static Optional<Session> show(AuthService auth) {
    return show(auth, new Preferences());
  }

  /**
   * 사용자 설정과 함께 로그인 창을 모달로 띄우고 닫힐 때까지 기다립니다. EDT에서 부릅니다.
   *
   * @param auth 인증 서비스
   * @param prefs 아이디 기억하기에 쓰는 사용자 설정
   * @return 로그인했으면 세션, 창을 닫았으면 빈 값. 화면이 없는 환경에서는 언제나 빈 값
   */
  public static Optional<Session> show(AuthService auth, Preferences prefs) {
    if (GraphicsEnvironment.isHeadless()) {
      return Optional.empty();
    }
    AtomicReference<Session> result = new AtomicReference<>();
    JDialog dialog = new JDialog((Dialog) null, "마켓 콘솔 로그인", true);
    dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    dialog.setMinimumSize(new Dimension(MIN_WIDTH, MIN_HEIGHT));
    LoginPanel panel =
        new LoginPanel(
            auth,
            prefs,
            session -> {
              result.set(session);
              dialog.dispose();
            });
    dialog.setContentPane(panel);
    dialog.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowOpened(WindowEvent e) {
            panel.focusInitial();
          }
        });
    dialog.pack();
    dialog.setLocationRelativeTo(null);
    dialog.setVisible(true);
    return Optional.ofNullable(result.get());
  }
}
