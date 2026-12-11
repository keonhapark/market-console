package market.ui.pages;

import market.app.AppContext;
import market.ui.components.Toast;
import market.ui.pages.categories.CategoriesPage;
import market.ui.pages.dashboard.DashboardPage;
import market.ui.pages.products.ProductsPage;
import market.ui.pages.stats.StatsPage;
import market.ui.shell.PageRegistry;

/** 모든 화면을 셸에 등록합니다. 기능 워커는 자기 화면을 여기에 한 줄씩 더합니다. */
public final class Pages {

  private Pages() {}

  /**
   * 화면들을 등록합니다. 같은 묶음 안에서는 등록 순서가 사이드바 순서입니다.
   *
   * @param r 등록부
   * @param ctx 서비스 조립
   */
  public static void registerAll(PageRegistry r, AppContext ctx) {
    r.register(new DashboardPage(ctx));
    ProductsPage products = new ProductsPage(ctx);
    r.register(products);
    r.register(
        new CategoriesPage(
            ctx,
            c -> {
              products.filterByCategory(c.id());
              Toast.info(null, "상품 화면에 '" + c.name() + "' 필터를 적용했습니다");
            }));
    r.register(new StatsPage(ctx));
  }
}
