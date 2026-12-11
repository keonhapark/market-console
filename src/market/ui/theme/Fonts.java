package market.ui.theme;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * 앱 글꼴입니다. Pretendard 1.3.9를 서브셋하고 이름을 바꾼 MarketSans(SIL OFL 1.1)를 클래스패스 {@code fonts/}에서 읽습니다. 서브셋
 * 방법은 {@code scripts/subset-fonts.py}에 있습니다.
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

  private static Font load(String file) {
    try (InputStream in = Fonts.class.getResourceAsStream("/fonts/" + file)) {
      if (in == null) {
        throw new IllegalStateException("글꼴 파일이 없습니다: " + file);
      }
      Font font = Font.createFont(Font.TRUETYPE_FONT, in);
      // 이름으로도 찾을 수 있게 등록합니다(FlatLaf defaultFont 등).
      GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(font);
      return font;
    } catch (IOException e) {
      throw new UncheckedIOException("글꼴을 읽지 못했습니다: " + file, e);
    } catch (FontFormatException e) {
      throw new IllegalStateException("글꼴 형식이 올바르지 않습니다: " + file, e);
    }
  }
}
