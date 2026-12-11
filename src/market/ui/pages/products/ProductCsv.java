package market.ui.pages.products;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import market.domain.Product;
import market.error.AppException;
import market.util.CsvColumn;
import market.util.CsvExporter;

/** 상품 목록의 CSV 저장(A13)입니다. 금액은 계산에 다시 쓸 수 있게 ₩과 쉼표 없이 씁니다. */
final class ProductCsv {
  private static final List<CsvColumn<Product>> COLUMNS =
      List.of(
          new CsvColumn<>("ID", p -> Integer.toString(p.id())),
          new CsvColumn<>("이름", Product::name),
          new CsvColumn<>("카테고리", p -> p.categoryName() == null ? "" : p.categoryName()),
          new CsvColumn<>("가격", p -> p.price().toPlainString()),
          new CsvColumn<>("재고", p -> Integer.toString(p.stock())),
          new CsvColumn<>("안전재고", p -> Integer.toString(p.safetyStock())));

  private ProductCsv() {}

  /** 저장하고 건수를 돌려줍니다. 실패하면 한국어 메시지의 AppException입니다. */
  static int write(Path file, List<Product> rows) {
    try {
      CsvExporter.write(file, rows, COLUMNS);
    } catch (IOException e) {
      throw new AppException("CSV 파일을 저장하지 못했습니다. 저장 위치와 권한을 확인해 주세요", e);
    }
    return rows.size();
  }
}
