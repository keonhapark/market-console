package market.ui.palette;

import market.domain.Customer;
import market.domain.Order;
import market.domain.Product;

/** 팔레트 검색 결과 한 줄입니다. 그룹(명령, 상품, 고객, 주문)마다 원본 객체를 담아 화면이 고른 뒤의 동작을 정합니다. */
public sealed interface PaletteItem {
  /** 결과 그룹. 화면에는 이 순서로 묶어 보여 줍니다. */
  enum Group {
    /** 명령. */
    COMMAND("명령"),
    /** 상품. */
    PRODUCT("상품"),
    /** 고객. */
    CUSTOMER("고객"),
    /** 주문. */
    ORDER("주문");

    private final String label;

    Group(String label) {
      this.label = label;
    }

    /**
     * 그룹 제목을 돌려줍니다.
     *
     * @return 한국어 그룹 제목
     */
    public String label() {
      return label;
    }
  }

  /**
   * 결과 그룹을 돌려줍니다.
   *
   * @return 그룹
   */
  Group group();

  /**
   * 첫 줄 제목을 돌려줍니다.
   *
   * @return 제목
   */
  String title();

  /**
   * 보조 설명을 돌려줍니다.
   *
   * @return 설명(없으면 빈 문자열)
   */
  String detail();

  /**
   * 명령 결과입니다.
   *
   * @param command 명령
   */
  record CommandHit(Command command) implements PaletteItem {
    @Override
    public Group group() {
      return Group.COMMAND;
    }

    @Override
    public String title() {
      return command.title();
    }

    @Override
    public String detail() {
      return "";
    }
  }

  /**
   * 상품 결과입니다.
   *
   * @param product 상품
   */
  record ProductHit(Product product) implements PaletteItem {
    @Override
    public Group group() {
      return Group.PRODUCT;
    }

    @Override
    public String title() {
      return product.name();
    }

    @Override
    public String detail() {
      return "#" + product.id() + " · 재고 " + product.stock();
    }
  }

  /**
   * 고객 결과입니다.
   *
   * @param customer 고객
   */
  record CustomerHit(Customer customer) implements PaletteItem {
    @Override
    public Group group() {
      return Group.CUSTOMER;
    }

    @Override
    public String title() {
      return customer.name();
    }

    @Override
    public String detail() {
      return customer.email();
    }
  }

  /**
   * 주문 결과입니다.
   *
   * @param order 주문
   */
  record OrderHit(Order order) implements PaletteItem {
    @Override
    public Group group() {
      return Group.ORDER;
    }

    @Override
    public String title() {
      return "주문 #" + order.id();
    }

    @Override
    public String detail() {
      return order.customerName() + " · " + order.status().label();
    }
  }
}
