package market.ui.components;

import com.formdev.flatlaf.FlatClientProperties;
import java.util.function.Consumer;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import market.ui.theme.Fonts;
import market.ui.theme.Icons;

/** 돋보기 아이콘과 지우기 버튼이 있는 검색칸입니다. 입력이 멈춘 뒤 한 번만 알립니다(디바운스). */
public class SearchField extends JTextField {

  private static final long serialVersionUID = 1L;

  /** 입력이 멈춘 뒤 알리기까지 기다리는 시간(밀리초)입니다. */
  public static final int DEBOUNCE_MS = 200;

  private final Timer debounce;
  private transient Consumer<String> listener;

  /**
   * 검색칸을 만듭니다.
   *
   * @param placeholder 비었을 때 보이는 안내 문구
   */
  @SuppressWarnings("this-escape") // 생성 중 표시 속성과 리스너만 정합니다
  public SearchField(String placeholder) {
    super(20);
    setFont(Fonts.regular(13));
    putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
    putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON, Icons.get("search", 16));
    putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
    putClientProperty(FlatClientProperties.STYLE, "margin:7,8,7,8; arc:10");
    debounce = new Timer(DEBOUNCE_MS, e -> fire());
    debounce.setRepeats(false);
    getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                debounce.restart();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                debounce.restart();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {
                debounce.restart();
              }
            });
  }

  /** 검색어가 바뀌면(디바운스 후) 앞뒤 공백을 뺀 검색어를 EDT에서 받습니다. */
  public void onSearch(Consumer<String> l) {
    this.listener = l;
  }

  private void fire() {
    if (listener != null) {
      listener.accept(getText().strip());
    }
  }
}
