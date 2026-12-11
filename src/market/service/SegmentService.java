package market.service;

import java.util.List;
import market.domain.CustomerSegment;
import market.domain.SegmentSummary;

/** 고객 등급 분석(C4). */
public interface SegmentService {
  /** RFM을 계산하는 기간(일). */
  int WINDOW_DAYS = 180;

  /** 고객별 RFM 점수와 등급을 돌려줍니다. */
  List<CustomerSegment> segments();

  /** 등급별 고객 수와 매출 비중을 돌려줍니다. */
  List<SegmentSummary> summary();
}
