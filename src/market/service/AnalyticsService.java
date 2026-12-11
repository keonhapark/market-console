package market.service;

import java.util.List;
import market.domain.DailySales;
import market.domain.DashboardKpi;

/** 대시보드 지표(A05). */
public interface AnalyticsService {
  /** 오늘 기준 핵심 지표를 돌려줍니다. */
  DashboardKpi kpi();

  /** 오늘을 포함한 최근 days일의 일별 매출을 돌려줍니다. */
  List<DailySales> daily(int days);
}
