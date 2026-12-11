package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import java.util.stream.Collectors;
import market.TestDb;
import market.app.AppContext;
import market.db.ConnectionProvider;
import market.db.SeedLoader;
import market.domain.CustomerSegment;
import market.domain.Segment;
import market.domain.SegmentSummary;
import market.util.Clock;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 시드 데이터와 실제 NTILE 쿼리(JdbcAnalyticsDao)를 AppContext 조립 그대로 확인하는 통합 테스트입니다. */
@Tag("db")
class SegmentSeedIntegrationTest {

  @Test
  void seedDataGivesAllFiveSegmentsAndSharesSumToOne() {
    ConnectionProvider p = TestDb.fresh();
    new SeedLoader(p).seedIfEmpty();
    SegmentService service = new AppContext(p, Clock.system()).segments();
    assertEquals(
        EnumSet.allOf(Segment.class),
        service.segments().stream().map(CustomerSegment::segment).collect(Collectors.toSet()));
    assertEquals(
        1.0, service.summary().stream().mapToDouble(SegmentSummary::revenueShare).sum(), 0.001);
  }
}
