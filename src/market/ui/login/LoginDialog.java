package market.ui.login;

import java.awt.Dialog;
import java.awt.GraphicsEnvironment;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JDialog;
import javax.swing.WindowConstants;
import market.service.AuthService;

/** 앱 시작과 로그아웃 뒤에 띄우는 로그인 창입니다(A14). */
public final class LoginDialog {
  private LoginDialog() {}

  /**
   * 로그인 창을 모달로 띄우고 닫힐 때까지 기다립니다. EDT에서 부릅니다.
   *
   * @param auth 인증 서비스
   * @return 로그인했으면 세션, 창을 닫았으면 빈 값. 화면이 없는 환경에서는 언제나 빈 값
   */
  public static Optional<Session> show(AuthService auth) {
    if (GraphicsEnvironment.isHeadless()) {
      return Optional.empty();
    }
    AtomicReference<Session> result = new AtomicReference<>();
    JDialog dialog = new JDialog((Dialog) null, "마켓 콘솔 로그인", true);
    dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    dialog.setContentPane(
        new LoginPanel(
            auth,
            session -> {
              result.set(session);
              dialog.dispose();
            }));
    dialog.pack();
    dialog.setLocationRelativeTo(null);
    dialog.setVisible(true);
    return Optional.ofNullable(result.get());
  }
}
