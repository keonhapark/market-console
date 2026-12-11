package market.ui.pages.forecast;

import java.awt.Component;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.AbstractButton;
import market.app.AppContext;
import market.domain.StockForecast;
import market.ui.components.ConfirmDialog;
import market.ui.components.Toast;
import market.ui.components.Ui;

/** 추천 수량을 입고 예정으로 등록하는 흐름입니다(확인 → 백그라운드 등록 → 알림). 대시보드와 재고 예측 화면이 함께 씁니다. */
public final class StockInRegistration {
  private static final int NAMES_SHOWN = 3;

  private StockInRegistration() {}

  /**
   * 추천 수량이 있는 항목을 확인한 뒤 입고 예정으로 등록합니다. EDT에서 부릅니다.
   *
   * @param anchor 대화상자와 알림의 기준 컴포넌트
   * @param ctx 서비스 조립
   * @param rows 대상 행(추천 수량이 0인 행은 뺌)
   * @param button 등록 중에 잠글 버튼(null 가능)
   */
  public static void confirmAndPlan(
      Component anchor, AppContext ctx, List<StockForecast> rows, AbstractButton button) {
    List<StockForecast> targets = ForecastRows.orderable(rows);
    if (targets.isEmpty()) {
      Toast.info(anchor, "추천 수량이 있는 상품이 없습니다");
      return;
    }
    if (!ConfirmDialog.confirm(anchor, "입고 예정 등록", message(targets), "등록", false)) {
      return;
    }
    setEnabled(button, false);
    Ui.async(
        () -> ctx.stockIns().planAll(targets),
        n -> {
          setEnabled(button, true);
          Toast.success(anchor, n + "건을 입고 예정으로 등록했습니다");
        },
        e -> setEnabled(button, true));
  }

  /** 확인 대화상자 문구입니다. 앞의 몇 개 이름과 총수량을 알려 줍니다. */
  static String message(List<StockForecast> targets) {
    String names =
        targets.stream()
            .limit(NAMES_SHOWN)
            .map(StockForecast::productName)
            .collect(Collectors.joining(", "));
    if (targets.size() > NAMES_SHOWN) {
      names += " 외 " + (targets.size() - NAMES_SHOWN) + "개";
    }
    long total = targets.stream().mapToLong(StockForecast::recommendedQty).sum();
    return String.format("%s 상품을 총 %,d개 입고 예정으로 등록합니다.", names, total);
  }

  private static void setEnabled(AbstractButton button, boolean on) {
    if (button != null) {
      button.setEnabled(on);
    }
  }
}
