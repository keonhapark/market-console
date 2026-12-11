package market.ui.palette;

import java.util.ArrayList;
import java.util.List;

/** 팔레트 명령 등록부입니다. 셸이 화면마다 "이동: <제목>" 명령을 등록하고, 검색은 백그라운드 스레드에서 읽으므로 동기화합니다. */
public final class CommandRegistry {
  private final List<Command> commands = new ArrayList<>();

  /**
   * 명령을 등록합니다.
   *
   * @param command 명령
   * @throws IllegalArgumentException 같은 ID가 이미 있을 때
   */
  public synchronized void add(Command command) {
    for (Command c : commands) {
      if (c.id().equals(command.id())) {
        throw new IllegalArgumentException("이미 등록된 명령 ID입니다: " + command.id());
      }
    }
    commands.add(command);
  }

  /**
   * 등록 순서대로 모든 명령의 복사본을 돌려줍니다.
   *
   * @return 바꿀 수 없는 명령 목록
   */
  public synchronized List<Command> all() {
    return List.copyOf(commands);
  }
}
