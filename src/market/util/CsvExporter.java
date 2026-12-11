package market.util;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** 표를 CSV로 저장합니다. Excel에서 한글이 깨지지 않도록 UTF-8 BOM을 붙이고, 수식 주입을 막습니다. */
public final class CsvExporter {
  private static final String CRLF = "\r\n";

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
    try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
      w.write('﻿');
      writeLine(w, columns.stream().map(CsvColumn::header).toList());
      for (T row : rows) {
        writeLine(w, columns.stream().map(c -> c.value().apply(row)).toList());
      }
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

  /** 수식으로 시작하면 앞에 '를 붙이고, 쉼표·따옴표·줄바꿈이 있으면 RFC 4180대로 감쌉니다. */
  static String cell(String raw) {
    if (raw == null || raw.isEmpty()) {
      return "";
    }
    String v = raw;
    char first = v.charAt(0);
    if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t') {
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
