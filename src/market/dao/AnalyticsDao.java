package market.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
   * 상품별 하루 평균 판매량(취소 제외)을 돌려줍니다. 판매가 없는 상품은 맵에 없습니다.
   *
   * <p>일평균 = (어제까지 windowDays일 판매 + 오늘 0시부터 now까지 판매) ÷ (windowDays + 오늘 경과 비율). 오늘 경과 비율은 now의
   * 0시부터 지난 초 ÷ 86400이라 분모는 자정에도 windowDays 이상입니다({@link market.util.SalesWindow}). now보다 뒤 시각의 주문은
   * 넣지 않습니다.
   *
   * @param now 지금(Clock 값)
   * @throws SQLException DB 오류
   */
  Map<Integer, Double> avgDailySales(Connection c, LocalDateTime now, int windowDays)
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
   * <p>R·F·M과 주문 수·금액·마지막 주문 시각은 windowDays일 기간(오늘 포함) 안의 취소 아닌 주문으로 계산합니다. 반면 firstOrderAt은 기간과
   * 상관없이 그 고객의 전체 기간 첫 주문(취소 제외)입니다. 값이 같은 고객은 같은 점수를 받고, 고객이 5명보다 적으면 최고 점수는 고객 수입니다.
   *
   * @throws SQLException DB 오류
   */
  List<CustomerSegment> rfm(Connection c, LocalDate today, int windowDays) throws SQLException;
}
