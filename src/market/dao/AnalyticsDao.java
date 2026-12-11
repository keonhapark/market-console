package market.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import market.domain.CustomerSegment;
import market.domain.DailySales;
import market.domain.DashboardKpi;

/** 대시보드·예측·등급용 집계 쿼리(A05, C1, C4). 취소 주문은 제외합니다. 모든 메서드는 호출자가 준 연결을 쓰고 닫지 않습니다. */
public interface AnalyticsDao {
  /**
   * 오늘·어제 매출과 주문 수, 평균 주문 금액, 안전 재고 미달 상품 수를 계산합니다.
   *
   * @throws SQLException DB 오류
   */
  DashboardKpi kpi(Connection c, LocalDate today) throws SQLException;

  /**
   * 기간의 일별 매출을 돌려줍니다. 매출이 없는 날도 0으로 채웁니다.
   *
   * @throws SQLException DB 오류
   */
  List<DailySales> daily(Connection c, LocalDate from, LocalDate to) throws SQLException;

  /**
   * 오늘 이전 windowDays일의 상품별 하루 평균 판매량을 돌려줍니다. 판매가 없는 상품은 맵에 없습니다.
   *
   * @throws SQLException DB 오류
   */
  Map<Integer, Double> avgDailySales(Connection c, LocalDate today, int windowDays)
      throws SQLException;

  /**
   * 상품별 예정 입고 수량 합계를 돌려줍니다.
   *
   * @throws SQLException DB 오류
   */
  Map<Integer, Integer> plannedIncoming(Connection c) throws SQLException;

  /**
   * 최근 windowDays일 주문이 있는 고객의 RFM 점수(NTILE 5)를 계산합니다. segment는 null입니다.
   *
   * @throws SQLException DB 오류
   */
  List<CustomerSegment> rfm(Connection c, LocalDate today, int windowDays) throws SQLException;
}
