package market.tools;

import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import market.db.SeedCatalog;
import market.db.SeedCatalog.Item;

/**
 * 가상 데이터 SQL(seed.sql)을 만듭니다. 난수 씨앗이 고정이라 실행할 때마다 같은 파일이 나옵니다.
 *
 * <p>날짜는 모두 CURDATE()/NOW() 기준 상대값이라 언제 불러와도 최근 90일 데이터가 됩니다. ID는 기존 행 뒤에 이어 붙도록 {@code @pb},
 * {@code @cb}, {@code @ob} 기준값에 더해 씁니다.
 *
 * <p>사용법: {@code java -cp out/tools:out/main market.tools.SeedGenerator res/seed.sql}
 */
public final class SeedGenerator {
  private static final long SEED = 20261211L;
  private static final int DAYS = 90;
  private static final int CUSTOMERS = 120;
  private static final double BASE_ORDERS_PER_DAY = 19.7;
  private static final int BATCH = 200;
  private static final int AVG_WINDOW = 14;

  private static final String[] FAMILY = {
    "김", "이", "박", "최", "정", "강", "조", "윤", "장", "임", "한", "오", "서", "신", "권", "황"
  };
  private static final String[] GIVEN = {
    "가온", "나래", "다솜", "라온", "마루", "바다", "사랑", "아라", "자람", "하늘", "도윤", "서연", "하준", "지우", "예린", "시우",
    "유나", "건우", "소율", "민재"
  };
  private static final String[] CITY = {"서울시 가상구", "부산시 예시구", "대전시 샘플구", "광주시 테스트구", "인천시 모의구"};

  /** 고객 유형: 활동 기간과 주문 가중치로 RFM 등급이 고르게 나오게 합니다. */
  private record Persona(int firstDay, int lastDay, double weight, int maxOrders) {}

  private record Line(int product, int qty) {}

  /** day가 0(오늘)이면 minute 대신 todayFraction(0~1)으로 오늘 0시부터 지금까지 사이의 시각을 정합니다. */
  private record OrderRow(
      int customer, int day, int minute, double todayFraction, String status, List<Line> lines) {}

  private final Random rnd = new Random(SEED);
  private final List<Item> items = SeedCatalog.ITEMS;

  private SeedGenerator() {}

  /**
   * seed.sql을 만듭니다.
   *
   * @param args [0] 출력 경로
   * @throws IOException 파일 쓰기 실패
   */
  public static void main(String[] args) throws IOException {
    Path out = Path.of(args.length > 0 ? args[0] : "res/seed.sql");
    new SeedGenerator().write(out);
    System.out.println("seed written: " + out);
  }

  /** 문자열에 '나 ;, 역슬래시가 들어가면 SQL과 문장 분리 규칙이 깨지므로 생성 전에 막습니다. */
  private static void checkSafe() {
    for (Item it : SeedCatalog.ITEMS) {
      for (String v : new String[] {it.name(), it.category(), it.description()}) {
        if (v.contains("'") || v.contains(";") || v.contains("\\")) {
          throw new IllegalStateException("가상 데이터에 쓸 수 없는 문자: " + v);
        }
      }
    }
  }

