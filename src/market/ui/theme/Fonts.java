package market.ui.theme;

import com.formdev.flatlaf.util.FontUtils;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * 앱 글꼴입니다. Pretendard 1.3.9를 서브셋하고 이름을 바꾼 MarketSans(SIL OFL 1.1)를 클래스패스 {@code fonts/}에서 읽습니다. 서브셋
 * 방법은 {@code scripts/subset-fonts.py}에 있습니다.
 *
 * <p>서브셋에는 KS X 1001 한글 2,350자와 기본 기호만 있습니다. 그 밖의 글자(똠·햏 같은 이름, €, 한자)는 시스템 글꼴로 대신 그리도록, 읽은 글꼴을
 * FlatLaf {@link FontUtils#getCompositeFont}로 대체 글꼴이 붙은 합성 글꼴로 바꿔 씁니다. 윈도우·리눅스 JDK에서 동작합니다. 맥 JDK는
 * 직접 읽은 글꼴에 대체 글꼴을 붙이지 못하므로, 맥에서는 서브셋 밖 글자가 네모로 보입니다(개발 기기 한정).
 */
public final class Fonts {

  private static final Font REGULAR = load("MarketSans-Regular.otf");
  private static final Font SEMIBOLD = load("MarketSans-SemiBold.otf");
  private static final Font BOLD = load("MarketSans-Bold.otf");

  /** tnum(고정폭 숫자)을 기본 글리프로 고정한 숫자 전용 글꼴입니다. */
  private static final Font NUMERIC = load("MarketSansNum-SemiBold.otf");

  private Fonts() {}

  /** 보통 굵기 글꼴입니다. */
  public static Font regular(float size) {
    return REGULAR.deriveFont(size);
  }

  /** 세미볼드 글꼴입니다. 제목과 강조 글자에 씁니다. */
  public static Font semibold(float size) {
    return SEMIBOLD.deriveFont(size);
  }

  /** 볼드 글꼴입니다. 큰 제목에 씁니다. */
  public static Font bold(float size) {
    return BOLD.deriveFont(size);
  }

  /** 숫자 폭이 일정한 세미볼드 글꼴입니다. 금액·수량처럼 세로로 맞춰야 하는 숫자에 씁니다. 한글은 없습니다. */
  public static Font numeric(float size) {
    return NUMERIC.deriveFont(size);
  }

  /**
   * 대체 글꼴이 붙은 합성 글꼴을 돌려줍니다. 굵기마다 패밀리 이름이 달라(예: "MarketSans SemiBold") 전체 이름으로 찾고, 찾은 글꼴이 원래 글꼴이 아니면
   * 원래 글꼴을 그대로 씁니다. {@link Font#deriveFont}로 크기를 바꿔도 대체 글꼴은 유지됩니다.
   */
  private static Font withFallback(Font physical) {
    String name = physical.getFontName();
    // 플랫폼마다 찾는 방식이 달라 후보를 차례로 씁니다(리눅스는 "MarketSans Bold"를 전체 이름으로 못 찾고 패밀리+굵게로 찾습니다).
    Font[] candidates = {
      FontUtils.getCompositeFont(name, Font.PLAIN, 1),
      FontUtils.getCompositeFont(physical.getFamily(), Font.BOLD, 1),
    };
    for (Font c : candidates) {
      if (name.equals(c.getFontName())) {
        return c;
      }
    }
    return physical;
  }

  private static Font load(String file) {
    try (InputStream in = Fonts.class.getResourceAsStream("/fonts/" + file)) {
      if (in == null) {
        throw new IllegalStateException("글꼴 파일이 없습니다: " + file);
      }
      Font font = Font.createFont(Font.TRUETYPE_FONT, in);
      // 이름으로 찾을 수 있게 등록한 뒤, 그 이름으로 대체 글꼴이 붙은 합성 글꼴을 얻습니다.
      GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(font);
      return withFallback(font);
    } catch (IOException e) {
      throw new UncheckedIOException("글꼴을 읽지 못했습니다: " + file, e);
    } catch (FontFormatException e) {
      throw new IllegalStateException("글꼴 형식이 올바르지 않습니다: " + file, e);
    }
  }
}
