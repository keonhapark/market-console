package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import market.TestDb;
import market.dao.jdbc.JdbcAnalyticsDao;
import market.dao.jdbc.JdbcProductDao;
import market.db.ConnectionProvider;
import market.db.SeedCatalog;
import market.db.SeedLoader;
import market.db.Tx;
import market.domain.Risk;
import market.domain.StockForecast;
import market.event.EventBus;
import market.service.impl.ForecastServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 가상 데이터(C4)를 실제로 불러온 DB에서 예측이 시드 계획대로 위험 상품을 고르는지 확인합니다. */
@Tag("db")
class ForecastSeedTest {
  @Test
  void seedGivesFiveCriticalAndTwoWarning() {
    ConnectionProvider provider = TestDb.fresh();
    new SeedLoader(provider).seedIfEmpty();
    // 시드의 주문 시각은 불러온 시점의 NOW() 기준이라 시계도 실제 시각을 씁니다.
    Clock clock = Clock.system();
    ForecastService service =
        new ForecastServiceImpl(
            new Tx(provider),
            new JdbcAnalyticsDao(),
            new JdbcProductDao(clock),
            new EventBus(),
            clock);

    List<StockForecast> all = service.forecast();
    Map<Risk, Set<String>> byRisk =
        all.stream()
            .filter(f -> f.risk() == Risk.CRITICAL || f.risk() == Risk.WARNING)
            .collect(
                Collectors.groupingBy(
                    StockForecast::risk,
                    Collectors.mapping(StockForecast::productName, Collectors.toSet())));
    // 시드 계획: 품절 임박 5개(콜드브루 원액 1L, 그릭요거트 6입, 보조배터리 20000mAh, 3겹 화장지 30롤, 선크림 SPF50),
    // 주의 2개(제주 감귤 5kg, 무선 이어폰 프로). 오늘 포함 일평균으로 바꾼 뒤에도 같은 상품이 나옵니다.
    assertEquals(Set.copyOf(SeedCatalog.CRITICAL), byRisk.get(Risk.CRITICAL));
    assertEquals(Set.copyOf(SeedCatalog.WARNING), byRisk.get(Risk.WARNING));
    assertEquals(5, byRisk.get(Risk.CRITICAL).size());
    assertEquals(2, byRisk.get(Risk.WARNING).size());
    assertEquals(Risk.CRITICAL, all.get(0).risk(), "CRITICAL이 맨 앞에 옵니다");
  }
}