  private void write(Path out) throws IOException {
    checkSafe();
    List<Persona> personas = personas();
    List<OrderRow> orders = orders(personas);
    int[] stock = stocks(orders);
    try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out, StandardCharsets.UTF_8))) {
      w.println("-- 마켓 콘솔 가상 데이터 (SeedGenerator가 만든 파일입니다. 직접 고치지 말고 생성기를 다시 실행해 주세요)");
      w.println("-- 모든 이름·이메일·전화번호·주소는 가상입니다. 날짜는 실행 시점 기준 최근 90일입니다.");
      w.println("-- 기존 상품은 지우지 않고, 새 행은 기존 ID 뒤에 이어 붙습니다. orders가 빈 DB에서 한 번 실행합니다.");
      w.println();
      w.println("SET @pb = (SELECT COALESCE(MAX(id), 0) FROM products);");
      w.println("SET @cb = (SELECT COALESCE(MAX(id), 0) FROM customers);");
      w.println("SET @ob = (SELECT COALESCE(MAX(id), 0) FROM orders);");
      w.println();
      writeCategories(w);
      writeProducts(w, stock);
      writeCustomers(w, personas);
      writeOrders(w, orders);
      writeStockIns(w);
    }
  }

  private void writeCategories(PrintWriter w) {
    w.println("INSERT INTO categories (name) VALUES");
    List<String> rows = new ArrayList<>();
    for (String c : SeedCatalog.CATEGORIES) {
      rows.add("('" + c + "')");
    }
    w.println(String.join(",\n", rows) + "\nON DUPLICATE KEY UPDATE name = name;");
    w.println();
  }

  private void writeProducts(PrintWriter w, int[] stock) {
    w.println(
        "INSERT INTO products (id, name, description, price, stock, category_id, safety_stock,"
            + " lead_time_days) VALUES");
    List<String> rows = new ArrayList<>();
    for (int i = 0; i < items.size(); i++) {
      Item it = items.get(i);
      int safety = 10 + 5 * rnd.nextInt(5);
      int lead = 2 + rnd.nextInt(6);
      rows.add(
          String.format(
              "(@pb + %d, '%s', '%s', %s, %d, (SELECT id FROM categories WHERE name = '%s'), %d,"
                  + " %d)",
              i + 1,
              it.name(),
              it.description(),
              it.price().toPlainString(),
              stock[i],
              it.category(),
              safety,
              lead));
    }
    w.println(String.join(",\n", rows) + ";");
    w.println();
  }

  private List<Persona> personas() {
    List<Persona> list = new ArrayList<>();
    for (int i = 0; i < CUSTOMERS; i++) {
      double r = rnd.nextDouble();
      if (r < 0.10) {
        list.add(new Persona(DAYS - 1, 0, 5.0, Integer.MAX_VALUE)); // 큰손: 자주, 많이
      } else if (r < 0.25) {
        list.add(new Persona(5 + rnd.nextInt(20), 0, 3.0, 1)); // 신규: 최근 첫 주문 1건
      } else if (r < 0.40) {
        list.add(
            new Persona(DAYS - 1, 45 + rnd.nextInt(15), 1.5, Integer.MAX_VALUE)); // 이탈 위험: 최근 주문 없음
      } else if (r < 0.60) {
        list.add(new Persona(DAYS - 1, 0, 2.5, Integer.MAX_VALUE)); // 단골
      } else {
        list.add(new Persona(DAYS - 1, 0, 0.7, Integer.MAX_VALUE)); // 일반
      }
    }
    return list;
  }

  private void writeCustomers(PrintWriter w, List<Persona> personas) {
    w.println("INSERT INTO customers (id, name, email, phone, address, created_at) VALUES");
    List<String> rows = new ArrayList<>();
    for (int i = 0; i < personas.size(); i++) {
      String name = FAMILY[rnd.nextInt(FAMILY.length)] + GIVEN[rnd.nextInt(GIVEN.length)];
      int joined = personas.get(i).firstDay() + 1 + rnd.nextInt(30);
      rows.add(
          String.format(
              "(@cb + %d, '%s', 'seed.c%03d@example.com', '010-0000-%04d', '%s 예시로 %d',"
                  + " CURDATE() - INTERVAL %d DAY)",
              i + 1,
              name,
              i + 1,
              1000 + i,
              CITY[rnd.nextInt(CITY.length)],
              1 + rnd.nextInt(200),
              joined));
    }
    w.println(String.join(",\n", rows) + ";");
    w.println();
  }

  private List<OrderRow> orders(List<Persona> personas) {
    List<OrderRow> out = new ArrayList<>();
    int totalPop = items.stream().mapToInt(Item::popularity).sum();
    for (int day = DAYS - 1; day >= 0; day--) {
      // 90일 동안 1.0배에서 1.6배로 오르는 추세, 생성일(금요일) 기준 주말 1.3배
      double trend = 1.0 + 0.6 * (DAYS - 1 - day) / (DAYS - 1);
      int weekday = Math.floorMod(4 - day, 7); // 0=월 … 4=금(생성일), 5=토, 6=일
      double weekend = weekday >= 5 ? 1.3 : 1.0;
      double lambda = BASE_ORDERS_PER_DAY * trend * weekend * (day == 0 ? 0.6 : 1.0);
      int n = poisson(lambda);
      for (int k = 0; k < n; k++) {
        int customer = pickCustomer(personas, day);
        if (customer < 0) {
          continue;
        }
        int minute = minuteOfDay();
        double fraction = 0.02 + rnd.nextDouble() * 0.97;
        out.add(new OrderRow(customer, day, minute, fraction, status(day), lines(totalPop)));
        orderCount[customer]++;
      }
    }
    return out;
  }

  private int[] orderCount = new int[0];

  /** 활동 기간 안이고 주문 한도가 남은 고객인지 봅니다. 신규 유형(maxOrders 1)은 한 번만 주문합니다. */
  private boolean eligible(Persona p, int i, int day) {
    return day <= p.firstDay() && day >= p.lastDay() && orderCount[i] < p.maxOrders();
  }

  private int pickCustomer(List<Persona> personas, int day) {
    if (orderCount.length != personas.size()) {
      orderCount = new int[personas.size()];
    }
    double sum = 0;
    for (int i = 0; i < personas.size(); i++) {
      Persona p = personas.get(i);
      if (eligible(p, i, day)) {
        sum += p.weight();
      }
    }
    if (sum == 0) {
      return -1;
    }
    double r = rnd.nextDouble() * sum;
    for (int i = 0; i < personas.size(); i++) {
      Persona p = personas.get(i);
      if (eligible(p, i, day)) {
        r -= p.weight();
        if (r <= 0) {
          return i;
        }
      }
    }
    return personas.size() - 1;
  }

  private List<Line> lines(int totalPop) {
    int count = 1 + (rnd.nextDouble() < 0.35 ? 1 : 0) + (rnd.nextDouble() < 0.12 ? 1 : 0);
    List<Line> lines = new ArrayList<>();
    List<Integer> used = new ArrayList<>();
    while (lines.size() < count) {
      int p = pickProduct(totalPop);
      if (used.contains(p)) {
        continue;
      }
      used.add(p);
      int qty = rnd.nextDouble() < 0.75 ? 1 : 2 + rnd.nextInt(2);
      lines.add(new Line(p, qty));
    }
    return lines;
  }

  private int pickProduct(int totalPop) {
    int r = rnd.nextInt(totalPop);
    for (int i = 0; i < items.size(); i++) {
      r -= items.get(i).popularity();
      if (r < 0) {
        return i;
      }
    }
    return items.size() - 1;
  }

  /**
   * 최근 주문일수록 결제·배송 중 비율이 높습니다(오늘~2일 전은 결제 완료 위주, 3~9일 전은 배송 중 위주). 90일 전 주문이 결제 완료로 남지 않도록 날짜에 따라
   * 정합니다.
   */
  private String status(int day) {
    double r = rnd.nextDouble();
    if (r < 0.08) {
      return "CANCELLED";
    }
    if (day <= 2) {
      return r < 0.75 ? "PAID" : "SHIPPED";
    }
    if (day <= 9) {
      return r < 0.12 ? "PAID" : r < 0.70 ? "SHIPPED" : "DELIVERED";
    }
    return "DELIVERED";
  }

  /** 점심(12~13시)과 저녁(20~23시)에 몰리는 시간 분포. */
  private int minuteOfDay() {
    int[] hourWeight = {1, 1, 0, 0, 0, 0, 1, 2, 3, 4, 5, 6, 8, 7, 5, 5, 5, 5, 6, 7, 9, 10, 9, 5};
    int total = 0;
    for (int h : hourWeight) {
      total += h;
    }
    int r = rnd.nextInt(total);
    int hour = 0;
    while (r >= hourWeight[hour]) {
      r -= hourWeight[hour];
      hour++;
    }
    return hour * 60 + rnd.nextInt(60);
  }

  private int poisson(double lambda) {
    double l = Math.exp(-lambda);
    double p = 1.0;
    int k = 0;
    do {
      k++;
      p *= rnd.nextDouble();
    } while (p > l);
    return k - 1;
  }

  /** 최근 14일(오늘 제외) 일평균 판매량을 기준으로 재고를 정합니다. 위험 상품은 남은 일수가 짧게 나옵니다. */
  private int[] stocks(List<OrderRow> orders) {
    double[] sold = new double[items.size()];
    for (OrderRow o : orders) {
      if (o.day() >= 1 && o.day() <= AVG_WINDOW && !"CANCELLED".equals(o.status())) {
        for (Line l : o.lines()) {
          sold[l.product()] += l.qty();
        }
      }
    }
    int[] stock = new int[items.size()];
    for (int i = 0; i < items.size(); i++) {
      double avg = sold[i] / AVG_WINDOW;
      String name = items.get(i).name();
      double days;
      if (SeedCatalog.CRITICAL.contains(name)) {
        days = 0.5 + rnd.nextDouble() * 2.3;
      } else if (SeedCatalog.WARNING.contains(name)) {
        days = 4.5 + rnd.nextDouble() * 2.3;
      } else {
        days = 15 + rnd.nextDouble() * 45;
      }
      stock[i] = Math.max(1, (int) Math.floor(avg * days));
      if (avg == 0) {
        stock[i] = 30 + rnd.nextInt(70);
      }
    }
    return stock;
  }

  private void writeOrders(PrintWriter w, List<OrderRow> orders) {
    List<String> orderRows = new ArrayList<>();
    List<String> itemRows = new ArrayList<>();
    for (int i = 0; i < orders.size(); i++) {
      OrderRow o = orders.get(i);
      BigDecimal total = BigDecimal.ZERO;
      for (Line l : o.lines()) {
        BigDecimal price = items.get(l.product()).price();
        total = total.add(price.multiply(BigDecimal.valueOf(l.qty())));
        itemRows.add(
            String.format(
                "(@ob + %d, @pb + %d, %d, %s)",
                i + 1, l.product() + 1, l.qty(), price.toPlainString()));
      }
      // 오늘 주문은 0시부터 지금 사이에 고르게 놓아, 자정 직후에 불러와도 어제로 밀리거나 미래가 되지 않게 합니다.
      String at =
          o.day() == 0
              ? String.format(
                  "CURDATE() + INTERVAL FLOOR(TIMESTAMPDIFF(SECOND, CURDATE(), NOW()) * %.4f)"
                      + " SECOND",
                  o.todayFraction())
              : "CURDATE() - INTERVAL " + o.day() + " DAY + INTERVAL " + o.minute() + " MINUTE";
      orderRows.add(
          String.format(
              "(@ob + %d, @cb + %d, %s, '%s', %s)",
              i + 1, o.customer() + 1, at, o.status(), total.toPlainString()));
    }
    batches(
        w,
        "INSERT INTO orders (id, customer_id, ordered_at, status, total_amount) VALUES",
        orderRows);
    batches(
        w, "INSERT INTO order_items (order_id, product_id, quantity, unit_price) VALUES", itemRows);
  }

  private void writeStockIns(PrintWriter w) {
    List<String> rows = new ArrayList<>();
    for (int i = 0; i < items.size(); i++) {
      String name = items.get(i).name();
      int received = 1 + rnd.nextInt(3);
      for (int k = 0; k < received; k++) {
        int day = 5 + rnd.nextInt(80);
        rows.add(
            String.format(
                "(@pb + %d, %d, 'RECEIVED', CURDATE() - INTERVAL %d DAY, CURDATE() - INTERVAL %d"
                    + " DAY + INTERVAL %d MINUTE, '정기 입고', CURDATE() - INTERVAL %d DAY)",
                i + 1, 10 * (5 + rnd.nextInt(20)), day, day, 540 + rnd.nextInt(480), day + 3));
      }
      // 위험 상품 하나와 일반 상품 몇 개에만 예정 입고를 둡니다. 나머지 위험 상품은 발주 제안 대상입니다.
      boolean planned =
          name.equals(SeedCatalog.CRITICAL.get(0))
              || (!SeedCatalog.CRITICAL.contains(name) && rnd.nextDouble() < 0.15);
      if (planned) {
        int qty = name.equals(SeedCatalog.CRITICAL.get(0)) ? 10 : 10 * (3 + rnd.nextInt(10));
        rows.add(
            String.format(
                "(@pb + %d, %d, 'PLANNED', CURDATE() + INTERVAL %d DAY, NULL, '예정 입고',"
                    + " CURDATE() - INTERVAL 1 DAY)",
                i + 1, qty, 1 + rnd.nextInt(5)));
      }
    }
    batches(
        w,
        "INSERT INTO stock_ins (product_id, quantity, status, expected_date, received_at, memo,"
            + " created_at) VALUES",
        rows);
  }

  private static void batches(PrintWriter w, String head, List<String> rows) {
    for (int i = 0; i < rows.size(); i += BATCH) {
      w.println(head);
      w.println(String.join(",\n", rows.subList(i, Math.min(rows.size(), i + BATCH))) + ";");
      w.println();
    }
  }
}
