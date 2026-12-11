package market.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.List;
import market.TestDb;
import market.db.ConnectionProvider;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** ErdGenerator가 테스트 DB의 information_schema에서 7개 테이블과 5개 외래키 관계를 올바르게 뽑는지 검증합니다. */
@Tag("db")
class ErdGeneratorTest {

  private static final List<String> EXPECTED_TABLES =
      List.of(
          "admins", "categories", "customers", "order_items", "orders", "products", "stock_ins");

  private static final List<String> EXPECTED_RELATIONSHIPS =
      List.of(
          "categories ||--o{ products : \"category_id (NULL 허용)\"",
          "customers ||--o{ orders : \"customer_id\"",
          "orders ||--o{ order_items : \"order_id\"",
          "products ||--o{ order_items : \"product_id\"",
          "products ||--o{ stock_ins : \"product_id\"");

  @Test
  void rendersSevenTablesAndFiveRelationships() throws Exception {
    ConnectionProvider provider = TestDb.fresh();
    String erd;
    try (Connection c = provider.get()) {
      erd = ErdGenerator.render(c, TestDb.NAME);
    }

    assertTrue(erd.contains("erDiagram"), "erDiagram 헤더가 있어야 합니다");

    // 7개 테이블 블록 확인
    long tableCount = erd.lines().filter(line -> line.matches("^  [a-z_]+ \\{$")).count();
    assertEquals(7, tableCount, "테이블은 정확히 7개여야 합니다");
    for (String table : EXPECTED_TABLES) {
      assertTrue(erd.contains("  " + table + " {"), "테이블이 빠져 있습니다: " + table);
    }

    // 5개 외래키 관계 확인
    long relCount = erd.lines().filter(line -> line.contains("||--o{")).count();
    assertEquals(5, relCount, "외래키 관계(||--o{)는 정확히 5개여야 합니다");
    for (String rel : EXPECTED_RELATIONSHIPS) {
      assertTrue(erd.contains(rel), "관계가 빠져 있습니다: " + rel);
    }

    // products 기존 열 5개와 추가 열 5개 구분 확인
    String productsBlock = extractBlock(erd, "products");
    for (String orig : List.of("id", "name", "description", "price", "stock")) {
      assertTrue(
          productsBlock.lines().anyMatch(l -> l.contains(" " + orig) && l.contains("기존 열")),
          "products 기존 열 표시가 빠져 있습니다: " + orig);
    }
    for (String added :
        List.of("category_id", "safety_stock", "lead_time_days", "created_at", "updated_at")) {
      assertTrue(
          productsBlock.lines().anyMatch(l -> l.contains(" " + added) && l.contains("추가 열")),
          "products 추가 열 표시가 빠져 있습니다: " + added);
    }

    // PK, FK, UK 표기 확인
    assertTrue(productsBlock.contains("int id PK"));
    assertTrue(productsBlock.contains("int category_id FK"));
    assertTrue(extractBlock(erd, "categories").contains("varchar name UK"));
    assertTrue(extractBlock(erd, "customers").contains("varchar email UK"));
    assertTrue(extractBlock(erd, "admins").contains("varchar username UK"));
  }

  @Test
  void writesFileCreatingParentDirectories(@TempDir Path tempDir) throws Exception {
    ConnectionProvider provider = TestDb.fresh();
    Path out = tempDir.resolve("nested/erd.mmd");
    String rendered;
    try (Connection c = provider.get()) {
      rendered = ErdGenerator.render(c, TestDb.NAME);
      ErdGenerator.write(c, TestDb.NAME, out);
    }
    assertTrue(Files.exists(out));
    assertEquals(rendered, Files.readString(out, StandardCharsets.UTF_8));
  }

  @Test
  void throwsOnEmptySchema() throws Exception {
    ConnectionProvider provider = TestDb.empty();
    try (Connection c = provider.get()) {
      assertThrows(IllegalStateException.class, () -> ErdGenerator.render(c, TestDb.NAME));
    }
  }

  private static String extractBlock(String erd, String table) {
    String marker = "  " + table + " {\n";
    int start = erd.indexOf(marker);
    assertTrue(start >= 0, "테이블 블록을 찾을 수 없습니다: " + table);
    int end = erd.indexOf("\n  }\n", start);
    assertTrue(end > start, "테이블 블록 끝을 찾을 수 없습니다: " + table);
    return erd.substring(start, end);
  }
}
