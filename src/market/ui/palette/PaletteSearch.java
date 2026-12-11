package market.ui.palette;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import market.error.NotFoundException;
import market.service.CustomerService;
import market.service.OrderService;
import market.service.ProductService;

/**
 * 명령 팔레트의 검색 로직입니다(C3). 명령은 메모리에서 퍼지 매칭(한글 초성 포함)으로 찾고, 상품·고객·주문은 서비스로 DB를 조회합니다.
 *
 * <p>DB를 조회하므로 EDT 밖(Ui.async)에서 호출합니다. 서비스 오류(DataAccessException 등)는 삼키지 않고 호출자에게 그대로 올립니다.
 */
public final class PaletteSearch {
  /** 결과 최대 개수입니다. */
  public static final int MAX_RESULTS = 20;

  /** 이 글자 수 이상일 때만 DB를 조회합니다. */
  static final int MIN_DB_QUERY = 2;

  /** 상품·고객 그룹마다 보여 줄 최대 개수입니다. 명령이 많아도 데이터 결과가 밀려나지 않게 합니다. */
  static final int MAX_PER_DATA_GROUP = 5;

  private static final int MAX_QUERY = 100;
  private static final Pattern ORDER_NUMBER = Pattern.compile("#([1-9]\\d{0,8})");
  private static final Pattern SPACES = Pattern.compile("\\s+");
  private static final String CHOSUNG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";
  private static final char HANGUL_FIRST = '가';
  private static final char HANGUL_LAST = '힣';
  private static final int SYLLABLES_PER_CHOSUNG = 21 * 28;

  /** 퍼지 점수. 접두 일치 > 연속 일치 > 띄엄띄엄 일치 순이고, 제목 일치가 키워드 일치보다 앞섭니다. */
  private static final int PREFIX = 300;

  private static final int CONTIGUOUS = 200;
  private static final int SUBSEQUENCE = 100;
  private static final int KEYWORD_PENALTY = 10;
  private static final int NO_MATCH = -1;

  private final CommandRegistry registry;
  private final ProductService products;
  private final CustomerService customers;
  private final OrderService orders;

  /**
   * 검색기를 만듭니다.
   *
   * @param registry 명령 등록부
   * @param products 상품 서비스
   * @param customers 고객 서비스
   * @param orders 주문 서비스
   */
  public PaletteSearch(
      CommandRegistry registry,
      ProductService products,
      CustomerService customers,
      OrderService orders) {
    this.registry = registry;
    this.products = products;
    this.customers = customers;
    this.orders = orders;
  }

  /**
   * 검색합니다. 결과는 명령, 상품, 고객, 주문 순으로 묶이고 최대 20개입니다. 빈 입력이면 등록된 명령을 보여 줍니다.
   *
   * @param q 입력(null 가능)
   * @return 결과 목록
   */
  public List<PaletteItem> search(String q) {
    String query = q == null ? "" : q.strip();
    if (query.length() > MAX_QUERY) {
      query = query.substring(0, MAX_QUERY);
    }
    List<PaletteItem> data = searchData(query);
    List<PaletteItem> result = new ArrayList<>(searchCommands(query, MAX_RESULTS - data.size()));
    result.addAll(data);
    return List.copyOf(result);
  }

  /**
   * 명령만 검색합니다. DB를 부르지 않으므로 EDT에서 바로 써도 되고, DB 장애와 상관없이 항상 동작합니다.
   *
   * @param q 입력(null 가능)
   * @return 명령 결과(최대 20개)
   */
  public List<PaletteItem> commands(String q) {
    return searchCommands(q == null ? "" : q.strip(), MAX_RESULTS);
  }

