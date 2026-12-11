package market.ui.pages.products;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import market.TestDb;
import market.app.AppContext;
import market.db.ConnectionProvider;
import market.domain.Product;
import market.domain.ProductDraft;
import market.ui.components.FormDialog;
import market.ui.theme.Theme;
import market.ui.theme.ThemeMode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("db")
class ProductsPageTest {
  private ConnectionProvider provider;
  private AppContext ctx;

  @BeforeAll
  static void theme() {
    System.setProperty("java.awt.headless", "true");
    Theme.install(ThemeMode.LIGHT, Theme.DEFAULT_SEED);
  }

  @BeforeEach
  void setUp() {
    provider = TestDb.fresh();
    ctx = new AppContext(provider, () -> LocalDateTime.of(2026, 12, 11, 9, 0));
  }

  private Product add(String name, String price, int stock) {
    return ctx.products()
        .create(new ProductDraft(name, null, new BigDecimal(price), stock, null, 10, 3));
  }

  private static <T> T onEdt(java.util.function.Supplier<T> s) throws Exception {
    Object[] box = new Object[1];
    SwingUtilities.invokeAndWait(() -> box[0] = s.get());
    @SuppressWarnings("unchecked")
    T result = (T) box[0];
    return result;
  }

  private static void await(BooleanSupplier condition) throws Exception {
    for (int i = 0; i < 500; i++) {
      if (onEdt(condition::getAsBoolean)) {
        return;
      }
      Thread.sleep(10);
    }
    fail("시간 안에 조건이 맞지 않았습니다");
  }

  @Test
  void showsRowsAndRefreshesOnEventUntilHidden() throws Exception {
    add("텀블러", "24500", 10);
    ProductsPage page = onEdt(() -> new ProductsPage(ctx));
    SwingUtilities.invokeAndWait(page::onShow);
    await(() -> page.table().rows().size() == 1);
    add("머그컵", "9000", 3);
    await(() -> page.table().rows().size() == 2);
    SwingUtilities.invokeAndWait(page::onHide);
    add("볼펜", "1000", 3);
    Thread.sleep(300);
    assertEquals(2, onEdt(() -> page.table().rows().size()));
  }

  @Test
  void databaseDownShowsRetryState() throws Exception {
    AtomicBoolean down = new AtomicBoolean(true);
    ConnectionProvider flaky =
        () -> {
          if (down.get()) {
            return DriverManager.getConnection("jdbc:mysql://127.0.0.1:1/x", "u", "p");
          }
          return provider.get();
        };
    ctx = new AppContext(flaky, () -> LocalDateTime.of(2026, 12, 11, 9, 0));
    ProductsPage page = onEdt(() -> new ProductsPage(ctx));
    SwingUtilities.invokeAndWait(page::onShow);
    await(page::showingError);
    down.set(false);
    SwingUtilities.invokeAndWait(page::reload);
    await(() -> !page.showingError());
    SwingUtilities.invokeAndWait(page::onHide);
  }

  @Test
  void priceFormReportsConflictWhenStockChanged() throws Exception {
    Product read = add("텀블러", "24500", 10);
    try (Connection c = provider.get();
        PreparedStatement ps = c.prepareStatement("UPDATE products SET stock = 7")) {
      ps.executeUpdate();
    } catch (SQLException e) {
      throw new IllegalStateException(e);
    }
    FormDialog<Boolean> d = onEdt(() -> ProductForm.priceAndStock(ctx.products(), read));
    SwingUtilities.invokeAndWait(d::submit);
    await(() -> !d.isBusy());
    assertTrue(d.wasSaved());
    assertEquals(7, ctx.products().get(read.id()).stock());
  }

  @Test
  void createFormPutsErrorUnderField() throws Exception {
    FormDialog<Boolean> d = onEdt(() -> ProductForm.create(ctx.products(), List.of()));
    SwingUtilities.invokeAndWait(d::submit);
    await(() -> !d.isBusy());
    assertFalse(d.wasSaved());
    String error = onEdt(() -> d.field("price").orElseThrow().error());
    assertTrue(error.startsWith("가격"), error);
  }

  @Test
  void detailsFormKeepsCurrentPriceAndStock() throws Exception {
    Product read = add("텀블러", "24500", 10);
    ctx.products().updatePriceAndStock(read.id(), new BigDecimal("19900"), 10, 4);
    FormDialog<Boolean> d = onEdt(() -> ProductForm.details(ctx.products(), read, List.of()));
    SwingUtilities.invokeAndWait(d::submit);
    await(() -> !d.isBusy());
    assertTrue(d.wasSaved());
    Product now = ctx.products().get(read.id());
    assertEquals(4, now.stock());
    assertEquals(new BigDecimal("19900.00"), now.price());
  }

  @Test
  void bulkDeleteContinuesPastReferencedProduct() throws Exception {
    Product used = add("입고된 상품", "1000", 1);
    Product free = add("지울 상품", "1000", 1);
    try (Connection c = provider.get();
        PreparedStatement ps =
            c.prepareStatement(
                "INSERT INTO stock_ins(product_id, quantity, status, created_at)"
                    + " VALUES (?, 1, 'PLANNED', NOW())")) {
      ps.setInt(1, used.id());
      ps.executeUpdate();
    }
    ProductsPage page = onEdt(() -> new ProductsPage(ctx));
    ProductsPage.DeleteResult result = page.deleteEach(List.of(used, free));
    assertEquals(1, result.deleted());
    assertEquals(1, result.failed());
    assertTrue(result.reason().contains("삭제할 수 없습니다"), result.reason());
  }

  @Test
  void csvHasPlainNumbers(@TempDir Path dir) throws IOException {
    add("=위험,이름", "19.99", 2);
    Path file = dir.resolve("p.csv");
    int n = ProductCsv.write(file, ctx.products().searchByName(null));
    assertEquals(1, n);
    String text = Files.readString(file, StandardCharsets.UTF_8);
    assertTrue(text.contains("ID,이름,카테고리,가격,재고,안전재고"), text);
    assertTrue(text.contains("\"'=위험,이름\",,19.99,2,10"), text);
  }

  @Test
  void categoryArgumentFiltersProducts() throws Exception {
    int kitchen = ctx.categories().create("주방").id();
    ctx.products().create(new ProductDraft("텀블러", null, BigDecimal.TEN, 1, kitchen, 10, 3));
    add("볼펜", "1000", 1);
    ProductsPage page = onEdt(() -> new ProductsPage(ctx));
    SwingUtilities.invokeAndWait(() -> {
      page.onArgument(kitchen);
      page.onShow();
    });
    await(() -> page.table().rows().size() == 1);
    assertEquals("텀블러", onEdt(() -> page.table().rows().get(0).name()));
    SwingUtilities.invokeAndWait(page::onHide);
  }
}
