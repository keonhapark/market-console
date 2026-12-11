package market;

import java.nio.file.Path;
import market.app.AppContext;
import market.config.DbConfig;
import market.console.ConsoleLauncher;
import market.db.SchemaInitializer;
import market.db.SeedLoader;

/** 마켓 콘솔 진입점입니다. 인자가 console이면 콘솔 모드, 아니면 화면 모드로 시작합니다. */
public final class Main {
  /** 앱 버전 문자열. */
  public static final String VERSION = "1.0.0";

  /** 접속 설정 파일 위치(실행 폴더 기준). */
  public static final Path DB_PROPERTIES = Path.of("db.properties");

  private Main() {}

  /**
   * 프로그램을 시작합니다.
   *
   * @param args 실행 인자("console"이면 콘솔 모드)
   */
  public static void main(String[] args) {
    if (args.length > 0 && "console".equalsIgnoreCase(args[0])) {
      AppContext ctx = bootstrap(DbConfig.load(DB_PROPERTIES));
      ConsoleLauncher.run(ctx);
      return;
    }
    GuiLauncher.launch();
  }

  /**
   * 화면 없이 DB를 준비합니다. 스키마를 만들고(이미 있으면 건너뜀), 주문이 없으면 가상 데이터를 넣고, 기본 관리자 계정을 만듭니다.
   *
   * @param cfg 접속 설정
   * @return 준비된 앱 컨텍스트
   */
  public static AppContext bootstrap(DbConfig cfg) {
    new SchemaInitializer(cfg).initialize();
    AppContext ctx = new AppContext(cfg);
    new SeedLoader(ctx.connections()).seedIfEmpty();
    ctx.auth().ensureDefaultAdmin();
    return ctx;
  }
}
