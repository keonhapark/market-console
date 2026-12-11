package market.gate;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import market.db.ConnectionProvider;

/**
 * 재고 장부 불변식을 SQL만으로 검사합니다(설계 문서 11장 G2 "데이터 불변식 검사").
 *
 * <p>서비스나 DAO 구현을 거치지 않고 테이블을 직접 읽으므로, 검사 대상 코드의 버그가 검사기에 옮지 않습니다.
 *
 * <ul>
 *   <li>모든 상품의 재고가 0 이상입니다.
 *   <li>주문마다 {@code total_amount = Σ quantity × unit_price}입니다.
 *   <li>상품마다 {@code 현재 재고 = 기준 재고 + Σ 입고 확정 − Σ 취소 안 된 주문 수량}입니다. 기준 재고는 {@link #snapshot}으로 잡은 시점의
 *       값입니다.
 * </ul>
 *
 * <p>장부 검사는 "역산한 기준 재고"({@code 재고 − Σ 입고 확정 + Σ 취소 안 된 주문 수량})가 스냅숏 때와 같은지로 판단합니다. 그 사이 일어난
 * 주문·취소·입고가 재고에 정확히 반영됐다면 이 값은 변하지 않습니다.
 */
public final class LedgerChecker {

  /** 재고가 음수인 상품. */
  private static final String NEGATIVE_STOCK_SQL =
      "SELECT id, name, stock FROM products WHERE stock < 0 ORDER BY id";

  /** 주문 총액과 상세 합계가 다른 주문. 상세가 없는 주문은 합계를 0으로 봅니다. */
  private static final String TOTAL_MISMATCH_SQL =
      "SELECT o.id, o.total_amount, COALESCE(SUM(i.quantity * i.unit_price), 0) AS item_sum"
          + " FROM orders o LEFT JOIN order_items i ON i.order_id = o.id"
          + " GROUP BY o.id, o.total_amount"
          + " HAVING o.total_amount <> COALESCE(SUM(i.quantity * i.unit_price), 0)"
          + " ORDER BY o.id";

  /** 상품별 역산 기준 재고 = 재고 − 입고 확정 합 + 취소 안 된 주문 수량 합. */
  private static final String IMPLIED_BASE_SQL =
      "SELECT p.id, p.stock"
          + " - COALESCE((SELECT SUM(s.quantity) FROM stock_ins s"
          + "   WHERE s.product_id = p.id AND s.status = 'RECEIVED'), 0)"
          + " + COALESCE((SELECT SUM(i.quantity) FROM order_items i"
          + "   JOIN orders o ON o.id = i.order_id"
          + "   WHERE i.product_id = p.id AND o.status <> 'CANCELLED'), 0) AS base"
          + " FROM products p ORDER BY p.id";

  private LedgerChecker() {}

  /**
   * 기준 재고가 필요 없는 불변식(재고 0 이상, 주문 총액 일치)을 검사합니다.
   *
   * @param p 검사할 DB의 연결 공급자
   * @return 위반 설명 목록. 비어 있으면 통과입니다
   */
  public static List<String> check(ConnectionProvider p) {
    List<String> violations = new ArrayList<>();
    try (Connection c = p.get()) {
      checkStock(c, violations);
      checkTotals(c, violations);
    } catch (SQLException e) {
      throw new IllegalStateException("장부 검사 중 DB 오류: " + e.getMessage(), e);
    }
    return violations;
  }

  /**
   * {@link #check(ConnectionProvider)}에 더해, 스냅숏 이후의 재고 변화가 입고·주문·취소와 맞는지 검사합니다.
   *
   * @param p 검사할 DB의 연결 공급자
   * @param base 시나리오 시작 시점에 {@link #snapshot}으로 잡은 기준
   * @return 위반 설명 목록. 비어 있으면 통과입니다
   */
  public static List<String> check(ConnectionProvider p, Baseline base) {
    List<String> violations = check(p);
    Map<Integer, Long> now = impliedBase(p);
    for (Map.Entry<Integer, Long> e : base.impliedBase.entrySet()) {
      Long current = now.get(e.getKey());
      if (current == null) {
        violations.add("상품 " + e.getKey() + ": 스냅숏 뒤에 사라졌습니다");
      } else if (!current.equals(e.getValue())) {
        // 역산 기준 재고가 달라졌다면 그 차이만큼 재고가 장부 밖에서 움직인 것입니다.
        violations.add(
            "상품 "
                + e.getKey()
                + ": 장부 불일치(기준 재고 "
                + e.getValue()
                + ", 현재 역산 "
                + current
                + ", 차이 "
                + (current - e.getValue())
                + ")");
      }
    }
    return violations;
  }

  /**
   * 현재 상태를 장부 검사의 기준으로 잡습니다. 스냅숏 뒤에 추가된 상품은 장부 검사에서 빠집니다.
   *
   * @param p 연결 공급자
   * @return 상품별 역산 기준 재고
   */
  public static Baseline snapshot(ConnectionProvider p) {
    return new Baseline(Collections.unmodifiableMap(impliedBase(p)));
  }

  private static void checkStock(Connection c, List<String> out) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(NEGATIVE_STOCK_SQL);
        ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        out.add(
            "상품 "
                + rs.getInt("id")
                + "("
                + rs.getString("name")
                + "): 재고가 음수입니다("
                + rs.getInt("stock")
                + ")");
      }
    }
  }

  private static void checkTotals(Connection c, List<String> out) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(TOTAL_MISMATCH_SQL);
        ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        BigDecimal total = rs.getBigDecimal("total_amount");
        BigDecimal sum = rs.getBigDecimal("item_sum");
        out.add(
            "주문 "
                + rs.getInt("id")
                + ": 총액 "
                + total.toPlainString()
                + "이 상세 합계 "
                + sum.toPlainString()
                + "와 다릅니다");
      }
    }
  }

  private static Map<Integer, Long> impliedBase(ConnectionProvider p) {
    Map<Integer, Long> m = new HashMap<>();
    try (Connection c = p.get();
        PreparedStatement ps = c.prepareStatement(IMPLIED_BASE_SQL);
        ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        m.put(rs.getInt("id"), rs.getLong("base"));
      }
    } catch (SQLException e) {
      throw new IllegalStateException("장부 기준을 읽는 중 DB 오류: " + e.getMessage(), e);
    }
    return m;
  }

  /** 시나리오 시작 시점의 상품별 역산 기준 재고입니다. */
  public static final class Baseline {
    private final Map<Integer, Long> impliedBase;

    private Baseline(Map<Integer, Long> impliedBase) {
      this.impliedBase = impliedBase;
    }

    /**
     * 기준에 포함된 상품 수를 돌려줍니다.
     *
     * @return 상품 수
     */
    public int size() {
      return impliedBase.size();
    }
  }
}
