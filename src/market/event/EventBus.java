package market.event;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 관찰자 패턴의 이벤트 버스입니다. 발행한 스레드에서 동기로 전달하므로 화면 구독자는 invokeLater로 감쌉니다. */
public final class EventBus {
  private static final Logger LOG = Logger.getLogger(EventBus.class.getName());

  /** 구독 한 건. 전달 중에 해제돼도 안전하도록 복사-쓰기 목록에 둡니다. */
  private record Subscription(Class<? extends AppEvent> type, Consumer<AppEvent> handler) {}

  private final List<Subscription> subs = new CopyOnWriteArrayList<>();

  /**
   * 이벤트 종류를 구독합니다.
   *
   * @param type 받을 이벤트 클래스
   * @param handler 처리기
   * @param <E> 이벤트 타입
   * @return 실행하면 구독이 해제되는 Runnable
   */
  public <E extends AppEvent> Runnable subscribe(Class<E> type, Consumer<E> handler) {
    Subscription s = new Subscription(type, e -> handler.accept(type.cast(e)));
    subs.add(s);
    return () -> subs.remove(s);
  }

  /**
   * 이벤트를 발행합니다. 처리기 예외는 로그만 남기고 다음 처리기로 넘어갑니다.
   *
   * @param event 이벤트
   */
  public void publish(AppEvent event) {
    for (Subscription s : subs) {
      if (s.type().isInstance(event)) {
        try {
          s.handler().accept(event);
        } catch (RuntimeException e) {
          LOG.log(Level.WARNING, "이벤트 처리기 오류: " + event, e);
        }
      }
    }
  }
}
