package market.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import market.ui.motion.Animator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KpiCardTest {

  private boolean previous;

  @BeforeEach
  void instant() {
    previous = Animator.isReducedMotion();
    Animator.reducedMotion(true);
  }

  @AfterEach
  void restore() {
    Animator.reducedMotion(previous);
  }

  /** 값을 넣고, 모션 줄이기의 끝 값 반영(EDT 대기열)까지 기다린 뒤 보이는 글자를 돌려줍니다. */
  private static String show(KpiCard k, String formatted, Tone tone) throws Exception {
    SwingUtilities.invokeAndWait(() -> k.setValue(formatted, null, tone));
    AtomicReference<String> out = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> out.set(k.valueText()));
    return out.get();
  }

  @Test
  void keepsFormatAndPlaceholder() throws Exception {
    AtomicReference<KpiCard> ref = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> ref.set(new KpiCard("오늘 매출")));
    KpiCard k = ref.get();
    assertEquals("₩12,840,000", show(k, "₩12,840,000", Tone.SUCCESS));
    assertEquals("—", show(k, "—", Tone.NEUTRAL));
    assertEquals("2026년", show(k, "2026년", Tone.NEUTRAL));
    assertEquals("41.5%", show(k, "41.5%", Tone.NEUTRAL));
    assertEquals("-3건", show(k, "-3건", Tone.DANGER));
    assertEquals("오늘 매출 -3건", k.getAccessibleContext().getAccessibleName());
  }
}
