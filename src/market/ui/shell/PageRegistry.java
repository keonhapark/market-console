package market.ui.shell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** 화면 등록부입니다. 등록 순서가 같은 묶음 안의 사이드바 순서입니다. */
public final class PageRegistry {

  private final List<Page> pages = new ArrayList<>();

  /**
   * 화면을 등록합니다.
   *
   * @throws IllegalArgumentException 같은 id가 이미 있으면
   */
  public void register(Page p) {
    if (find(p.id()).isPresent()) {
      throw new IllegalArgumentException("이미 등록된 화면입니다: " + p.id());
    }
    pages.add(p);
  }

  /** 등록한 순서대로의 화면 목록입니다(읽기 전용). */
  public List<Page> pages() {
    return Collections.unmodifiableList(pages);
  }

  /** id로 화면을 찾습니다. */
  public Optional<Page> find(String id) {
    return pages.stream().filter(p -> p.id().equals(id)).findFirst();
  }

  /** 사이드바 순서: 묶음 순서, 같은 묶음 안에서는 등록 순서입니다. */
  public List<Page> ordered() {
    List<Page> out = new ArrayList<>();
    for (NavGroup g : NavGroup.values()) {
      for (Page p : pages) {
        if (p.group() == g) {
          out.add(p);
        }
      }
    }
    return out;
  }
}
