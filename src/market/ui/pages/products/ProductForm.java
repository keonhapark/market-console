package market.ui.pages.products;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JTextField;
import market.domain.Category;
import market.domain.Product;
import market.domain.ProductDraft;
import market.error.ConflictException;
import market.service.ProductService;
import market.ui.Formats;
import market.ui.components.FormDialog;
import market.ui.components.FormField;
import market.ui.pages.common.FormInputs;

/**
 * 상품 등록·수정 폼입니다. 저장 결과는 true(저장함) 또는 false(그사이 재고가 바뀌어 저장하지 않음)입니다.
 *
 * <p>폼의 저장 작업은 백그라운드에서 돌기 때문에 콤보 상자 값은 고를 때마다 AtomicReference에 담아 두고 읽습니다.
 */
final class ProductForm {
  private static final int DEFAULT_SAFETY_STOCK = 10;
  private static final int DEFAULT_LEAD_TIME_DAYS = 3;

  private ProductForm() {}

  /** 새 상품 폼입니다. */
  static FormDialog<Boolean> create(ProductService service, List<Category> categories) {
    JTextField name = new JTextField(24);
    JTextField description = new JTextField(24);
    JTextField price = new JTextField(12);
    JTextField stock = new JTextField("0", 8);
    AtomicReference<Integer> category = new AtomicReference<>();
    JComboBox<Choice> categoryBox = categoryBox(categories, null, category);
    JTextField safety = new JTextField(Integer.toString(DEFAULT_SAFETY_STOCK), 8);
    JTextField lead = new JTextField(Integer.toString(DEFAULT_LEAD_TIME_DAYS), 8);
    FormDialog<Boolean> d =
        new FormDialog<>(
            "새 상품",
            "등록",
            f -> {
              service.create(
                  new ProductDraft(
                      name.getText(),
                      description.getText(),
                      FormInputs.money("price", "가격", price.getText()),
                      FormInputs.quantity("stock", "재고", stock.getText()),
                      category.get(),
                      FormInputs.quantity("safetyStock", "안전재고", safety.getText()),
                      FormInputs.quantity("leadTimeDays", "입고 소요일", lead.getText())));
              return true;
            });
    d.add(new FormField("name", "상품명", name));
    d.add(new FormField("description", "설명", description));
    d.add(new FormField("price", "가격", price));
    d.add(new FormField("stock", "재고 수량", stock));
    d.add(new FormField("categoryId", "카테고리", categoryBox));
    d.add(new FormField("safetyStock", "안전재고", safety));
    d.add(new FormField("leadTimeDays", "입고 소요일", lead));
    return d;
  }

  /** 가격·재고 수정 폼(기존 콘솔 2번)입니다. current의 재고를 읽었던 값으로 넘깁니다. */
  static FormDialog<Boolean> priceAndStock(ProductService service, Product current) {
    JTextField price = new JTextField(Formats.amount(current.price()), 12);
    JTextField stock = new JTextField(Integer.toString(current.stock()), 8);
    FormDialog<Boolean> d =
        new FormDialog<>(
            "가격·재고 수정 — " + current.name(),
            "저장",
            f ->
                unlessConflict(() ->
                    service.updatePriceAndStock(
                        current.id(),
                        FormInputs.money("price", "가격", price.getText()),
                        current.stock(),
                        FormInputs.quantity("stock", "재고", stock.getText()))));
    d.add(new FormField("price", "가격", price));
    d.add(new FormField("stock", "재고 수량", stock));
    return d;
  }

  /** 상세 수정 폼(A06)입니다. 가격과 재고는 저장 직전에 다시 읽은 값을 그대로 둡니다. */
  static FormDialog<Boolean> details(
      ProductService service, Product current, List<Category> categories) {
    JTextField name = new JTextField(current.name(), 24);
    JTextField description =
        new JTextField(current.description() == null ? "" : current.description(), 24);
    AtomicReference<Integer> category = new AtomicReference<>(current.categoryId());
    JComboBox<Choice> categoryBox = categoryBox(categories, current.categoryId(), category);
    JTextField safety = new JTextField(Integer.toString(current.safetyStock()), 8);
    JTextField lead = new JTextField(Integer.toString(current.leadTimeDays()), 8);
    FormDialog<Boolean> d =
        new FormDialog<>(
            "상세 수정 — " + current.name(),
            "저장",
            f -> {
              Product now = service.get(current.id());
              return unlessConflict(() ->
                  service.update(
                      now.id(),
                      now.stock(),
                      new ProductDraft(
                          name.getText(),
                          description.getText(),
                          now.price(),
                          now.stock(),
                          category.get(),
                          FormInputs.quantity("safetyStock", "안전재고", safety.getText()),
                          FormInputs.quantity("leadTimeDays", "입고 소요일", lead.getText()))));
            });
    d.add(new FormField("name", "상품명", name));
    d.add(new FormField("description", "설명", description));
    d.add(new FormField("categoryId", "카테고리", categoryBox));
    d.add(new FormField("safetyStock", "안전재고", safety));
    d.add(new FormField("leadTimeDays", "입고 소요일", lead));
    return d;
  }

  private static boolean unlessConflict(Runnable save) {
    try {
      save.run();
      return true;
    } catch (ConflictException e) {
      // 폼을 닫고 화면이 알림을 띄운 뒤 새로 고치도록 결과로 돌려줍니다.
      return false;
    }
  }

  private static JComboBox<Choice> categoryBox(
      List<Category> categories, Integer selected, AtomicReference<Integer> holder) {
    DefaultComboBoxModel<Choice> model = new DefaultComboBoxModel<>();
    model.addElement(new Choice(null, "미분류"));
    categories.forEach(c -> model.addElement(new Choice(c.id(), c.name())));
    JComboBox<Choice> box = new JComboBox<>(model);
    for (int i = 1; i < model.getSize(); i++) {
      if (model.getElementAt(i).id().equals(selected)) {
        box.setSelectedIndex(i);
      }
    }
    box.addActionListener(e -> holder.set(model.getElementAt(box.getSelectedIndex()).id()));
    return box;
  }

  /** 콤보 상자 항목입니다. id가 null이면 카테고리 없음입니다. */
  record Choice(Integer id, String label) {
    @Override
    public String toString() {
      return label;
    }
  }
}