  /** DB 결과를 상품, 고객, 주문 순으로 모읍니다. 두 글자 미만이면 조회하지 않습니다. */
  private List<PaletteItem> searchData(String query) {
    List<PaletteItem> out = new ArrayList<>();
    if (query.codePointCount(0, query.length()) < MIN_DB_QUERY) {
      return out;
    }
    if (query.startsWith("#")) {
      // "#숫자"는 주문 번호 조회만 합니다. 아홉 자리를 넘으면 int 범위를 벗어나므로 조회하지 않습니다.
      Matcher m = ORDER_NUMBER.matcher(query);
      if (m.matches()) {
        try {
          out.add(new PaletteItem.OrderHit(orders.get(Integer.parseInt(m.group(1)))));
        } catch (NotFoundException e) {
          // 없는 주문 번호는 "결과 없음"이 정상 결과입니다.
          return out;
        }
      }
      return out;
    }
    products.searchByName(query).stream()
        .limit(MAX_PER_DATA_GROUP)
        .forEach(p -> out.add(new PaletteItem.ProductHit(p)));
    customers.search(query).stream()
        .limit(MAX_PER_DATA_GROUP)
        .forEach(c -> out.add(new PaletteItem.CustomerHit(c)));
    return out;
  }

  /** 명령을 점수 순(같으면 등록 순)으로 골라 limit개까지 돌려줍니다. */
  private List<PaletteItem> searchCommands(String query, int limit) {
    String needle = normalize(query);
    List<Command> all = registry.all();
    List<int[]> scored = new ArrayList<>();
    for (int i = 0; i < all.size(); i++) {
      int s = needle.isEmpty() ? 0 : commandScore(needle, all.get(i));
      if (s != NO_MATCH) {
        scored.add(new int[] {s, i});
      }
    }
    scored.sort(Comparator.comparingInt((int[] a) -> -a[0]).thenComparingInt(a -> a[1]));
    List<PaletteItem> out = new ArrayList<>();
    for (int[] s : scored.subList(0, Math.min(limit, scored.size()))) {
      out.add(new PaletteItem.CommandHit(all.get(s[1])));
    }
    return out;
  }

  private static int commandScore(String needle, Command c) {
    int best = score(needle, normalize(c.title()));
    for (String word : SPACES.split(c.keywords().strip())) {
      if (!word.isEmpty()) {
        int s = score(needle, normalize(word));
        if (s != NO_MATCH) {
          best = Math.max(best, s - KEYWORD_PENALTY);
        }
      }
    }
    return best;
  }

  /** needle이 hay에 접두·연속·부분열로 들어 있는지 보고 점수를 매깁니다. 없으면 NO_MATCH입니다. */
  static int score(String needle, String hay) {
    int at = indexOf(needle, hay);
    if (at == 0) {
      return PREFIX;
    }
    if (at > 0) {
      return CONTIGUOUS - Math.min(at, SUBSEQUENCE - 1);
    }
    int gaps = 0;
    int j = 0;
    for (int i = 0; i < hay.length() && j < needle.length(); i++) {
      if (charMatches(needle.charAt(j), hay.charAt(i))) {
        j++;
      } else if (j > 0) {
        gaps++;
      }
    }
    if (j < needle.length()) {
      return NO_MATCH;
    }
    return SUBSEQUENCE - Math.min(gaps, SUBSEQUENCE - 1);
  }

  private static int indexOf(String needle, String hay) {
    for (int start = 0; start + needle.length() <= hay.length(); start++) {
      int k = 0;
      while (k < needle.length() && charMatches(needle.charAt(k), hay.charAt(start + k))) {
        k++;
      }
      if (k == needle.length()) {
        return start;
      }
    }
    return NO_MATCH;
  }

  /** 같은 글자이거나, 입력이 초성 자모이고 대상 음절의 초성이 그 자모이면 일치로 봅니다. */
  private static boolean charMatches(char q, char t) {
    return q == t
        || CHOSUNG.indexOf(q) >= 0 && t >= HANGUL_FIRST && t <= HANGUL_LAST && chosung(t) == q;
  }

  private static char chosung(char syllable) {
    return CHOSUNG.charAt((syllable - HANGUL_FIRST) / SYLLABLES_PER_CHOSUNG);
  }

  /** 공백을 지우고 소문자로 바꿉니다. */
  private static String normalize(String s) {
    return SPACES.matcher(s).replaceAll("").toLowerCase(Locale.ROOT);
  }
}
