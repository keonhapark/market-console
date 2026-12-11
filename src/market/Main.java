package market;

/** 마켓 콘솔 진입점. 실제 시작 흐름은 Task C5에서 완성합니다. */
public final class Main {
  /** 앱 버전 문자열. */
  public static final String VERSION = "0.1.0";

  private Main() {}

  /**
   * 프로그램을 시작합니다.
   *
   * @param args 실행 인자("console"이면 콘솔 모드)
   */
  public static void main(String[] args) {
    System.err.println("Market Console " + VERSION);
  }
}
