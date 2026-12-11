package market.service.impl;

import java.time.LocalDate;
import java.util.List;
import market.dao.AnalyticsDao;
import market.db.Tx;
import market.domain.DailySales;
import market.domain.DashboardKpi;
import market.error.ValidationException;
import market.event.EventBus;
import market.service.AnalyticsService;
import market.util.Clock;

/** 대시보드 지표(A05) 구현입니다. 읽기 전용이라 이벤트를 발행하지 않습니다. */
public final class AnalyticsServiceImpl implements AnalyticsService {
  /** daily()가 받는 최대 일수입니다. 화면은 14/30/90일과 직전 기간 비교에 씁니다. */
  public static final int MAX_DAYS = 366;

  private final Tx tx;
  private final AnalyticsDao dao;
  private final Clock clock;

  /**
   * 서비스를 만듭니다.
   *
   * @param tx 트랜잭션 템플릿
   * @param dao 집계 DAO
   * @param bus 이벤트 버스(읽기 전용 서비스라 쓰지 않지만 생성자 규약을 맞춥니다)
   * @param clock 오늘 날짜를 정하는 시계
   */
  public AnalyticsServiceImpl(Tx tx, AnalyticsDao dao, EventBus bus, Clock clock) {
    this.tx = tx;
    this.dao = dao;
    this.clock = clock;
  }

  @Override
  public DashboardKpi kpi() {
    LocalDate today = clock.today();
    return tx.read(c -> dao.kpi(c, today));
  }

  @Override
  public List<DailySales> daily(int days) {
    if (days < 1 || days > MAX_DAYS) {
      throw new ValidationException("days", "기간은 1일부터 " + MAX_DAYS + "일까지 볼 수 있습니다");
    }
    LocalDate today = clock.today();
    LocalDate from = today.minusDays(days - 1L);
    return tx.read(c -> dao.daily(c, from, today));
  }
}
