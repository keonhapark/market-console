package market.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvExporterTest {
  @TempDir Path dir;

  @Test
  void escapesAndGuards() throws IOException {
    Path f = dir.resolve("out.csv");
    List<String> rows =
        List.of(
            "a,b",
            "say \"hi\"",
            "줄\n바꿈",
            "=SUM(A1)",
            "+1",
            "-2",
            "-2+3",
            "@x",
            "\tt",
            "\r=1",
            "보통",
            "-1500.50");
    CsvExporter.write(f, rows, List.of(new CsvColumn<String>("값", v -> v)));
    byte[] bytes = Files.readAllBytes(f);
    assertArrayEquals(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, Arrays.copyOf(bytes, 3));
    String body = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
    assertEquals(
        "값\r\n"
            + "\"a,b\"\r\n"
            + "\"say \"\"hi\"\"\"\r\n"
            + "\"줄\n바꿈\"\r\n"
            + "'=SUM(A1)\r\n"
            + "'+1\r\n"
            + "-2\r\n"
            + "'-2+3\r\n"
            + "'@x\r\n"
            + "'\tt\r\n"
            + "\"'\r=1\"\r\n"
            + "보통\r\n"
            + "-1500.50\r\n",
        body);
  }

  @Test
  void failedWriteLeavesNoPartialFile() throws IOException {
    Path f = dir.resolve("bad.csv");
    assertThrows(
        IOException.class,
        () ->
            CsvExporter.write(
                f, List.of("ok", "\uD800x"), List.of(new CsvColumn<String>("값", v -> v))));
    assertFalse(Files.exists(f));
    try (var files = Files.list(dir)) {
      assertEquals(0, files.count(), "임시 파일이 남으면 안 됩니다");
    }
  }

  @Test
  void nullValueIsEmptyCell() throws IOException {
    Path f = dir.resolve("n.csv");
    record Row(String a, String b) {}
    CsvExporter.write(
        f,
        List.of(new Row(null, "x")),
        List.of(new CsvColumn<Row>("A", Row::a), new CsvColumn<Row>("B", Row::b)));
    String body = new String(Files.readAllBytes(f), StandardCharsets.UTF_8).substring(1);
    assertEquals("A,B\r\n,x\r\n", body);
  }
}
