package market;

import java.awt.GridLayout;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import market.app.AppContext;
import market.app.Preferences;
import market.config.DbConfig;
import market.error.AppException;
import market.ui.login.LoginDialog;
import market.ui.pages.Pages;
import market.ui.pages.settings.UiSettings;
import market.ui.pages.simulator.ShellHooks;
import market.ui.palette.PaletteCommands;
import market.ui.shell.AppShell;
import market.ui.shell.GlobalErrorHandler;
import market.ui.shell.PageRegistry;
import market.ui.theme.Theme;
import market.ui.theme.ThemeMode;

/** 화면 모드 시작 흐름입니다. 테마 설치 → DB 접속(실패하면 설정 입력) → 준비 → 셸 열기 순서입니다. */
final class GuiLauncher {
  private GuiLauncher() {}

  static void launch() {
    SwingUtilities.invokeLater(() -> {
      Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
      Preferences prefs = new Preferences();
      UiSettings.apply(prefs);
      AppContext ctx = connect(DbConfig.load(Main.DB_PROPERTIES));
      if (ctx != null) {
        loginAndOpen(ctx, prefs);
      }
    });
  }

  /** 로그인 창을 띄우고, 로그인하면 셸을 엽니다. 로그아웃하면 셸을 닫고 다시 로그인 창으로 돌아갑니다. */
  private static void loginAndOpen(AppContext ctx, Preferences prefs) {
    if (LoginDialog.show(ctx.auth(), prefs).isEmpty()) {
      ctx.simulator().stop();
      return;
    }
    PageRegistry registry = new PageRegistry();
    Pages.registerAll(registry, ctx);
    AppShell shell = new AppShell(ctx, registry);
    GlobalErrorHandler.install(shell);
    ShellHooks.connect(ctx, shell);
    Runnable logout =
        () -> {
          ctx.simulator().stop();
          shell.frame().dispose();
          SwingUtilities.invokeLater(() -> loginAndOpen(ctx, prefs));
        };
    PaletteCommands.install(shell, prefs, logout);
    shell.setLogoutAction(logout);
    shell.open();
  }

  /** 접속에 성공할 때까지 설정을 묻습니다. 사용자가 취소하면 null을 돌려줍니다. */
  private static AppContext connect(DbConfig cfg) {
    DbConfig current = cfg;
    String error = null;
    while (true) {
      if (error == null) {
        try {
          return Main.bootstrap(current);
        } catch (AppException | IllegalStateException e) {
          error = e.getMessage();
          continue;
        }
      }
      DbConfig next = ask(current, error);
      if (next == null) {
        return null;
      }
      current = next;
      error = null;
      try {
        current.save(Main.DB_PROPERTIES);
      } catch (java.io.UncheckedIOException e) {
        // 저장에 실패해도 이번 실행은 입력한 설정으로 접속을 시도합니다.
        java.util.logging.Logger.getLogger(GuiLauncher.class.getName())
            .warning("db.properties 저장 실패: " + e.getMessage());
      }
    }
  }

  private static DbConfig ask(DbConfig cfg, String error) {
    JTextField host = new JTextField(cfg.host());
    JTextField port = new JTextField(String.valueOf(cfg.port()));
    JTextField user = new JTextField(cfg.user());
    JPasswordField password = new JPasswordField();
    JTextField database = new JTextField(cfg.database());
    JPanel form = new JPanel(new GridLayout(0, 2, 8, 6));
    form.add(new JLabel("호스트"));
    form.add(host);
    form.add(new JLabel("포트"));
    form.add(port);
    form.add(new JLabel("사용자"));
    form.add(user);
    form.add(new JLabel("비밀번호"));
    form.add(password);
    form.add(new JLabel("DB 이름"));
    form.add(database);
    JPanel box = new JPanel(new GridLayout(0, 1, 0, 8));
    box.add(new JLabel("<html>MySQL에 접속하지 못했습니다.<br>" + escape(error) + "</html>"));
    box.add(form);
    while (true) {
      int r =
          JOptionPane.showConfirmDialog(
              null, box, "DB 접속 설정", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
      if (r != JOptionPane.OK_OPTION) {
        return null;
      }
      try {
        return new DbConfig(
            host.getText().trim(),
            Integer.parseInt(port.getText().trim()),
            user.getText().trim(),
            new String(password.getPassword()),
            database.getText().trim());
      } catch (NumberFormatException e) {
        JOptionPane.showMessageDialog(null, "포트는 숫자로 입력해 주세요");
      } catch (AppException e) {
        JOptionPane.showMessageDialog(null, e.getMessage());
      }
    }
  }

  private static String escape(String s) {
    return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
