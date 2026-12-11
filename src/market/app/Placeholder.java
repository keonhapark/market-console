package market.app;

import java.lang.reflect.Proxy;

/** 아직 구현이 없는 서비스 자리를 채웁니다. 호출하면 UnsupportedOperationException을 던집니다. */
final class Placeholder {
  private Placeholder() {}

  /**
   * 인터페이스의 자리표시자를 만듭니다.
   *
   * @param type 서비스 인터페이스
   * @param <T> 서비스 타입
   * @return 모든 메서드가 예외를 던지는 구현
   */
  static <T> T of(Class<T> type) {
    Object proxy =
        Proxy.newProxyInstance(
            type.getClassLoader(), // NOPMD: 프록시는 인터페이스 자신의 로더로 만듭니다
            new Class<?>[] {type},
            (self, method, args) -> {
              if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                  case "toString" -> "Placeholder[" + type.getSimpleName() + "]";
                  case "hashCode" -> System.identityHashCode(self);
                  case "equals" -> self == args[0]; // NOPMD: 프록시는 동일 객체일 때만 같습니다
                  default -> throw new UnsupportedOperationException(method.getName());
                };
              }
              throw new UnsupportedOperationException(
                  type.getSimpleName() + "." + method.getName() + "은(는) 아직 구현되지 않았습니다");
            });
    return type.cast(proxy);
  }
}
