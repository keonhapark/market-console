package market.ui.pages.orders;

import java.awt.Component;
import java.awt.FlowLayout;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.Timer;
import market.error.ConflictException;
import market.error.ValidationException;
import market.ui.components.ConfirmDialog;
import market.ui.components.Toast;
import market.ui.components.Ui;
import market.util.CsvColumn;
import market.util.CsvExporter;

/** 주문·입고·판매 화면이 함께 쓰는 작은 도우미입니다(날짜 입력, CSV 저장, 새로 고침 묶기, 도구 줄). */
public final class PageSupport {
  private PageSupport() {}

  /**
   * yyyy-MM-dd 입력을 읽습니다. 비어 있으면 null입니다.
   *
   * @param field 오류에 담을 칸 이름
   * @param raw 입력
   * @return 날짜 또는 null
   */
  public static LocalDate parseDate(String field, String raw) {
    String v = raw == null ? "" : raw.strip();
    if (v.isEmpty()) {
      return null;
    }
    try {
      return LocalDate.parse(v);
    } catch (DateTimeParseException e) {
      throw new ValidationException(field, "날짜는 2026-12-11 형식으로 입력해 주세요", e);
    }
  }

  /**
   * 저장 위치를 물어 현재 목록을 CSV로 저장합니다. 파일 쓰기는 화면 스레드 밖에서 합니다.
   *
   * @param parent 대화상자 기준 컴포넌트
   * @param fileName 기본 파일 이름
   * @param rows 저장할 행(현재 필터 결과)
   * @param columns 열 정의
   * @param <T> 행 타입
   */
  public static <T> void saveCsv(
      Component parent, String fileName, List<T> rows, List<CsvColumn<T>> columns) {
    JFileChooser chooser = new JFileChooser();
    chooser.setSelectedFile(new File(fileName));
    if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    File file = chooser.getSelectedFile();
    if (file.exists()
        && !ConfirmDialog.confirm(parent, "파일 덮어쓰기", "같은 이름의 파일이 있습니다", "덮어쓰기", true)) {
      return;
    }
    List<T> copy = List.copyOf(rows);
    Ui.async(
        () -> {
          try {
            CsvExporter.write(file.toPath(), copy, columns);
          } catch (IOException e) {
            throw new ConflictException( // NOPMD: ConflictException에 원인 인자가 없습니다
                "파일을 저장하지 못했습니다. 위치와 권한을 확인해 주세요");
          }
          return copy.size();
        },
        n -> Toast.success(parent, n + "건을 저장했습니다"));
  }

  /**
   * 짧은 시간에 몰리는 새로 고침 요청(시뮬레이터 이벤트)을 한 번으로 묶는 타이머를 만듭니다.
   *
   * @param reload 새로 고침 동작
   * @return 한 번만 실행되는 타이머. 요청마다 {@code if (!t.isRunning()) t.start();}
   */
  public static Timer coalesce(Runnable reload) {
    Timer t = new Timer(300, e -> reload.run());
    t.setRepeats(false);
    return t;
  }

  /**
   * 왼쪽 정렬 도구 줄을 만듭니다.
   *
   * @param items 올릴 컴포넌트
   * @return 투명한 패널
   */
  public static JPanel row(JComponent... items) {
    JPanel p = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 4));
    p.setOpaque(false);
    for (JComponent c : items) {
      p.add(c);
    }
    return p;
  }
}
