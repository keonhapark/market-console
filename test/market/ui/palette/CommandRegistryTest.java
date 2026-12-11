package market.ui.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** 명령 등록부 테스트. */
class CommandRegistryTest {
  private static Command cmd(String id) {
    return new Command(id, "제목 " + id, "", "icon", () -> {});
  }

  @Test
  void keepsInsertionOrder() {
    CommandRegistry r = new CommandRegistry();
    r.add(cmd("b"));
    r.add(cmd("a"));
    assertEquals("b", r.all().get(0).id());
    assertEquals("a", r.all().get(1).id());
  }

  @Test
  void rejectsDuplicateId() {
    CommandRegistry r = new CommandRegistry();
    r.add(cmd("a"));
    assertThrows(IllegalArgumentException.class, () -> r.add(cmd("a")));
  }

  @Test
  void allIsSnapshot() {
    CommandRegistry r = new CommandRegistry();
    r.add(cmd("a"));
    var snapshot = r.all();
    r.add(cmd("b"));
    assertEquals(1, snapshot.size());
    assertThrows(UnsupportedOperationException.class, () -> snapshot.add(cmd("c")));
  }

  @Test
  void commandRequiresIdTitleAndAction() {
    assertThrows(NullPointerException.class, () -> new Command(null, "t", "", "i", () -> {}));
    assertThrows(NullPointerException.class, () -> new Command("i", null, "", "i", () -> {}));
    assertThrows(NullPointerException.class, () -> new Command("i", "t", "", "i", null));
  }
}
