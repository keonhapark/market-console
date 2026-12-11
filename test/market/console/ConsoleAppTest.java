package market.console;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import market.TestDb;
import market.dao.jdbc.JdbcCategoryDao;
import market.dao.jdbc.JdbcProductDao;
import market.db.ConnectionProvider;
import market.db.Tx;
import market.domain.Product;
import market.domain.ProductDraft;
import market.domain.ProductQuery;
import market.event.EventBus;
import market.service.ProductService;
import market.service.impl.ProductServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("db")
class ConsoleAppTest {
  private ConnectionProvider provider;
  private ProductService service;

  @BeforeEach
  void setUp() {
    provider = TestDb.fresh();
    Clock clock = () -> LocalDateTime.of(2026, 12, 11, 9, 0);
    service =
        new ProductServiceImpl(
            new Tx(provider),
            new JdbcProductDao(clock),
            new JdbcCategoryDao(clock),
            new EventBus());
  }

  /** 입력 문자열로 콘솔을 끝까지 돌리고 출력 전체를 돌려줍니다. */
  private String run(String input) {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
    ConsoleApp app =
        new ConsoleApp(
            service, new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), out);
    assertDoesNotThrow(app::run);
    return bytes.toString(StandardCharsets.UTF_8);
  }

  private Product only() {
    List<Product> all = service.search(ProductQuery.all());
    assertEquals(1, all.size());
    return all.get(0);
  }

  // ---- 입력 사례 표 ----

  @Test
  void legacyFlow() {
    String out = run("1\n텀블러\n설명\n24500\n10\n4\n텀\n5\n");
    assertTrue(out.contains("===== 쇼핑몰 상품 관리 시스템 ====="), out);
    assertTrue(out.contains("1. 상품 등록"), out);
    assertTrue(out.contains("5. 종료"), out);
    assertTrue(out.contains("메뉴 선택: "), out);
    assertTrue(out.contains("상품 등록 완료!"), out);
    assertTrue(out.contains("이름: 텀블러"), out);
    assertTrue(out.contains("프로그램 종료."), out);
    Product p = only();
    assertEquals(new BigDecimal("24500.00"), p.price());
    assertEquals(10, p.stock());
  }

  @Test
  void invalidNumberReprompts() {
    String out = run("1\n펜\n\nabc\n1000\n3\n5\n");
    int warn = out.indexOf("숫자를 입력해 주세요");
    assertTrue(warn >= 0, out);
    assertTrue(out.indexOf("상품 등록 완료!") > warn, out);
    assertEquals(new BigDecimal("1000.00"), only().price());
  }

  @Test
  void updateMissingIdSaysNotFound() {
    String out = run("2\n999\n5\n");
    assertTrue(out.contains("찾을 수 없습니다"), out);
    assertFalse(out.contains("완료"), out);
  }

  @Test
  void eofExitsCleanly() {
    String out = run("");
    assertTrue(out.contains("메뉴 선택: "), out);
  }

  // ---- 표에 없는 경계 사례 ----

  @Test
  void updateChangesPriceAndStock() {
    int id = service.create(new ProductDraft("텀블러", null, BigDecimal.TEN, 10, null, 10, 3)).id();
    String out = run("2\n" + id + "\n19,900\n７\n5\n");
    assertTrue(out.contains("상품 정보 수정 완료!"), out);
    Product p = only();
    assertEquals(new BigDecimal("19900.00"), p.price());
    assertEquals(7, p.stock());
  }

  @Test
  void deleteFlowAndMissingDelete() {
    int id = service.create(new ProductDraft("텀블러", null, BigDecimal.TEN, 10, null, 10, 3)).id();
    String out = run("3\n" + id + "\n3\n" + id + "\n5\n");
    assertEquals(out.indexOf("상품 삭제 완료!"), out.lastIndexOf("상품 삭제 완료!"), out);
    assertTrue(out.contains("찾을 수 없습니다"), out);
    assertTrue(service.search(ProductQuery.all()).isEmpty());
  }

  @Test
  void deleteReferencedShowsReason() throws SQLException {
    int id = service.create(new ProductDraft("텀블러", null, BigDecimal.TEN, 10, null, 10, 3)).id();
    try (Connection c = provider.get();
        PreparedStatement ps =
            c.prepareStatement(
                "INSERT INTO stock_ins(product_id, quantity, status, created_at)"
                    + " VALUES (?, 5, 'PLANNED', NOW())")) {
      ps.setInt(1, id);
      ps.executeUpdate();
    }
    String out = run("3\n" + id + "\n5\n");
    assertFalse(out.contains("상품 삭제 완료!"), out);
    assertTrue(out.contains("삭제할 수 없습니다"), out);
  }

  @Test
  void wrongMenuAndBlankNameReprompt() {
    String out = run("9\nabc\n1\n  \n펜\n\n-1\n500\n-3\n2\n5\n");
    assertTrue(out.contains("잘못된 입력입니다. 다시 선택하세요."), out);
    assertTrue(out.contains("입력해 주세요"), out);
    assertTrue(out.contains("상품 등록 완료!"), out);
    Product p = only();
    assertEquals("펜", p.name());
    assertEquals(2, p.stock());
  }

  @Test
  void searchWithNoResult() {
    String out = run("4\n없는상품\n5\n");
    assertTrue(out.contains("검색 결과가 없습니다"), out);
  }

  @Test
  void eofInsidePromptExitsCleanly() {
    String out = run("1\n텀블러\n");
    assertFalse(out.contains("완료"), out);
    assertTrue(service.search(ProductQuery.all()).isEmpty());
  }

  /** MySQL이 꺼져 있어도 콘솔이 한국어 메시지를 보여 주고 계속 동작합니다. */
  @Test
  void databaseDownShowsMessageAndContinues() {
    Clock clock = () -> LocalDateTime.of(2026, 12, 11, 9, 0);
    ConnectionProvider down =
        () -> java.sql.DriverManager.getConnection("jdbc:mysql://127.0.0.1:1/x", "u", "p");
    service =
        new ProductServiceImpl(
            new Tx(down), new JdbcProductDao(clock), new JdbcCategoryDao(clock), new EventBus());
    String out = run("4\n텀\n5\n");
    assertTrue(out.contains("데이터베이스에 연결할 수 없습니다"), out);
    assertTrue(out.contains("프로그램 종료."), out);
  }
}
