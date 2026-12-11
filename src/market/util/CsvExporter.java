package market.util;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.regex.Pattern;

/** 표를 CSV로 저장합니다. Excel에서 한글이 깨지지 않도록 UTF-8 BOM을 붙이고, 수식 주입을 막습니다. */
public final class CsvExporter {
  private static final String CRLF = "\r\n";
  private static final char BOM = (char) 0xFEFF;
  private static final Pattern PLAIN_NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");

  private CsvExporter() {}

  /**
   * 행 목록을 CSV 파일로 씁니다.
   *
   * @param file 저장할 경로
   * @param rows 행 목록
   * @param columns 열 정의
   * @param <T> 행 타입
   * @throws IOException 파일 쓰기 실패
   */
  public static <T> void write(Path file, List<T> rows, List<CsvColumn<T>> columns)
      throws IOException {
    // 중간에 실패해도 반쯤 쓴 파일이 남지 않도록 임시 파일에 쓴 뒤 옮깁니다.
    Path dir = file.toAbsolutePath().getParent();
    Path tmp = Files.createTempFile(dir, ".export-", ".csv");
    try {
      try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
        w.write(BOM);
        writeLine(w, columns.stream().map(CsvColumn::header).toList());
        for (T row : rows) {
          writeLine(w, columns.stream().map(c -> c.value().apply(row)).toList());
        }
      }
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } finally {
      Files.deleteIfExists(tmp);
    }
  }

  private static void writeLine(Writer w, List<String> cells) throws IOException {
    for (int i = 0; i < cells.size(); i++) {
      if (i > 0) {
        w.write(',');
      }
      w.write(cell(cells.get(i)));
    }
    w.write(CRLF);
  }

  /**
   * 수식으로 해석될 수 있는 값(=, +, -, @, 탭, CR로 시작) 앞에 '를 붙이고, 쉼표·따옴표·줄바꿈이 있으면 RFC 4180대로 감쌉니다. 음수 같은 순수 숫자는
   * Excel에서 숫자로 보이도록 그대로 둡니다.
   */
  static String cell(String raw) {
    if (raw == null || raw.isEmpty()) {
      return "";
    }
    String v = raw;
    char first = v.charAt(0);
    boolean formula =
        first == '='
            || first == '+'
            || first == '-'
            || first == '@'
            || first == '\t'
            || first == '\r';
    if (formula && !PLAIN_NUMBER.matcher(v).matches()) {
      v = "'" + v;
    }
    if (v.indexOf(',') >= 0
        || v.indexOf('"') >= 0
        || v.indexOf('\n') >= 0
        || v.indexOf('\r') >= 0) {
      v = "\"" + v.replace("\"", "\"\"") + "\"";
    }
    return v;
  }
}
