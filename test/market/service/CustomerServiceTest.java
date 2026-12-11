package market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import market.TestDb;
import market.dao.CustomerDao;
import market.dao.jdbc.JdbcCustomerDao;
import market.db.ConnectionProvider;
import market.db.Tx;
import market.domain.Customer;
import market.domain.CustomerDraft;
import market.error.ConflictException;
import market.error.NotFoundException;
import market.error.ValidationException;
import market.event.CustomersChanged;
import market.event.EventBus;
import market.service.impl.CustomerServiceImpl;
import market.util.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 고객 서비스(A11) 테스트. 실제 MySQL 테스트 DB를 씁니다. */
@Tag("db")
class CustomerServiceTest {
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 14, 30, 5);
  private static final Clock CLOCK = () -> NOW;

  private ConnectionProvider provider;
  private EventBus bus;
  private AtomicInteger changed;
  private CustomerService service;

  @BeforeEach
  void setUp() {
    provider = TestDb.fresh();
    bus = new EventBus();
    changed = new AtomicInteger();
    bus.subscribe(CustomersChanged.class, e -> changed.incrementAndGet());
    service = new CustomerServiceImpl(new Tx(provider), new JdbcCustomerDao(CLOCK), bus);
  }

  private static CustomerDraft draft(String name, String email, String phone) {
    return new CustomerDraft(name, email, phone, "서울시 예시구 예시로 1");
  }

  private Customer createKim() {
    return service.create(draft("김예시", "a@example.com", "010-1234-5678"));
  }

  /** 주문 1건을 직접 넣습니다(주문 서비스는 W2 담당이라 SQL로 만듭니다). */
  private void insertOrder(int customerId) throws SQLException {
    try (Connection c = provider.get();
        PreparedStatement ps =
            c.prepareStatement(
                "INSERT INTO orders(customer_id, ordered_at, status, total_amount)"
                    + " VALUES (?, ?, 'PAID', 1000)")) {
      ps.setInt(1, customerId);
      ps.setObject(2, NOW);
      ps.executeUpdate();
    }
  }

  private int countCustomers() throws SQLException {
    try (Connection c = provider.get();
        PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM customers");
        ResultSet rs = ps.executeQuery()) {
      rs.next();
      return rs.getInt(1);
    }
  }

  private static void assertField(String field, ValidationException e) {
    assertEquals(field, e.field());
  }

  // ---- 계획 입력 사례 표 ----

  @Test
  void createValid() {
    Customer c = createKim();
    assertTrue(c.id() > 0);
    assertEquals("김예시", c.name());
    assertEquals("a@example.com", c.email());
    assertEquals("010-1234-5678", c.phone());
    assertEquals(NOW, c.createdAt(), "created_at은 Clock 값이어야 합니다");
    assertEquals(c, service.get(c.id()));
    assertEquals(1, changed.get());
  }

  @Test
  void invalidEmail() {
    assertField(
        "email",
        assertThrows(
            ValidationException.class, () -> service.create(draft("김예시", "a@", "010-1234-5678"))));
    assertEquals(0, changed.get());
  }

  @Test
  void duplicateEmail() throws SQLException {
    createKim();
    assertField(
        "email",
        assertThrows(
            ValidationException.class,
            () -> service.create(draft("이예시", "a@example.com", "010-9999-0000"))));
    assertEquals(1, countCustomers());
    assertEquals(1, changed.get(), "실패한 쓰기는 이벤트를 발행하지 않습니다");
  }

  @Test
  void invalidPhone() {
    assertField(
        "phone",
        assertThrows(
            ValidationException.class,
            () -> service.create(draft("김예시", "a@example.com", "12345"))));
  }

  @Test
  void deleteWithOrders() throws SQLException {
    Customer c = createKim();
    insertOrder(c.id());
    assertThrows(ConflictException.class, () -> service.delete(c.id()));
    assertEquals(1, countCustomers());
    assertEquals(1, changed.get());
  }

  @Test
  void searchByNameOrEmailOrPhone() {
    Customer kim = createKim();
    Customer lee = service.create(draft("이예시", "lee@example.com", "010-5555-0000"));
    Customer park = service.create(draft("박예시", "park@example.com", "01077770000"));
    assertEquals(List.of(kim), service.search("1234"));
    assertEquals(List.of(lee), service.search("lee@"));
    assertEquals(List.of(park), service.search("박예"));
  }

  // ---- 추가 사례(경계·없는 ID·동시 수정) ----

  @Test
  void emptyDbGivesEmptyLists() {
    assertTrue(service.list().isEmpty());
    assertTrue(service.search("김").isEmpty());
  }

  @Test
  void blankSearchGivesAll() {
    Customer kim = createKim();
    Customer lee = service.create(draft("이예시", "lee@example.com", null));
    assertEquals(List.of(kim, lee), service.search("  "));
    assertEquals(List.of(kim, lee), service.search(null));
    assertEquals(List.of(kim, lee), service.list());
  }

  @Test
  void searchTreatsWildcardsLiterally() {
    createKim();
    assertTrue(service.search("%").isEmpty());
    assertTrue(service.search("_").isEmpty());
  }

  @Test
  void duplicateEmailIgnoresCase() {
    createKim();
    assertField(
        "email",
        assertThrows(
            ValidationException.class,
            () -> service.create(draft("이예시", "A@Example.COM", "010-9999-0000"))));
  }

  @Test
  void phoneDigitsAndEmptyAccepted() {
    Customer a = service.create(draft("가예시", "ga@example.com", "01012345678"));
    assertEquals("01012345678", a.phone());
    Customer b = service.create(draft("나예시", "na@example.com", "  "));
    assertNull(b.phone());
  }

  @Test
  void blankAndTooLongNameRejected() {
    assertField(
        "name",
        assertThrows(
            ValidationException.class, () -> service.create(draft(" ", "x@example.com", null))));
    assertField(
        "name",
        assertThrows(
            ValidationException.class,
            () -> service.create(draft("가".repeat(51), "x@example.com", null))));
  }

  @Test
  void nullDraftRejected() {
    assertThrows(ValidationException.class, () -> service.create(null));
  }

  @Test
  void updateChangesFieldsAndPublishes() {
    Customer c = createKim();
    Customer u = service.update(c.id(), draft("김수정", "kim2@example.com", "010-2222-3333"));
    assertEquals("김수정", u.name());
    assertEquals("kim2@example.com", u.email());
    assertEquals(c.createdAt(), u.createdAt());
    assertEquals(2, changed.get());
  }

  @Test
  void updateKeepingOwnEmailIsAllowed() {
    Customer c = createKim();
    Customer u = service.update(c.id(), draft("김수정", "A@example.com", "010-1234-5678"));
    assertEquals("A@example.com", u.email());
  }

  @Test
  void updateToOtherCustomersEmailRejected() {
    createKim();
    Customer lee = service.create(draft("이예시", "lee@example.com", null));
    assertField(
        "email",
        assertThrows(
            ValidationException.class,
            () -> service.update(lee.id(), draft("이예시", "a@example.com", null))));
  }

  @Test
  void updateWithSameValuesIsNotNotFound() {
    Customer c = createKim();
    assertEquals(c, service.update(c.id(), draft("김예시", "a@example.com", "010-1234-5678")));
  }

  @Test
  void updateValidatesInput() {
    Customer c = createKim();
    assertField(
        "phone",
        assertThrows(
            ValidationException.class,
            () -> service.update(c.id(), draft("김예시", "a@example.com", "010-123-4567"))));
    assertField(
        "email",
        assertThrows(
            ValidationException.class,
            () -> service.update(c.id(), draft("김예시", "not-an-email", null))));
    assertEquals(c, service.get(c.id()));
  }

  @Test
  void emailAndAddressLengthLimits() {
    String longEmail = "a".repeat(89) + "@example.com";
    assertEquals(101, longEmail.length());
    assertField(
        "email",
        assertThrows(
            ValidationException.class, () -> service.create(draft("김예시", longEmail, null))));
    assertField(
        "address",
        assertThrows(
            ValidationException.class,
            () ->
                service.create(new CustomerDraft("김예시", "x@example.com", null, "가".repeat(201)))));
  }

  @Test
  void phoneFormatBoundaries() {
    assertEquals("0119876543", service.create(draft("가예시", "g@example.com", "0119876543")).phone());
    for (String bad : List.of("019876543210", "010-123-4567", "02-1234-5678", "010 1234 5678")) {
      assertField(
          "phone",
          assertThrows(
              ValidationException.class,
              () -> service.create(draft("나예시", "n@example.com", bad)),
              bad));
    }
  }

  @Test
  void searchFindsLiteralUnderscoreAndBackslash() {
    Customer under = service.create(draft("밑줄", "a_b@example.com", null));
    service.create(draft("다른", "axb@example.com", null));
    assertEquals(List.of(under), service.search("a_b"));
    assertTrue(service.search("\\").isEmpty());
  }

  @Test
  void missingIdGivesNotFound() {
    assertThrows(NotFoundException.class, () -> service.get(999));
    assertThrows(
        NotFoundException.class, () -> service.update(999, draft("김예시", "a@example.com", null)));
    assertThrows(NotFoundException.class, () -> service.delete(999));
    assertEquals(0, changed.get());
  }

  @Test
  void deleteWithoutOrdersRemovesAndPublishes() throws SQLException {
    Customer c = createKim();
    service.delete(c.id());
    assertEquals(0, countCustomers());
    assertEquals(2, changed.get());
    assertThrows(NotFoundException.class, () -> service.get(c.id()));
  }

  @Test
  void orderInsertedAfterCheckStillGivesConflict() throws SQLException {
    // 삭제 검사(hasOrders)와 DELETE 사이에 다른 연결이 주문을 넣은 상황을 흉내 냅니다.
    Customer c = createKim();
    insertOrder(c.id());
    CustomerService racing =
        new CustomerServiceImpl(
            new Tx(provider), new NoOrdersSeenDao(new JdbcCustomerDao(CLOCK)), bus);
    assertThrows(ConflictException.class, () -> racing.delete(c.id()));
    assertEquals(1, countCustomers());
    assertEquals(1, changed.get());
  }

  /** hasOrders가 항상 false라고 답해 외래키 위반 경로를 시험하는 DAO입니다. */
  private record NoOrdersSeenDao(CustomerDao inner) implements CustomerDao {
    @Override
    public int insert(Connection c, CustomerDraft d) throws SQLException {
      return inner.insert(c, d);
    }

    @Override
    public boolean update(Connection c, int id, CustomerDraft d) throws SQLException {
      return inner.update(c, id, d);
    }

    @Override
    public boolean delete(Connection c, int id) throws SQLException {
      return inner.delete(c, id);
    }

    @Override
    public Optional<Customer> findById(Connection c, int id) throws SQLException {
      return inner.findById(c, id);
    }

    @Override
    public List<Customer> search(Connection c, String keyword, int limit) throws SQLException {
      return inner.search(c, keyword, limit);
    }

    @Override
    public boolean hasOrders(Connection c, int id) {
      return false;
    }

    @Override
    public List<Customer> findAll(Connection c) throws SQLException {
      return inner.findAll(c);
    }
  }
}
