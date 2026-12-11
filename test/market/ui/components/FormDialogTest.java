package market.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import market.error.DataAccessException;
import org.junit.jupiter.api.Test;

class FormDialogTest {

  /** 저장 작업이 끝나 EDT에 결과가 반영될 때까지 기다립니다. */
  private static void awaitIdle(FormDialog<?> d) throws Exception {
    long end = System.currentTimeMillis() + 5000;
    boolean[] busy = {true};
    while (busy[0] && System.currentTimeMillis() < end) {
      Thread.sleep(10);
      SwingUtilities.invokeAndWait(() -> busy[0] = d.isBusy());
    }
    assertFalse(busy[0], "저장이 5초 안에 끝나야 합니다");
  }

  @Test
  void validationErrorStaysOpenAndMarksField() throws Exception {
    AtomicReference<FormDialog<BigDecimal>> ref = new AtomicReference<>();
    AtomicReference<MoneyField> price = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      MoneyField m = new MoneyField("price");
      m.setText("abc");
      FormDialog<BigDecimal> d = new FormDialog<>("상품 추가", "저장", f -> m.value());
      d.add(new FormField("name", "이름", new JTextField()));
      d.add(new FormField("price", "가격", m));
      price.set(m);
      ref.set(d);
      d.submit();
    });
    awaitIdle(ref.get());
    SwingUtilities.invokeAndWait(() -> {
      FormDialog<BigDecimal> d = ref.get();
      assertNotNull(d.field("price").orElseThrow().error());
      assertNull(d.field("name").orElseThrow().error());
      assertNull(d.formError());
      // 고쳐서 다시 저장하면 오류 표시가 지워집니다.
      price.get().setText("12,000");
      d.submit();
    });
    awaitIdle(ref.get());
    SwingUtilities.invokeAndWait(() -> assertNull(ref.get().field("price").orElseThrow().error()));
  }

  @Test
  void inputsLockedWhileSavingAndVoidResultCountsAsSaved() throws Exception {
    java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
    AtomicReference<FormDialog<Void>> ref = new AtomicReference<>();
    AtomicReference<JTextField> name = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      JTextField n = new JTextField("사과");
      FormDialog<Void> d =
          new FormDialog<>(
              "상품 추가",
              "저장",
              f -> {
                try {
                  release.await();
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                }
                return null;
              });
      d.add(new FormField("name", "이름", n));
      name.set(n);
      ref.set(d);
      d.submit();
      org.junit.jupiter.api.Assertions.assertTrue(d.isBusy());
      assertFalse(n.isEnabled());
    });
    release.countDown();
    awaitIdle(ref.get());
    SwingUtilities.invokeAndWait(() -> {
      org.junit.jupiter.api.Assertions.assertTrue(name.get().isEnabled());
      org.junit.jupiter.api.Assertions.assertTrue(ref.get().wasSaved());
    });
  }

  @Test
  void otherFailureShowsFormError() throws Exception {
    AtomicReference<FormDialog<Void>> ref = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      FormDialog<Void> d =
          new FormDialog<>(
              "상품 추가",
              "저장",
              f -> {
                throw new DataAccessException("데이터베이스에 연결할 수 없습니다", null);
              });
      ref.set(d);
      d.submit();
    });
    awaitIdle(ref.get());
    SwingUtilities.invokeAndWait(() -> assertEquals("데이터베이스에 연결할 수 없습니다", ref.get().formError()));
  }
}
