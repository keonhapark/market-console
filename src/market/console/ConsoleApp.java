package market.console;

import java.io.InputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Scanner;
import java.util.function.Function;
import market.domain.Product;
import market.domain.ProductDraft;
import market.error.AppException;
import market.service.ProductService;
import market.util.Inputs;

/**
 * 원본 과제(LAB02)의 콘솔 메뉴 1~4와 종료를 그대로 유지하는 콘솔 화면입니다. DB 접근은 ProductService를 거칩니다.
 *
 * <p>원본과 달라진 점: 숫자 칸에 문자를 넣으면 종료하지 않고 다시 묻습니다. 없는 ID는 "완료" 대신 찾을 수 없다고 알립니다. 오류는 스택 트레이스가 아니라 한국어
 * 메시지로 보여 줍니다. 입력이 끝나면(EOF) 조용히 종료합니다.
 */
public final class ConsoleApp {
  /** 콘솔에서 등록하는 상품의 안전재고(스키마 기본값과 같음). */
  private static final int DEFAULT_SAFETY_STOCK = 10;

  /** 콘솔에서 등록하는 상품의 입고 소요일(스키마 기본값과 같음). */
  private static final int DEFAULT_LEAD_TIME_DAYS = 3;

  private final ProductService products;
  private final Scanner in;
  private final PrintStream out;

  /**
   * 콘솔을 만듭니다.
   *
   * @param products 상품 서비스
   * @param in 입력(UTF-8)
   * @param out 출력
   */
  public ConsoleApp(ProductService products, InputStream in, PrintStream out) {
    this.products = products;
    this.in = new Scanner(in, StandardCharsets.UTF_8);
    this.out = out;
  }

  /** 종료를 고르거나 입력이 끝날 때까지 메뉴를 반복합니다. */
  public void run() {
    try {
      loop();
    } catch (InputClosed e) {
      out.println();
    }
  }

  private void loop() {
    while (true) {
      out.println("\n===== 쇼핑몰 상품 관리 시스템 =====");
      out.println("1. 상품 등록");
      out.println("2. 상품 정보 수정");
      out.println("3. 상품 삭제");
      out.println("4. 상품 검색");
      out.println("5. 종료");
      out.print("메뉴 선택: ");
      String choice = readLine().strip();
      try {
        switch (choice) {
          case "1" -> addProduct();
          case "2" -> updateProduct();
          case "3" -> deleteProduct();
          case "4" -> searchProduct();
          case "5" -> {
            out.println("프로그램 종료.");
            return;
          }
          default -> out.println("잘못된 입력입니다. 다시 선택하세요.");
        }
      } catch (AppException e) {
        // 검증·없음·충돌·DB 연결 오류 모두 한국어 메시지만 보여 주고 메뉴로 돌아갑니다.
        out.println(e.getMessage());
      }
    }
  }

  private void addProduct() {
    out.println("\n[ 상품 등록 ]");
    String name = ask("상품명: ", raw -> Inputs.requireText("상품명", raw, 100));
    String description = ask("설명: ", raw -> Inputs.optionalText("설명", raw, 2000));
    BigDecimal price = ask("가격: ", raw -> Inputs.parseMoney("가격", raw));
    int stock = ask("재고 수량: ", raw -> Inputs.parseQuantity("재고 수량", raw));
    products.create(
        new ProductDraft(
            name, description, price, stock, null, DEFAULT_SAFETY_STOCK, DEFAULT_LEAD_TIME_DAYS));
    out.println("상품 등록 완료!");
  }

  private void updateProduct() {
    int id = ask("\n[ 수정할 상품 ID 입력 ]: ", raw -> Inputs.parseId("상품 ID", raw));
    // 원본은 없는 ID에도 "완료"를 출력했습니다. 먼저 조회해 없으면 NotFoundException 메시지를 보여 줍니다.
    Product current = products.get(id);
    out.println("현재 가격: " + current.price().toPlainString() + ", 현재 재고: " + current.stock());
    BigDecimal price = ask("새 가격: ", raw -> Inputs.parseMoney("가격", raw));
    int stock = ask("새 재고 수량: ", raw -> Inputs.parseQuantity("재고 수량", raw));
    // 읽은 재고를 함께 넘겨, 그사이 주문·입고로 재고가 바뀌었으면 덮어쓰지 않고 알립니다.
    products.updatePriceAndStock(id, price, current.stock(), stock);
    out.println("상품 정보 수정 완료!");
  }

  private void deleteProduct() {
    int id = ask("\n[ 삭제할 상품 ID 입력 ]: ", raw -> Inputs.parseId("상품 ID", raw));
    products.delete(id);
    out.println("상품 삭제 완료!");
  }

  private void searchProduct() {
    out.print("\n[ 검색할 상품명 입력 ]: ");
    List<Product> found = products.searchByName(readLine());
    if (found.isEmpty()) {
      out.println("검색 결과가 없습니다.");
    }
    for (Product p : found) {
      out.println(
          "ID: "
              + p.id()
              + ", 이름: "
              + p.name()
              + ", 가격: "
              + p.price().toPlainString()
              + ", 재고: "
              + p.stock());
    }
  }

  /** 올바른 값이 들어올 때까지 같은 질문을 반복합니다. 검증 오류 메시지를 보여 준 뒤 다시 묻습니다. */
  private <T> T ask(String prompt, Function<String, T> parse) {
    while (true) {
      out.print(prompt);
      String raw = readLine();
      try {
        return parse.apply(raw);
      } catch (AppException e) {
        out.println(e.getMessage());
      }
    }
  }

  private String readLine() {
    if (!in.hasNextLine()) {
      throw new InputClosed();
    }
    return in.nextLine();
  }

  /** 입력 스트림이 끝났음을 메뉴 반복 밖으로 알리는 내부 신호입니다. */
  private static final class InputClosed extends RuntimeException {
    private static final long serialVersionUID = 1L;

    InputClosed() {
      super(null, null, false, false);
    }
  }
}
