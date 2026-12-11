package market.ui.pages;

import market.app.AppContext;
import market.app.Preferences;
import market.ui.pages.categories.CategoriesPage;
import market.ui.pages.customers.CustomersPage;
import market.ui.pages.dashboard.DashboardPage;
import market.ui.pages.forecast.ForecastPage;
import market.ui.pages.orders.OrdersPage;
import market.ui.pages.products.ProductsPage;
import market.ui.pages.sales.SalesHistoryPage;
import market.ui.pages.segments.SegmentsPage;
import market.ui.pages.settings.SettingsPage;
import market.ui.pages.simulator.SimulatorPage;
import market.ui.pages.stats.StatsPage;
import market.ui.pages.stockins.StockInsPage;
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
    r.register(new ProductsPage(ctx));
    r.register(new CategoriesPage(ctx));
    r.register(new StatsPage(ctx));
    r.register(new CustomersPage(ctx));
    r.register(new SegmentsPage(ctx));
    r.register(new ForecastPage(ctx));
    r.register(new OrdersPage(ctx));
    r.register(new StockInsPage(ctx));
    r.register(new SimulatorPage(ctx));
    r.register(new SalesHistoryPage(ctx));
    r.register(new SettingsPage(new Preferences(), ctx.auth(), ctx::reseedDemoData));
  }
}
