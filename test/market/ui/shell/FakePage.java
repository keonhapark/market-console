package market.ui.shell;

import javax.swing.JComponent;
import javax.swing.JLabel;

/** 테스트용 화면입니다. onShow·onHide 호출 횟수를 셉니다. */
final class FakePage implements Page {
  final String id;
  final NavGroup group;
  final JLabel view;
  int shown;
  int hidden;

  FakePage(String id, NavGroup group) {
    this.id = id;
    this.group = group;
    this.view = new JLabel(id);
  }

  @Override
  public String id() {
    return id;
  }

  @Override
  public String title() {
    return "화면 " + id;
  }

  @Override
  public String icon() {
    return "package";
  }

  @Override
  public NavGroup group() {
    return group;
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void onShow() {
    shown++;
  }

  @Override
  public void onHide() {
    hidden++;
  }
}
