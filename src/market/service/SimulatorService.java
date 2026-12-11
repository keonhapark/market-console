package market.service;

import java.util.function.Consumer;
import market.domain.SimEvent;

/** 실시간 주문 시뮬레이터(C2). 가상 고객이 배경 스레드에서 실제 주문 서비스로 주문합니다. */
public interface SimulatorService {
  /** 분당 주문 수로 시작합니다. 이미 돌고 있으면 속도만 바꿉니다. */
  void start(int ordersPerMinute);

  /** 멈춥니다. 2초 안에 끝납니다. */
  void stop();

  /** 돌고 있는지 돌려줍니다. */
  boolean isRunning();

  /** 분당 주문 수를 바꿉니다. */
  void setRate(int ordersPerMinute);

  /** 이벤트 구독자를 추가하고, 실행하면 해제되는 Runnable을 돌려줍니다. 배경 스레드에서 호출됩니다. */
  Runnable addListener(Consumer<SimEvent> l);
}
