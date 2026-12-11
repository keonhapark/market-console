package market.ui.theme;

import com.formdev.flatlaf.extras.FlatSVGIcon;
import java.awt.Color;
import javax.swing.Icon;

/**
 * Lucide(ISC) 아이콘입니다. 클래스패스 {@code icons/<이름>.svg}를 {@link FlatSVGIcon}으로 그립니다. 이름은 Lucide 원래 이름(예:
 * {@code layout-dashboard})입니다.
 */
public final class Icons {

  private Icons() {}

  /** 현재 테마의 본문 글자색으로 그리는 아이콘입니다. 테마가 바뀌면 다음 그리기부터 새 색을 씁니다. */
  public static Icon get(String name, int size) {
    FlatSVGIcon icon = load(name, size);
    icon.setColorFilter(new FlatSVGIcon.ColorFilter(c -> Theme.tokens().text()));
    return icon;
  }

  /** 지정한 색으로 그리는 아이콘입니다. */
  public static Icon get(String name, int size, Color c) {
    FlatSVGIcon icon = load(name, size);
    icon.setColorFilter(new FlatSVGIcon.ColorFilter(any -> c));
    return icon;
  }

  private static FlatSVGIcon load(String name, int size) {
    String path = "icons/" + name + ".svg";
    ClassLoader loader = Icons.class.getClassLoader();
    if (loader.getResource(path) == null) {
      throw new IllegalArgumentException("아이콘이 없습니다: " + name);
    }
    return new FlatSVGIcon(path, size, size, loader);
  }
}
