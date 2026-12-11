# 마켓 콘솔 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 기존 콘솔 쇼핑몰 프로그램(LAB02)의 기능을 유지하면서, A01~A15와 창의 기능 C1~C4를 갖춘 Swing 관리자 앱 "마켓 콘솔"을 만듭니다. 이 앱은 MySQL과 연동되고, 검증 게이트를 거쳐 제출합니다.

**Architecture:** 계층은 domain, dao(인터페이스와 JDBC 구현), service, ui/console로 나눕니다. DAO 메서드는 `Connection`을 인자로 받고, 서비스가 `Tx`로 트랜잭션 경계를 정합니다. M1에서 코디네이터가 모든 도메인 타입과 DAO·서비스 인터페이스를 확정합니다. 그 뒤 기능 워커가 기능 단위로 DAO 구현부터 화면까지 세로로 맡습니다. UI 공용 계층(theme, motion, glass, components, shell)은 디자인 세션이 맡습니다.

**Tech Stack:** Java(`--release 17`, 로컬 JDK 21), Swing + FlatLaf + flatlaf-extras, MySQL 8.0 + mysql-connector-j 9.2.0, JUnit 5(console standalone), ArchUnit, google-java-format, Checkstyle, PMD, GitHub Actions

**Spec:** `docs/superpowers/specs/2026-12-11-market-console-design.md` (이 계획과 함께 저장소로 옮깁니다)

## Global Constraints

- 결과물은 Java이고, 화면은 Swing입니다. JavaFX, 웹 UI, Kotlin은 쓰지 않습니다.
- 컴파일 옵션은 `javac --release 17 -encoding UTF-8 -Xlint:all -Werror`입니다.
- 소스는 BOM 없는 UTF-8과 LF 줄바꿈을 씁니다. `run.bat`만 CRLF입니다.
- DB 이름은 `shop_db`, 테스트 DB 이름은 `shop_db_test`입니다. 기존 `products` 열(`id, name, description, price DECIMAL(10,2), stock`)은 바꾸지 않습니다.
- 모든 SQL은 `PreparedStatement`를 씁니다. 정렬 열은 화이트리스트(enum)로만 받습니다.
- 실제 비밀번호(수업 코드에 있던 값)는 저장소와 제출물 어디에도 넣지 않습니다. 접속 정보는 `db.properties`에 두고, 이 파일은 gitignore합니다. 예시 파일은 `db.properties.example`입니다.
- 외래키는 `ON DELETE RESTRICT`입니다. 참조된 행을 삭제하려 하면 `ConflictException`과 한국어 이유를 돌려줍니다.
- 사용자 메시지는 한국어로 씁니다. 사용자에게 `printStackTrace`나 SQL 원문을 보여 주지 않습니다.
- `System.out`은 `market.console` 패키지에서만 씁니다.
- 화면 갱신은 EDT에서만 합니다. DB 호출은 EDT 밖(`SwingWorker` 또는 `Ui.async`)에서 합니다.
- 고정 문자열로 결과를 흉내 내지 않습니다. 화면의 모든 숫자는 DB에서 옵니다.
- 가상 데이터만 씁니다. 실제 개인정보는 넣지 않습니다.
- 제출 zip 이름은 `2021203033_박건하_기말과제.zip`이고, 10MB 이하로 폴더 구조를 유지합니다.
- 공개 문서(README, docs, 커밋 메시지, PR, 이슈)는 습니다체로 씁니다. 명령조는 쓰지 않습니다.
- 주요 추가 코드에는 한국어 주석을 답니다. 공개 클래스와 공개 메서드에는 Javadoc 한 줄 이상을 답니다.

## Review Focus

1. **실행 중 MySQL이 꺼진 경우:** 서비스는 `DataAccessException("데이터베이스에 연결할 수 없습니다…")`을 던집니다. UI는 토스트로 알리고 앱은 계속 동작해야 합니다. 이 테스트는 Task C2(`DataAccessExceptionTest.closedPortGivesKoreanMessage`)와 Task D5(`GlobalErrorHandlerTest.uncaughtShowsToast`)에 둡니다.
2. **이상한 숫자 입력:** `"12,000"`, `" 3000 "`, 전각 숫자 `"３０００"`, `"1e10"`, `"-1"`, `"abc"`, DECIMAL(10,2) 범위를 넘는 값이 들어와도 SQL 오류가 아니라 `ValidationException`이어야 합니다. 테스트는 Task C2의 `InputsTest`입니다.
3. **주문이 0건인 DB:** 대시보드, 예측, 등급, 통계가 0으로 나누지 않고 빈 상태를 보여야 합니다. 테스트는 W4 `ForecastServiceTest.noSalesGivesNullDaysLeft`, W3 `SegmentServiceTest.noOrdersGivesEmpty`, W1 `StatsServiceTest.emptyDbGivesZeroes`, W4 `AnalyticsServiceTest.kpiOnEmptyDb`입니다.
4. **CSV에 쉼표·따옴표·줄바꿈·수식 문자(`=`, `+`, `-`, `@`)가 든 값:** RFC 4180 규칙으로 감싸고, 수식으로 시작하는 값 앞에 `'`를 붙여야 합니다. Excel에서 한글이 깨지면 안 됩니다. 테스트는 Task C2의 `CsvExporterTest`입니다.
5. **시뮬레이터가 도는 중에 사용자가 같은 상품을 수정·삭제하거나 앱을 닫는 경우:** 교착 상태가 없어야 하고, 삭제는 `ConflictException`으로 막혀야 합니다. 종료 시 `stop()`이 2초 안에 끝나야 합니다. 테스트는 W2 `SimulatorServiceTest.stopsWithinTwoSeconds`, `SimulatorServiceTest.concurrentDeleteIsRejectedNotDeadlocked`입니다.

---

## 0. 저장소 구조

```
market-console/
  src/market/
    Main.java                      진입점 (인자 console → 콘솔, 없으면 GUI)
    app/AppContext.java            의존성 조립
    config/DbConfig.java
    db/ConnectionProvider.java  db/DriverManagerConnectionProvider.java
    db/Tx.java  db/SqlWork.java  db/SchemaInitializer.java  db/SeedLoader.java
    domain/*.java                  record와 enum (C1에서 전부 정의)
    error/*.java
    event/EventBus.java  event/AppEvent.java (sealed)
    util/Inputs.java  util/CsvExporter.java  util/CsvColumn.java  util/Clock.java
    dao/*.java                     인터페이스 (C1에서 전부 정의)
    dao/jdbc/*.java                구현 (워커)
    service/*.java                 인터페이스 (C1)  service/impl/*.java 구현 (워커)
    console/ConsoleApp.java
    ui/theme ui/motion ui/glass ui/components ui/shell   (디자인 세션)
    ui/pages/<기능>/*.java          (워커)
    ui/pages/Pages.java            화면 등록 (워커마다 한 줄씩)
  res/                             클래스패스 리소스: schema.sql, seed.sql, fonts/, icons/, theme/
  test/market/...                  JUnit 5
  tools/market/tools/SeedGenerator.java   seed.sql 생성 (제출물에 포함, 앱 빌드에는 미포함)
  sql/schema.sql  sql/seed.sql     res/의 같은 파일을 복사 (제출용)
  legacy/LAB02_ShoppingMallManagement.java   원본 (컴파일 제외, 비교용)
  lib/  lib/dev/(gitignore, scripts/fetch-dev-deps로 받음)
  config/checkstyle.xml  config/pmd.xml
  run.sh run.bat check.sh check.bat scripts/*
  docs/  .github/
```

`check.sh` 하위 명령은 Task C1에서 정의하고, 모든 작업이 이것을 씁니다.
- `./check.sh build`: main, test, tools 컴파일. 출력은 `out/`
- `./check.sh test [클래스명…]`: JUnit 실행. 인자가 없으면 전체
- `./check.sh lint`: 포맷 검사, Checkstyle, PMD, BOM과 비밀번호 검사
- `./check.sh fmt`: 포맷 자동 수정
- `./check.sh all`: build, lint, test 순서
- `./check.sh snapshots`: 화면 스냅샷
- `./check.sh perf`: 유리 성능 측정

테스트 DB 접속 정보는 환경 변수 `MARKET_TEST_DB_URL`, `MARKET_TEST_DB_USER`, `MARKET_TEST_DB_PASSWORD`로 받고, 없으면 `test.properties`(gitignore)를 읽습니다. 테스트에서 `TestDb.fresh()`를 호출하면 `shop_db_test`를 지우고 스키마를 새로 만든 `ConnectionProvider`를 돌려줍니다.

## 1. 세션과 이슈

| 마일스톤 | 이슈(작업) | 세션 | 선행 |
|---|---|---|---|
| M1 기반 | C1 저장소 부트스트랩 | 코디네이터 | 없음 |
| M1 | C2 코어 계층과 모든 인터페이스 | 코디네이터 | C1 |
| M1 | C3 스키마와 초기화 | 코디네이터 | C2 |
| M1 | C4 가상 데이터 | 코디네이터 | C3 |
| M1 | Q1 CI·린트·아키텍처 규칙 | QA | C1 (C2와 병렬) |
| M0 디자인 | D1 테마·글꼴·아이콘 | 디자인 | C1 |
| M0 | D2 스프링 모션 | 디자인 | C1 |
| M0 | D3 리퀴드 글래스 | 디자인 | D1 |
| M0 | D4 공용 컴포넌트 | 디자인 | D1, D2 |
| M0 | D5 앱 셸 | 디자인 | D3, D4, C2 |
| M2 기능 | W1 상품·카테고리·통계·콘솔 | 워커1 | C4, D5 (DAO와 서비스는 C4 뒤 바로 시작) |
| M2 | W2 주문·입고·판매 이력·시뮬레이터 | 워커2 | 위와 같음 |
| M2 | W3 고객·고객 등급 | 워커3 | 위와 같음 |
| M2 | W4 분석·대시보드·재고 예측 | 워커4 | 위와 같음 |
| M2 | W5 로그인·명령 팔레트·설정 | 워커5 | 위와 같음 |
| M2 | Q2 불변식·부하·스냅샷·성능 게이트 | QA | C4, D5 |
| M3 통합·제출 | C5 통합과 Main 마무리 | 코디네이터 | W1~W5 |
| M3 | Q3 추적표와 테스트 결과표 | QA | C5 |
| M3 | C6 보고서·README·제출 zip (G3) | 코디네이터 | Q3 |

워커는 C4가 끝나면 바로 DAO 구현과 서비스 구현을 TDD로 시작합니다. 화면 작업은 D5가 병합된 뒤에 시작합니다. 서로의 서비스는 C2에서 확정한 인터페이스로만 호출합니다.

**모든 기능 이슈의 완료 기준(G1)**
- `./check.sh all` 통과
- 이슈의 입력 사례 표가 모두 테스트로 통과
- 라이트/다크 스냅샷을 PR에 첨부
- 고정 문자열 결과 없음
- 주요 코드에 주석
- `docs/ai-log.md`에 이 이슈의 주요 프롬프트와 에러 기록

통과하면 PR을 올립니다. QA가 `docs/review-brief.md` 기준으로 새 서브에이전트에게 검토를 맡기고, 통과하면 스쿼시 병합합니다.

---

## 코디네이터

### Task C1: 저장소 부트스트랩

**Files:**
- Create: 0장 구조의 디렉터리 전부
- Create: `.editorconfig`, `.gitattributes`, `.gitignore`, `README.md`(뼈대), `THIRD_PARTY_LICENSES.md`
- Create: `run.sh`, `run.bat`, `check.sh`, `check.bat`, `scripts/fetch-dev-deps.sh`, `scripts/fetch-dev-deps.ps1`, `scripts/scan-secrets.sh`(BOM·비밀번호 검사)
- Create: `.github/pull_request_template.md`, `.github/ISSUE_TEMPLATE/feature.md`, `.github/ISSUE_TEMPLATE/bug.md`
- Create: `docs/ai-log.md`, `docs/review-brief.md`(뼈대), `db.properties.example`, `test.properties.example`
- Copy: 설계 문서와 이 계획을 `docs/superpowers/`로, 원본을 `legacy/`로, 커넥터 jar를 `lib/`로
- Create: `src/market/Main.java` (임시: 버전 문자열 출력)

**Interfaces:**
- Produces: `check.sh` 하위 명령(0장), `run.sh [console]`, `lib/` 구성, 저장소 URL

- [ ] **Step 1: GitHub 공개 저장소를 만들고 clone합니다**

Run: `gh repo create keonhapark/market-console --public --description "자바프로그래밍 기말 대체과제: Java Swing + MySQL 쇼핑몰 관리자 앱" --clone`
Expected: 저장소 URL이 출력되고 로컬 디렉터리가 생깁니다.

- [ ] **Step 2: 의존성 버전을 확정하고 jar를 받습니다**

Maven Central에서 최신 안정판을 확인해 `THIRD_PARTY_LICENSES.md`에 버전과 라이선스를 적습니다.
- 실행용(`lib/`): flatlaf, flatlaf-extras와 그 의존성(jsvg)
- 개발용(`lib/dev/`): junit-platform-console-standalone, archunit-junit5와 의존 jar, google-java-format(all-deps), checkstyle(all), pmd-dist

`fetch-dev-deps` 스크립트가 고정 버전 URL에서 `lib/dev/`로 내려받습니다. Pretendard(Regular, SemiBold, Bold OTF 또는 TTF)와 Lucide SVG는 `res/fonts/`, `res/icons/`에 넣습니다. 아이콘은 D1에서 고릅니다.

- [ ] **Step 3: `check.sh`·`check.bat`·`run.sh`·`run.bat`을 작성합니다**

- 클래스패스는 `out/main:res:lib/*`(테스트 시 `out/test:lib/dev/*` 추가)입니다.
- `build`는 `src`, `test`, `tools`를 각각 `out/main`, `out/test`, `out/tools`로 컴파일합니다.
- `lint` 중 Checkstyle과 PMD 부분은 Q1이 채웁니다. 이 작업에서는 BOM·비밀번호 검사만 넣습니다.
- `run.sh`는 `build` 뒤에 `java -cp … market.Main "$@"`를 실행합니다.

- [ ] **Step 4: 동작을 확인합니다**

Run: `./scripts/fetch-dev-deps.sh && ./check.sh build && ./run.sh`
Expected: 컴파일 경고 0, Main이 버전 문자열을 출력합니다.
Run: `printf '\xEF\xBB\xBFclass X{}' > src/market/X.java && ./check.sh lint; rm src/market/X.java`
Expected: BOM 검사가 `src/market/X.java`를 지목하며 실패합니다.

- [ ] **Step 5: 라벨, 마일스톤, 이슈를 만듭니다**

- 1장 표의 이슈를 모두 만들고 마일스톤을 붙입니다.
- 의존 관계는 이슈 본문의 `Blocked by #n`과 GitHub 이슈 의존성(sub-issue 또는 blocked-by 관계)으로 연결합니다.
- 각 이슈 본문에는 이 계획의 해당 Task 절 링크와 완료 기준을 넣습니다.

- [ ] **Step 6: 커밋하고 푸시합니다**

```bash
git add -A && git commit -m "저장소 기본 구조와 빌드·검사 스크립트를 추가했습니다" && git push -u origin main
```

### Task C2: 코어 계층과 모든 인터페이스

이 작업이 병렬 작업의 계약입니다. 아래 이름과 시그니처는 다른 모든 작업이 그대로 씁니다. 바꿔야 할 때는 코디네이터가 PR로 바꾸고 해당 워커에게 알립니다.

**Files:**
- Create: `src/market/domain/*`, `src/market/error/*`, `src/market/config/DbConfig.java`, `src/market/db/{ConnectionProvider,DriverManagerConnectionProvider,Tx,SqlWork}.java`, `src/market/event/*`, `src/market/util/*`, `src/market/dao/*.java`, `src/market/service/*.java`, `src/market/app/AppContext.java`
- Test: `test/market/TestDb.java`, `test/market/db/TxTest.java`, `test/market/config/DbConfigTest.java`, `test/market/util/InputsTest.java`, `test/market/util/CsvExporterTest.java`, `test/market/event/EventBusTest.java`, `test/market/error/DataAccessExceptionTest.java`

**Interfaces (Produces):**

도메인(`market.domain`, 모두 record 또는 enum. 금액은 `BigDecimal`, id는 `int`):
```java
record Category(int id, String name, int productCount, LocalDateTime createdAt)
record Product(int id, String name, String description, BigDecimal price, int stock,
               Integer categoryId, String categoryName, int safetyStock, int leadTimeDays)
record ProductDraft(String name, String description, BigDecimal price, int stock,
                    Integer categoryId, int safetyStock, int leadTimeDays)
enum ProductSort { ID, NAME, PRICE, STOCK }   // SQL 열 이름 매핑은 DAO 구현에서
record ProductQuery(String nameLike, BigDecimal minPrice, BigDecimal maxPrice, Integer maxStock,
                    boolean belowSafetyStock, Integer categoryId, ProductSort sort, boolean ascending)
  // static ProductQuery all()  → 모든 조건 null/false, ID 오름차순
record ProductStats(int productCount, BigDecimal averagePrice, long totalStock, BigDecimal inventoryValue)
record CategoryStats(String categoryName, int productCount, long totalStock, BigDecimal inventoryValue)
record Customer(int id, String name, String email, String phone, String address, LocalDateTime createdAt)
record CustomerDraft(String name, String email, String phone, String address)
enum OrderStatus { PAID, SHIPPED, DELIVERED, CANCELLED }   // label(): 결제 완료/배송 중/배송 완료/취소
record OrderLine(int productId, int quantity)
record OrderItem(int id, int productId, String productName, int quantity, BigDecimal unitPrice)
record Order(int id, int customerId, String customerName, LocalDateTime orderedAt,
             OrderStatus status, BigDecimal totalAmount, List<OrderItem> items)
record OrderQuery(OrderStatus status, LocalDate from, LocalDate to, Integer customerId, int limit)
enum StockInStatus { PLANNED, RECEIVED }
record StockIn(int id, int productId, String productName, int quantity, StockInStatus status,
               LocalDate expectedDate, LocalDateTime receivedAt, String memo, LocalDateTime createdAt)
record SaleRecord(LocalDateTime orderedAt, int orderId, int productId, String productName,
                  int quantity, BigDecimal amount)
record DailySales(LocalDate date, BigDecimal amount, int orderCount)
record DashboardKpi(BigDecimal todaySales, BigDecimal yesterdaySales, int todayOrders,
                    int yesterdayOrders, BigDecimal averageOrderValue, int lowStockCount)
enum Risk { CRITICAL, WARNING, OK, NO_SALES }   // CRITICAL: 남은 일수 ≤3, WARNING: ≤7
record StockForecast(int productId, String productName, int stock, double avgDailySales,
                     Double daysLeft, int incoming, int recommendedQty, Risk risk)
enum Segment { VIP, AT_RISK, NEW, LOYAL, REGULAR }   // label(): VIP/이탈 위험/신규/단골/일반
record CustomerSegment(int customerId, String customerName, int recency, int frequency,
                       int monetary, int orderCount, BigDecimal totalAmount,
                       LocalDateTime firstOrderAt, LocalDateTime lastOrderAt, Segment segment)
record SegmentSummary(Segment segment, int customerCount, BigDecimal revenue, double revenueShare)
record Admin(int id, String username, byte[] passwordHash, byte[] salt)
record SimEvent(LocalDateTime at, String customerName, String summary, BigDecimal amount,
                boolean accepted, String reason)
```

에러(`market.error`, 모두 `AppException extends RuntimeException`을 상속하고 `getMessage()`는 사용자에게 보여 줄 한국어):
- `ValidationException(String field, String message)`
- `NotFoundException(String entity, int id)`: 메시지는 `"<entity> #<id>을(를) 찾을 수 없습니다"`
- `ConflictException(String message)`
- `InsufficientStockException(List<Shortage> shortages)`. `record Shortage(int productId, String productName, int requested, int available)`
- `DataAccessException(String message, SQLException cause)`. `static DataAccessException of(SQLException e)`는 연결 실패(SQLState `08xxx`)이면 "데이터베이스에 연결할 수 없습니다. MySQL이 실행 중인지 확인해 주세요.", 계정 오류(`28xxx`)이면 db.properties 확인 안내, DB 없음(오류 코드 1049)이면 DB 없음 안내, 그 밖에는 "데이터 처리 중 오류가 발생했습니다."를 씁니다.
- `AuthException(String message, long lockedSeconds)`

DB(`market.db`):
- `interface ConnectionProvider { Connection get() throws SQLException; }`
- `@FunctionalInterface interface SqlWork<T> { T run(Connection c) throws SQLException; }`
- `final class Tx { Tx(ConnectionProvider p); <T> T read(SqlWork<T> w); <T> T write(SqlWork<T> w); }`: `write`는 autoCommit을 끄고, 성공하면 커밋, 예외가 나면 롤백합니다. `SQLException`은 `DataAccessException.of`로 감싸고, `AppException`은 그대로 다시 던집니다.
  - **규칙:** `SqlWork` 안에서는 DAO만 호출하고 다른 서비스 메서드는 호출하지 않습니다. 같은 스레드에서 Tx를 중첩하면 `IllegalStateException`이 납니다(두 번째 연결이 바깥 트랜잭션의 `FOR UPDATE` 잠금을 기다리는 교착을 막기 위함입니다).
- `record DbConfig(String host, int port, String user, String password, String database)`: `static DbConfig load(Path)`, `void save(Path)`, `String serverUrl()`, `String databaseUrl()`. 기본값은 `localhost`, `3306`, `root`, `shop_db`이고, host·database는 허용 문자만, port는 1~65535만 받으며 어기면 `ValidationException`입니다.  URL에는 `useUnicode=true&characterEncoding=utf8&connectionTimeZone=%2B09:00&forceConnectionTimeZoneToSession=true`를 붙입니다(MySQL 시간대 테이블이 없는 설치에서도 세션 시간대가 한국 시각이 되도록 이름 대신 오프셋을 씁니다).

이벤트(`market.event`):
- `sealed interface AppEvent permits ProductsChanged, CategoriesChanged, CustomersChanged, OrdersChanged, StockInsChanged`: 모두 필드 없는 record입니다.
- `final class EventBus { <E extends AppEvent> Runnable subscribe(Class<E> type, Consumer<E> h); void publish(AppEvent e); }`: 발행한 스레드에서 동기로 전달합니다. 반환된 `Runnable`을 실행하면 구독이 해제됩니다. 핸들러 예외는 로그만 남기고 다른 핸들러 전달은 계속합니다. UI 구독자는 직접 `SwingUtilities.invokeLater`로 감쌉니다.

유틸(`market.util`):
- `Inputs.parseMoney(String field, String raw) -> BigDecimal`: 앞뒤 공백, 세 자리마다 찍은 쉼표, 전각 숫자를 허용합니다(`12,5`, `1 2`처럼 자리가 맞지 않는 쉼표·숫자 사이 공백은 거부). 0 이상 99,999,999.99 이하이고 소수점 둘째 자리까지입니다. 지수 표기는 거부합니다. 돌려주는 값은 항상 scale 2입니다.
- `Inputs.parseQuantity(String field, String raw) -> int`: 0 이상 1,000,000 이하
- `Inputs.parseId(String field, String raw) -> int`: 1 이상
- `Inputs.requireText(String field, String raw, int maxLen) -> String`: trim 후 빈 값을 거부합니다.
- `Inputs.optionalText(String field, String raw, int maxLen) -> String`: 빈 값이면 null. 필드 이름이 없는 `optionalText(String raw, int maxLen)`도 있습니다
- `requireText`/`optionalText`는 앞뒤의 유니코드 공백과 폭 없는 공백(U+200B), BOM을 지운 뒤 판정합니다
- 위 메서드는 실패하면 모두 `ValidationException(field, "<한국어 이유>")`을 던집니다.
- `record CsvColumn<T>(String header, Function<T, String> value)`
- `CsvExporter.write(Path file, List<T> rows, List<CsvColumn<T>> columns) throws IOException`: UTF-8 BOM(Excel 한글 호환), CRLF, RFC 4180 따옴표 처리를 합니다. `=`, `+`, `-`, `@`, 탭, CR로 시작하는 값 앞에는 `'`를 붙이되, `-1500.50` 같은 순수 숫자는 그대로 둡니다. 임시 파일에 쓴 뒤 옮기므로 실패하면 파일이 남지 않습니다.
- `interface Clock { LocalDateTime now(); static Clock system(); }`: 테스트에서 시간을 고정할 때 씁니다.

DAO 인터페이스(`market.dao`, 모든 메서드의 첫 인자는 `Connection c`이고 `throws SQLException`):
```java
interface ProductDao {
  int insert(Connection c, ProductDraft d);
  boolean updatePriceAndStock(Connection c, int id, BigDecimal price, int stock);
  boolean updateDetails(Connection c, int id, String name, String description);
  boolean update(Connection c, int id, ProductDraft d);
  boolean delete(Connection c, int id);
  Optional<Product> findById(Connection c, int id);
  List<Product> search(Connection c, ProductQuery q);
  Map<Integer, Integer> lockStocks(Connection c, List<Integer> sortedIds);   // SELECT … FOR UPDATE
  void addStock(Connection c, int id, int delta);
  boolean isReferenced(Connection c, int id);        // order_items 또는 stock_ins
  ProductStats stats(Connection c);
  List<CategoryStats> statsByCategory(Connection c);
}
interface CategoryDao { int insert(Connection c, String name); boolean rename(Connection c, int id, String name);
  boolean delete(Connection c, int id); List<Category> findAll(Connection c); Optional<Category> findById(Connection c, int id); }
interface CustomerDao { int insert(Connection c, CustomerDraft d); boolean update(Connection c, int id, CustomerDraft d);
  boolean delete(Connection c, int id); Optional<Customer> findById(Connection c, int id);
  List<Customer> search(Connection c, String keyword, int limit); boolean hasOrders(Connection c, int id);
  List<Customer> findAll(Connection c); }
interface OrderDao { int insertOrder(Connection c, int customerId, LocalDateTime at, OrderStatus s, BigDecimal total);
  void insertItem(Connection c, int orderId, int productId, int qty, BigDecimal unitPrice);
  Optional<Order> findById(Connection c, int id); List<Order> search(Connection c, OrderQuery q);
  boolean updateStatus(Connection c, int id, OrderStatus s); }
interface StockInDao { int insert(Connection c, int productId, int qty, StockInStatus s, LocalDate expected, String memo);
  boolean markReceived(Connection c, int id, LocalDateTime at); Optional<StockIn> findById(Connection c, int id);
  List<StockIn> findAll(Connection c, StockInStatus filterOrNull); }
interface SalesDao { List<SaleRecord> history(Connection c, LocalDate from, LocalDate to, Integer productIdOrNull); }
interface AnalyticsDao { DashboardKpi kpi(Connection c, LocalDate today);
  List<DailySales> daily(Connection c, LocalDate from, LocalDate to);
  Map<Integer, Double> avgDailySales(Connection c, LocalDate today, int windowDays);
  Map<Integer, Integer> plannedIncoming(Connection c);
  List<CustomerSegment> rfm(Connection c, LocalDate today, int windowDays); }   // segment는 null로 채움
interface AdminDao { Optional<Admin> findByUsername(Connection c, String u); int insert(Connection c, String u, byte[] hash, byte[] salt);
  int count(Connection c); }
```

서비스 인터페이스(`market.service`, 입력 검증 실패는 `ValidationException`, 대상이 없으면 `NotFoundException`):
```java
interface ProductService { Product create(ProductDraft d); Product updatePriceAndStock(int id, BigDecimal price, int stock);
  Product updateDetails(int id, String name, String description); Product update(int id, ProductDraft d);
  void delete(int id); Product get(int id); List<Product> searchByName(String keyword); List<Product> search(ProductQuery q); }
interface CategoryService { Category create(String name); Category rename(int id, String name); void delete(int id); List<Category> list(); }
interface StatsService { ProductStats productStats(); List<CategoryStats> categoryStats(); }
interface CustomerService { Customer create(CustomerDraft d); Customer update(int id, CustomerDraft d); void delete(int id);
  Customer get(int id); List<Customer> search(String keyword); List<Customer> list(); }
interface OrderService { Order place(int customerId, List<OrderLine> lines); Order cancel(int orderId);
  Order changeStatus(int orderId, OrderStatus next); Order get(int id); List<Order> search(OrderQuery q); }
interface StockInService { StockIn plan(int productId, int qty, LocalDate expected, String memo); StockIn receive(int id);
  List<StockIn> list(StockInStatus filterOrNull); int planAll(List<StockForecast> forecasts); }
interface SalesService { List<SaleRecord> history(LocalDate from, LocalDate to, Integer productIdOrNull); }
interface AnalyticsService { DashboardKpi kpi(); List<DailySales> daily(int days); }
interface ForecastService { int WINDOW_DAYS = 14; int COVER_DAYS = 14; List<StockForecast> forecast(); }
interface SegmentService { int WINDOW_DAYS = 180; List<CustomerSegment> segments(); List<SegmentSummary> summary(); }
interface SimulatorService { void start(int ordersPerMinute); void stop(); boolean isRunning(); void setRate(int ordersPerMinute);
  Runnable addListener(Consumer<SimEvent> l); }
interface AuthService { Admin login(String username, char[] password); void createAdmin(String username, char[] password);
  void ensureDefaultAdmin(); }
```

`AppContext`는 `AppContext(DbConfig cfg)` 생성자에서 `ConnectionProvider`, `Tx`, `EventBus`, `Clock`, 모든 DAO 구현과 서비스 구현을 조립합니다. 서비스마다 getter가 있습니다(`products()`, `categories()`, `stats()`, `customers()`, `orders()`, `stockIns()`, `sales()`, `analytics()`, `forecast()`, `segments()`, `simulator()`, `auth()`, `events()`, `clock()`). 아직 구현이 없는 서비스는 워커가 `impl/` 클래스를 추가할 때 AppContext의 해당 한 줄을 바꿉니다. 그 전까지는 `UnsupportedOperationException`을 던지는 자리표시자가 들어 있습니다.

- [ ] **Step 1: 실패하는 테스트를 작성합니다**

- `TxTest.commitsOnSuccess`: `write`로 insert한 뒤 다른 연결에서 1행이 보입니다.
- `TxTest.rollsBackOnAppException`: insert 후 `ValidationException`을 던지면 0행이고, 같은 예외가 다시 던져집니다.
- `TxTest.wrapsSqlException`: 잘못된 SQL이면 `DataAccessException`이 납니다.
- `DbConfigTest.loadsDefaultsAndUrl`: 빈 파일을 읽으면 `databaseUrl()`이 `jdbc:mysql://localhost:3306/shop_db?`로 시작합니다.
- `DbConfigTest.roundTrip`: save한 뒤 load하면 같은 값입니다.
- `DataAccessExceptionTest.closedPortGivesKoreanMessage`: 포트 1에 접속하면 메시지에 "연결할 수 없습니다"가 들어 있습니다.
- `InputsTest`: 아래 표대로 확인합니다.

| 메서드 | 입력 | 기대 |
|---|---|---|
| `parseMoney` | `" 12,000 "` | `12000` |
| `parseMoney` | `"３０００"` | `3000` |
| `parseMoney` | `"19.99"` | `19.99` |
| `parseMoney` | `"1e10"` | 예외 |
| `parseMoney` | `"-1"` | 예외 |
| `parseMoney` | `"abc"` | 예외 |
| `parseMoney` | `""` | 예외 |
| `parseMoney` | `"100000000"` | 예외 |
| `parseMoney` | `"1.234"` | 예외 |
| `parseQuantity` | `"7"` | `7` |
| `parseQuantity` | `"-3"` | 예외 |
| `parseQuantity` | `"1.5"` | 예외 |
| `parseQuantity` | `"1000001"` | 예외 |
| `requireText` | `"  "` | 예외 |
| `requireText` | 101자 (max 100) | 예외 |

  예외가 날 때는 항상 `ValidationException`이고, `field`가 인자로 준 값과 같습니다.
- `CsvExporterTest.escapesAndGuards`: 값 `a,b`, `say "hi"`, `줄\n바꿈`, `=SUM(A1)`을 쓰고 파일을 바이트로 읽습니다. BOM `EF BB BF`로 시작하고, 각각 `"a,b"`, `"say ""hi"""`, `"줄\n바꿈"`, `'=SUM(A1)`로 쓰였는지 확인합니다.
- `EventBusTest`: 구독 후 발행하면 1회 전달되고, 해제 후에는 0회입니다. 예외를 던지는 핸들러가 있어도 두 번째 핸들러는 받습니다.

- [ ] **Step 2: 실패를 확인합니다**

Run: `./check.sh test market.db.TxTest market.util.InputsTest market.util.CsvExporterTest`
Expected: 컴파일 실패 또는 FAIL

- [ ] **Step 3: 위 Interfaces의 타입과 구현을 작성합니다**

DAO·서비스 인터페이스는 선언만 합니다. `TestDb.fresh()`는 `shop_db_test`를 DROP한 뒤 CREATE하고, `SchemaInitializer`(C3)를 호출합니다. C3 전까지는 `products` 테이블 하나만 만듭니다.

- [ ] **Step 4: 통과를 확인합니다**

Run: `./check.sh all`
Expected: PASS, 경고 0

- [ ] **Step 5: PR을 올리고 병합한 뒤 워커에게 계약 확정을 알립니다**

```bash
git switch -c c2/core && git add -A && git commit -m "코어 계층과 DAO·서비스 인터페이스를 확정했습니다 (#C2)" && gh pr create --fill
```

### Task C3: 스키마와 초기화

**Files:**
- Create: `res/schema.sql`, `src/market/db/SchemaInitializer.java`, `sql/schema.sql`(복사본)
- Test: `test/market/db/SchemaInitializerTest.java`

**Interfaces:**
- Produces: `SchemaInitializer(DbConfig cfg)` / `void initialize()`. DB가 없으면 만들고, 테이블을 만들거나 기존 `products`를 마이그레이션합니다. 여러 번 실행해도 결과가 같습니다.

- [ ] **Step 1: 실패하는 테스트를 작성합니다**

- `createsAllTablesOnEmptyServer`: 7개 테이블(`products, categories, customers, orders, order_items, stock_ins, admins`)이 있습니다.
- `migratesLegacyProductsKeepingRows`: 원본 DDL로 `products`를 만들고 2행을 넣은 뒤 initialize합니다. 2행이 남아 있고, `category_id, safety_stock(기본 10), lead_time_days(기본 3), created_at, updated_at` 열이 있습니다.
- `idempotent`: 두 번 실행해도 예외가 없습니다.
- `rejectsNegativeStock`: `UPDATE products SET stock=-1`이 `SQLException`(CHECK 위반)으로 실패합니다.
- `restrictsReferencedDelete`: 주문 상세가 있는 상품을 `DELETE`하면 `SQLIntegrityConstraintViolationException`이 납니다.

- [ ] **Step 2: 실패를 확인합니다**

Run: `./check.sh test market.db.SchemaInitializerTest`. Expected: FAIL

- [ ] **Step 3: `schema.sql`과 `SchemaInitializer`를 작성합니다**

- 열과 인덱스는 설계 문서 7장 그대로입니다.
- 마이그레이션은 `information_schema.COLUMNS`를 조회해 없는 열만 `ALTER TABLE … ADD COLUMN`합니다. MySQL 8.0에는 `ADD COLUMN IF NOT EXISTS`가 없으므로 이렇게 합니다.
- CHECK 제약과 외래키도 없을 때만 추가합니다.
- 스크립트는 `;` 단위로 나눠 실행합니다.

- [ ] **Step 4: 통과를 확인합니다**

Run: `./check.sh test market.db.SchemaInitializerTest`. Expected: PASS

- [ ] **Step 5: 커밋하고 PR을 올립니다**

### Task C4: 가상 데이터

**Files:**
- Create: `tools/market/tools/SeedGenerator.java`, `res/seed.sql`, `sql/seed.sql`, `src/market/db/SeedLoader.java`
- Test: `test/market/db/SeedLoaderTest.java`

**Interfaces:**
- Produces: `SeedLoader(ConnectionProvider p)` / `boolean seedIfEmpty()`. `orders`가 0건일 때만 `seed.sql`을 실행하고, 실행했으면 true를 돌려줍니다. `void reseed()`는 `order_items, orders, stock_ins, customers`와 시드로 넣은 상품·카테고리를 지우고 다시 넣습니다. 사용자가 직접 넣은 상품은 남깁니다.
- `seed.sql`은 `NOW()` 상대 날짜(`NOW() - INTERVAL n DAY + INTERVAL m MINUTE`)만 씁니다.

- [ ] **Step 1: 실패하는 테스트를 작성합니다**

- `seedsWhenEmpty`: 이후 카테고리 6개, 상품 40개 이상, 고객 120명 이상, 주문 2,000건 이상이 있습니다. 모든 주문은 최근 90일 안에 있습니다.
- `keepsExistingProducts`: 시드 전에 넣은 상품 "기존상품"이 시드 후에도 남아 있습니다.
- `noopWhenOrdersExist`: 두 번째 호출은 false를 돌려주고 주문 수가 그대로입니다.
- `hasCriticalStock`: 시드 직후 최근 14일 일평균으로 계산한 남은 일수가 3일 이하인 상품이 3개 이상입니다(SQL로 직접 계산).
- `ledgerConsistent`: 상품마다 `stock ≥ 0`이고, 주문 총액이 상세 합계와 같습니다.

- [ ] **Step 2: 실패를 확인합니다**

Run: `./check.sh test market.db.SeedLoaderTest`. Expected: FAIL

- [ ] **Step 3: `SeedGenerator`를 작성하고 `seed.sql`을 생성합니다**

- `Random(20261211)`으로 고정해서 실행할 때마다 같은 결과가 나오게 합니다.
- 요일 편차를 둡니다(주말 1.3배). 90일 동안 매출이 1.6배까지 오르는 추세를 넣습니다.
- 품절 임박 상품 5개의 재고를 낮게 잡습니다.
- 주문 상태는 날짜에 따라 정합니다. 취소는 약 8%이고, 오늘~2일 전은 결제 완료 위주, 3~9일 전은 배송 중 위주, 그보다 오래된 주문은 배송 완료입니다(오래된 주문이 결제 완료로 남는 비현실성을 없애려고 처음 계획의 고정 비율에서 바꿨습니다).
- 오늘 주문은 0시부터 불러온 시각 사이에 놓습니다(자정 직후에 불러와도 오늘 주문이 있고 미래 주문이 없습니다).
- 가상 고객 이메일은 `seed.cNNN@example.com`이라 사용자가 등록한 고객과 겹치지 않습니다. 다시 만들기는 이름과 설명이 모두 카탈로그와 같은 상품만 지우며, 시뮬레이터를 멈춘 뒤 호출합니다(W5 설정 화면).
- 고객 이름은 가상 성과 이름 조합이고, 이메일은 `@example.com`, 전화번호는 `010-0000-xxxx` 형식입니다.
- `seed.sql`에는 관리자 행을 넣지 않습니다. 기본 관리자는 W5의 `AuthService.ensureDefaultAdmin()`이 앱 시작 때 만들고, 그 확인은 W5 테스트(`ensureDefaultAdminOnce`)가 맡습니다.

Run: `./check.sh build && java -cp out/tools:out/main market.tools.SeedGenerator res/seed.sql && cp res/seed.sql sql/seed.sql`

- [ ] **Step 4: 통과를 확인합니다**

Run: `./check.sh test market.db.SeedLoaderTest`. Expected: PASS

- [ ] **Step 5: 커밋하고 PR을 올립니다**

### Task C5: 통합과 Main 마무리 (M3)

**Files:**
- Modify: `src/market/Main.java`, `src/market/app/AppContext.java`
- Create: `src/market/ui/shell/DbSetupDialog.java` (디자인 컴포넌트 사용)
- Test: `test/market/MainFlowTest.java`

시작 흐름은 다음과 같습니다.
1. 인자가 `console`이면 `ConsoleApp`(W1)으로 갑니다.
2. 아니면 테마를 설치합니다.
3. `db.properties`를 읽습니다. 없거나 연결에 실패하면 `DbSetupDialog`로 입력받아 저장합니다.
4. `SchemaInitializer.initialize()`, `SeedLoader.seedIfEmpty()`, `auth.ensureDefaultAdmin()`을 실행합니다.
5. `LoginDialog`(W5)를 띄웁니다.
6. `AppShell`(D5)을 엽니다. 창을 닫으면 `simulator.stop()`을 호출합니다.

- [ ] **Step 1:** `MainFlowTest.bootstrapsFreshDb`를 작성합니다. 헤드리스로 `Main.bootstrap(DbConfig)`(UI 제외 부분을 분리한 정적 메서드)를 빈 서버에 호출한 뒤 주문이 2,000건 이상이고 admin이 1명인지 확인합니다.
- [ ] **Step 2:** FAIL을 확인합니다. → **Step 3:** 구현합니다. → **Step 4:** `./check.sh all`이 PASS인지 확인합니다.
- [ ] **Step 5:** 모든 워커 PR이 병합된 상태에서 `./run.sh`로 로그인부터 모든 화면 이동까지 직접 확인합니다. `./run.sh console`로 메뉴 1~5도 확인합니다.
- [ ] **Step 6:** 커밋하고 PR을 올립니다.

### Task C6: 보고서·README·제출 (M3, G3)

**Files:**
- Create: `README.md`(최종), `README.txt`(제출용, 같은 내용의 일반 텍스트), `docs/report/report.docx`, `docs/report/report.pdf`, `screenshots/*.png`, `scripts/make-submission.sh`

- [ ] **Step 1:** README에 다음을 씁니다.
  - 요구 환경: JDK 17 이상, MySQL 8.0
  - `db.properties.example`을 복사해 비밀번호를 넣는 방법
  - `run.bat`/`run.sh`, 콘솔 모드 실행법
  - 기본 관리자 계정
  - 테스트 실행법(`fetch-dev-deps`, `check`)
  - CI 배지, 라이브러리와 라이선스
- [ ] **Step 2:** Q3의 추적표에 따라 기능별 캡처를 `screenshots/`에 1배 PNG로 저장합니다. 파일 이름은 `A01_전체조회_light.png` 형식입니다.
- [ ] **Step 3a: ERD를 생성합니다**

`tools/market/tools/ErdGenerator.java`를 작성합니다.
- 실제 `shop_db`의 `information_schema`(COLUMNS, KEY_COLUMN_USAGE)를 읽어 Mermaid `erDiagram`을 `docs/erd.mmd`로 출력합니다.
- 각 테이블의 열과 자료형, PK/FK, 관계 카디널리티(FK 쪽 다수)를 표시합니다.
- 기존 `products` 열과 새로 추가한 열을 구분할 수 있게 주석을 붙입니다.

`npx -y @mermaid-js/mermaid-cli -i docs/erd.mmd -o docs/report/erd.png -b transparent`로 PNG를 만들어 보고서의 "데이터베이스 설계" 절에 넣습니다.

Run: `./check.sh build && java -cp out/tools:out/main:lib/* market.tools.ErdGenerator docs/erd.mmd`
Expected: 테이블 7개와 외래키 관계 5개(categories–products, customers–orders, orders–order_items, products–order_items, products–stock_ins)가 들어 있습니다. `grep -c '||--o{' docs/erd.mmd`의 결과가 5입니다.

- [ ] **Step 3:** docx 스킬로 보고서를 A4 3~5쪽으로 씁니다. 설계 문서 12장의 항목 순서를 따르고, 대표 기능 3개(C2, C1, A12)를 앞에 둡니다. 다음 표도 넣습니다.
  - 기존 코드 결함과 개선 표
  - 계층과 패턴 표
  - ArchUnit 규칙
  - 테스트 결과표와 불변식·부하 수치(Q3)
  - CI 결과
  - AI 활용 내역(`docs/ai-log.md` 요약)

  PDF로도 저장합니다.
- [ ] **Step 3b: 용량 예산을 지킵니다**

zip 10MB 예산은 다음과 같습니다(압축 후 추정).

| 항목 | 예산 |
|---|---|
| `lib/` jar (커넥터 약 2.4MB, FlatLaf 계열 약 1.8MB) | 4.3MB |
| 글꼴 서브셋 3종 (D1에서 KS X 1001 한글 2,350자 + 라틴) | 1.2MB 이하 |
| 소스, SQL, 테스트, 도구, 스크립트, README | 0.6MB |
| 보고서 PDF (본문 이미지는 JPEG 품질 80) | 1.5MB |
| 캡처 (1440폭 1배 JPEG 품질 80, 기능별 1장, 약 20장) | 2.0MB |

- 보고서는 zip에 PDF만 넣습니다. docx는 LMS 보고서 첨부와 GitHub 저장소에 둡니다.
- 예산을 넘으면 다음 순서로 줄입니다.
  1. 캡처를 대표 화면 위주로 줄이고, 나머지는 GitHub 저장소의 `screenshots/`에 둡니다. README.txt에 링크를 적습니다.
  2. 그래도 넘으면 교수님 메일로 전체 캡처를 따로 보냅니다(사용자 확인 후).
- 실행에 필요한 코드, jar, SQL, 보고서는 어떤 경우에도 zip에 남깁니다.

- [ ] **Step 4:** `make-submission.sh`를 작성하고 실행합니다.
  - `2021203033_박건하_기말과제.zip` 안에 `src/ res/ lib/ sql/ test/ tools/ config/ legacy/ screenshots/ report/(pdf) run.sh run.bat check.sh check.bat scripts/ db.properties.example README.txt`를 담습니다.
  - 마지막에 다음을 검사합니다: 10MB 이하, 실제 비밀번호 미포함(`scripts/scan-secrets.sh`), BOM 없음, `.class`·`__MACOSX`·`.DS_Store` 없음.
  - LMS용으로 같은 zip, `report.pdf`, `ai-log.pdf`를 따로 준비합니다.

  Expected: 검사가 모두 OK이고 용량이 출력됩니다.
- [ ] **Step 5:** zip을 빈 폴더에 풀고, 빈 MySQL(새 DB 이름)에서 `run.sh`로 처음부터 실행되는지 확인합니다. 윈도우는 CI의 windows 잡 결과로 확인합니다.
- [ ] **Step 6:** 최종본을 `univ-2026-2/java-programming/assignments/final-project/`에 복사하고 커밋합니다.

---

## QA 세션

### Task Q1: CI·린트·아키텍처 규칙

**Files:**
- Create: `.github/workflows/ci.yml`, `config/checkstyle.xml`, `config/pmd.xml`, `test/market/arch/LayerRulesTest.java`, `docs/review-brief.md`(완성)
- Modify: `check.sh`, `check.bat`의 `lint` 부분

**Interfaces:**
- Produces: `./check.sh lint`의 완성본, CI 잡 이름 `build-windows`(main 보호 규칙의 필수 검사). 처음에는 우분투·윈도우·macOS 세 잡이었으나, 제출물이 윈도우에서 실행되고 개발은 맥에서 로컬로 검증하므로 2026-12-11에 윈도우 잡만 남겼습니다

- [ ] **Step 1: 실패하는 아키텍처 테스트를 작성합니다**

`LayerRulesTest`는 ArchUnit의 `@AnalyzeClasses(packages="market")`를 씁니다. 규칙은 다음과 같습니다.
- `uiDoesNotTouchPersistence`: `market.ui..`가 `market.dao..`, `market.db..`, `java.sql..`에 의존하지 않습니다.
- `daoIsolated`: `market.dao..`가 `market.service..`, `market.ui..`에 의존하지 않습니다.
- `domainIsPure`: `market.domain..`은 `java..`와 `market.domain..`에만 의존합니다.
- `servicesUseDaoInterfaces`: `market.service..`가 `market.dao.jdbc..`에 의존하지 않습니다.
- `systemOutOnlyInConsole`: `market.console..` 밖에서 `System.out`에 접근하지 않습니다.
- `noPrintStackTrace`: `Throwable.printStackTrace()`를 호출하지 않습니다.

임시 위반 클래스로 각 규칙이 실패하는지 확인한 뒤 그 클래스를 지웁니다.

- [ ] **Step 2: Checkstyle·PMD 규칙을 작성합니다**

**Checkstyle**
- 이름 규칙, `AvoidStarImport`, `UnusedImports`
- `MissingJavadocType`과 `MissingJavadocMethod`(public만)
- `NeedBraces`, `EmptyCatchBlock`
- 줄 길이는 google-java-format 기준(100)
- 뺀 규칙: private 필드 Javadoc, 매직 넘버, final 매개변수

**PMD**
- bestpractices, errorprone, design 일부
- `AvoidPrintStackTrace`, `EmptyCatchBlock`, `UnusedPrivateField`, `UnusedLocalVariable`
- `CyclomaticComplexity`는 메서드 15 기준

규칙을 예외 처리할 때는 `// NOPMD: <이유>` 또는 `@SuppressWarnings("checkstyle:…") // <이유>`로 적습니다.

- [ ] **Step 3: CI를 작성합니다**

- push와 PR에서 실행합니다.
- ubuntu: `services: mysql:8.0` 컨테이너, `MARKET_TEST_DB_*` 환경 변수, `./check.sh all`, 스냅샷 산출물 업로드
- windows-latest와 macos-latest: MySQL 설치를 시도합니다. 실패하면 `MARKET_SKIP_DB_TESTS=1`로 DB 테스트를 건너뛰고 build, lint, DB 없는 테스트만 돌립니다.
- JUnit DB 테스트 클래스에는 `@Tag("db")`를 붙이고, 이 환경 변수가 있으면 태그를 제외합니다.
- JDK 17(temurin)로 컴파일과 테스트를 해서 `--release 17` 호환을 실제로 확인합니다.

- [ ] **Step 4: 확인합니다**

Run: `./check.sh lint && ./check.sh test market.arch.LayerRulesTest`. Expected: PASS
푸시한 뒤 Run: `gh run watch`. Expected: 세 잡 모두 성공입니다. 윈도우와 macOS에서 DB 테스트를 건너뛰었다면 그 사실을 `docs/traceability.md` 메모에 적습니다.

- [ ] **Step 5: main 보호를 설정합니다**

Run: `gh api -X PUT repos/keonhapark/market-console/branches/main/protection` (필수 검사: 세 잡, PR 필수, 승인 1명은 사용자 혼자라 0으로 둡니다. 독립 검토는 PR 코멘트로 남깁니다)

- [ ] **Step 6: `review-brief.md`를 완성합니다**

검토할 때 확인할 것은 다음과 같습니다.
- 설계 문서의 해당 기능 명세와 대조
- G1 완료 기준
- Global Constraints
- 고정 문자열 결과
- 예외 처리 범위(입력 사례 표가 실제 테스트와 일치하는지)
- 트랜잭션 경계
- EDT 위반

검토 결과는 "차단/권고/칭찬" 세 묶음으로 PR에 코멘트로 남깁니다. 설계 문서 11장의 변경 유형별 검토 에이전트 표도 옮겨 적습니다.

- [ ] **Step 7:** 커밋하고 PR을 올립니다.

### Task Q2: 불변식·부하·스냅샷·성능 게이트

**Files:**
- Create: `test/market/gate/InvariantsTest.java`, `test/market/gate/ConcurrencyStressTest.java`, `test/market/gate/LedgerChecker.java`, `tools/market/tools/SnapshotRunner.java`, `tools/market/tools/GlassPerf.java`
- Modify: `check.sh`의 `snapshots`, `perf` 하위 명령, `ci.yml`(perf와 snapshots 단계)

**Interfaces:**
- Consumes: C2 서비스 인터페이스, D3 `GlassRenderer`, D5 `PageRegistry`와 `Page`
- Produces: `LedgerChecker.check(ConnectionProvider p) -> List<String> violations` (빈 목록이면 통과)

- [ ] **Step 1: 불변식 테스트를 작성합니다**

`InvariantsTest.mixedScenarioKeepsLedger`는 시드를 넣은 테스트 DB에서 아래 시나리오를 실행한 뒤 `LedgerChecker`의 위반이 0건인지 확인합니다.
- 주문 50건
- 취소 10건
- 입고 예정 5건과 확정 3건
- 상품 가격 변경 5건

`LedgerChecker`가 확인하는 것은 다음과 같습니다.
- 모든 상품에서 `stock ≥ 0`
- 주문마다 `total_amount = Σ quantity×unit_price`
- 상품마다 `현재 재고 = 기준 재고 + Σ 입고 확정 − Σ 취소 안 된 주문 수량`. 기준 재고는 시나리오 시작 시점의 스냅숏입니다.

- [ ] **Step 2: 부하 테스트를 작성합니다**

`ConcurrencyStressTest.eightThreadsNeverOversell`는 재고 100개인 상품 하나에 스레드 8개가 각각 1개씩 주문을 50번 넣습니다(총 400번 시도). 확인할 것은 다음과 같습니다.
- 성공 수가 정확히 100입니다.
- 실패는 전부 `InsufficientStockException`입니다.
- 최종 재고는 0입니다.
- 30초 안에 끝납니다.
- `LedgerChecker` 위반이 0건입니다.

교착 상태 검사도 둡니다. `crossOrderNoDeadlock`은 상품 A·B를 서로 반대 순서로 담은 주문을 동시에 넣어도 모두 끝나는지 확인합니다.

- [ ] **Step 3: 스냅샷과 성능 도구를 작성합니다**

**`SnapshotRunner`**
- `PageRegistry`의 모든 화면을 라이트/다크 × 너비 1440, 1100, 800 × 높이 900으로 오프스크린 렌더링합니다.
- `build/snapshots/<page>_<theme>_<w>.png`와 모음 `build/snapshots/contact-sheet.png`를 만듭니다.

**`GlassPerf`**
- 1440×900 셸을 렌더링한 상태에서 유리 구성요소 전체를 120프레임 다시 그리고, 프레임 시간의 p95를 출력합니다.
- 기준은 p95 16ms 이하입니다. CI에서는 1배로, 로컬에서는 2배로 측정하고, 2배일 때도 16ms를 목표로 합니다.
- 기준을 넘으면 종료 코드 1을 돌려줍니다.

- [ ] **Step 4: 확인합니다**

Run: `./check.sh test market.gate.InvariantsTest market.gate.ConcurrencyStressTest && ./check.sh snapshots && ./check.sh perf`
Expected: 테스트가 PASS이고, `contact-sheet.png`가 생성되고, `p95=…ms PASS`가 출력됩니다.

- [ ] **Step 5:** 커밋하고 PR을 올립니다. 이후 워커 PR마다 QA는 아래 순서로 진행합니다.
  1. CI 결과를 확인합니다.
  2. 스냅샷 모음을 봅니다.
  3. 새 서브에이전트에게 `review-brief.md`로 검토를 맡깁니다.
  4. 검토 결과를 PR에 코멘트로 남깁니다.
  5. 차단 지적이 없으면 병합을 승인합니다.

### Task Q3: 추적표와 테스트 결과표

**Files:**
- Create: `docs/traceability.md`, `docs/test-results.md`, `scripts/junit-summary.sh`

- [ ] **Step 1:** `junit-summary.sh`를 작성합니다. JUnit 콘솔 런처의 `--reports-dir` XML을 읽어 클래스별 통과·실패·건너뜀 수를 마크다운 표로 출력합니다.
- [ ] **Step 2:** `traceability.md`를 작성합니다. A01~A15, C1~C4, 기존 기능 4개, 예외 처리 항목(입력 검증, 참조 삭제, 재고 부족, DB 연결 실패, 로그인 잠금)마다 한 행씩 둡니다. 열은 `요구사항 | 구현 클래스 | 테스트(클래스.메서드) | 캡처 파일 | 보고서 절`입니다. 빈 칸은 없어야 합니다.
- [ ] **Step 3:** `test-results.md`를 작성합니다. 내용은 다음과 같습니다.
  - 기능별 입력 사례 표(각 워커 이슈의 표 모음)
  - 불변식과 부하 수치(시도 400, 성공 100, 소요 시간)
  - 성능 p95
  - CI 잡별 결과와 링크
- [ ] **Step 4:** 확인합니다. Run: `grep -c '| *|' docs/traceability.md`. Expected: `0` (빈 칸 없음)
- [ ] **Step 5:** 커밋하고 PR을 올립니다.

---

## 디자인 세션

디자인 세션의 작업 기준은 시안 캔버스(https://claude.ai/artifact/5NRabzQF6m9caFANQq4zwE)입니다. 시안 A가 라이트, B가 다크이고, 실험 데모가 `spike/GlassSpike.java`(univ-2026-2 저장소의 `java-programming/assignments/final-project/spike/`)에 있습니다. 화면 세부는 캔버스에서 먼저 고친 뒤 Java로 옮깁니다. 작업한 공용 API는 `docs/ui-components.md`에 시그니처와 예시 한 줄씩으로 정리해서 워커가 읽게 합니다.

### Task D0: 주요 화면 시안 (D1~D4와 병렬)

워커가 화면 배치를 제각각 정하지 않도록, 같은 캔버스에 화면 시안을 라이트 기준으로 추가합니다. 대상 화면은 다음과 같습니다.
- 상품(W1)
- 주문과 새 주문 대화상자(W2)
- 시뮬레이터(W2)
- 고객 등급(W3)
- 재고 예측(W4)
- 로그인과 명령 팔레트(W5)
- 사이드바 접힘 상태와 다크 테마 대시보드 각 1장

시안에 들어가는 요소와 문구는 이 계획의 해당 W Task 절을 따릅니다. 끝나면 각 워커 이슈에 해당 아트보드 링크를 댓글로 남깁니다. 완료 기준은 화면마다 아트보드 1장 이상이고, 워커는 D5 병합 뒤 화면 작업을 할 때 이 시안을 기준으로 삼습니다.

### Task D1: 테마·글꼴·아이콘

**Files:**
- Create: `src/market/ui/theme/{Theme,ThemeMode,Tokens,Fonts,Icons,DynamicPalette}.java`, `res/theme/FlatLaf.properties`, `res/theme/FlatLightLaf.properties`, `res/theme/FlatDarkLaf.properties`, `res/fonts/*`, `res/icons/*.svg`
- Test: `test/market/ui/theme/ThemeTest.java`, `test/market/ui/theme/ContrastTest.java`

**Interfaces (Produces):**
- `enum ThemeMode { LIGHT, DARK, SYSTEM }`
- `Theme.install(ThemeMode mode, Color seed)`: FlatLaf를 설정하고 토큰을 다시 계산한 뒤, 열린 창을 `FlatLaf.updateUI()`와 색 전환 애니메이션으로 갱신합니다.
- `Theme.tokens() -> Tokens`, `Theme.addListener(Runnable) -> Runnable`(해제용), `Theme.mode()`, `Theme.isDark()`
- `record Tokens(Color bg, Color surface, Color surfaceAlt, Color border, Color text, Color textMuted, Color accent, Color onAccent, Color accentSoft, Color success, Color warning, Color danger, Color successSoft, Color warningSoft, Color dangerSoft, int radiusSm, int radiusMd, int radiusLg, int space1 … space8)`
- `Fonts.regular(float size)`, `Fonts.semibold(float)`, `Fonts.bold(float)`, `Fonts.numeric(float)`(숫자 폭이 일정한 글꼴)
- `Icons.get(String name, int size) -> Icon`(현재 텍스트 색), `Icons.get(String name, int size, Color c)`. 이름은 Lucide 원래 이름입니다(`layout-dashboard`, `package`, `tags`, `shopping-cart`, `truck`, `receipt`, `users`, `trending-up`, `crown`, `zap`, `settings`, `search`, `plus`, `download`, `log-out`, `sun`, `moon`, `panel-left-close` 등).
- `DynamicPalette.from(Color seed, boolean dark) -> Tokens`의 강조색 부분. material-color-utilities의 Java 구현(`SchemeTonalSpot`)을 씁니다. 기본 seed는 `#4F46E5`이고, 이때 시안 A/B의 값과 가깝게 맞춥니다.

- [ ] **Step 1: 실패하는 테스트를 작성합니다**

- `ThemeTest.switchesModeAndNotifies`: 리스너가 1회 호출되고 `isDark()`가 바뀝니다.
- `ThemeTest.defaultSeedMatchesMockup`: 라이트에서 `accent`가 `#4F46E5`와 ΔE 10 이내입니다.
- `ContrastTest.textPassesAA`: 라이트/다크 각각 `text`와 `textMuted`가 `bg`·`surface` 대비 4.5:1 이상입니다. 임의의 seed 5개에서 `onAccent` 대 `accent`도 4.5:1 이상입니다.

- [ ] **Step 2:** FAIL을 확인합니다. Run: `./check.sh test market.ui.theme.ThemeTest market.ui.theme.ContrastTest`
- [ ] **Step 3:** 구현합니다. 시안 A/B의 색, 간격, 반경, 글꼴 크기를 토큰으로 옮기고, FlatLaf 속성 파일에 `@accentColor`, `Component.arc`, `Button.arc`, `TextComponent.arc` 등을 설정합니다.
- [ ] **Step 4:** PASS를 확인합니다.
- [ ] **Step 5:** 커밋하고 PR을 올립니다.

### Task D2: 스프링 모션

**Files:**
- Create: `src/market/ui/motion/{Spring,SpringSpec,Animator,Animation}.java`
- Test: `test/market/ui/motion/SpringTest.java`

**Interfaces (Produces):**
- `record SpringSpec(double stiffness, double damping)`: 상수 `SNAPPY(700, 0.8)`, `GENTLE(300, 0.9)`, `BOUNCY(500, 0.55)`. damping은 감쇠비입니다.
- `final class Spring { Spring(SpringSpec s, double value); void target(double t); boolean step(double dtSeconds); double value(); boolean atRest(); }`
- `Animator.animate(double from, double to, SpringSpec s, DoubleConsumer onFrame, Runnable onDone) -> Animation`: `javax.swing.Timer`로 약 60Hz로 돌고, `onFrame`은 EDT에서 호출됩니다.
- `Animation.cancel()`
- 시스템이나 설정에서 "모션 줄이기"를 켜면 `Animator.reducedMotion(true)`가 되고, 이때는 즉시 `to`로 이동합니다.

- [ ] **Step 1:** 테스트를 작성합니다.
  - `settlesNearTarget`: 0에서 1로 가는 SNAPPY가 1초 안에 |v−1|<0.001, atRest가 됩니다.
  - `bouncyOvershoots`: BOUNCY의 최댓값이 1.05보다 큽니다.
  - `retargetIsContinuous`: 중간에 target을 바꿔도 value가 끊기지 않습니다(프레임 간 변화 0.2 미만).
  - `reducedMotionJumps`
- [ ] **Step 2:** FAIL → **Step 3:** 반암시적 오일러(semi-implicit Euler), 고정 dt 1/120 하위 스텝으로 구현합니다. → **Step 4:** PASS → **Step 5:** 커밋하고 PR을 올립니다.

### Task D3: 리퀴드 글래스

**Files:**
- Create: `src/market/ui/glass/{GlassRenderer,GlassSurface,DisplacementMap,FastBlur,Backdrop}.java`
- Test: `test/market/ui/glass/GlassRendererTest.java`
- Reference: `spike/GlassSpike.java`의 알고리즘(부호 거리 함수, 볼록 단면 `1−√(1−t²)`, 색수차 계수 1.10/1.00/0.90, 박스 블러 2회)

**Interfaces (Produces):**
- `interface Backdrop { void paintBackdrop(Graphics2D g, Rectangle areaInBackdropCoords); }`: 유리 아래에 있는 것을 그리는 쪽입니다. 셸의 콘텐츠 영역이 구현합니다.
- `final class GlassRenderer { GlassRenderer(); BufferedImage render(Backdrop b, Rectangle area, Shape shape, double scale, GlassStyle style); }`
- `record GlassStyle(double blurRadius, double refraction, double chroma, Color tint, boolean reduced)`: 상수 `BAR`, `PANEL`, `PILL`, `REDUCED`(블러만)
- `class GlassSurface extends JPanel`: 생성자는 `GlassSurface(Backdrop b, GlassStyle s, int radius)`이고, 자식 컴포넌트를 그 위에 올릴 수 있습니다. `setDirty()`를 부르면 다음에 그릴 때 배경을 다시 캡처합니다.
- 최적화(필수)
  - 블러는 절반 해상도에서 계산합니다.
  - 변위 맵은 (크기, 반경, 배율) 키로 캐시합니다.
  - 배경이 바뀌지 않으면(dirty가 아니면) 결과 이미지를 재사용합니다.

- [ ] **Step 1:** 테스트를 작성합니다.
  - `interiorIsBlurredBackdrop`: 체커보드 배경에서 가운데 픽셀의 분산이 원본보다 작습니다.
  - `edgeIsDisplaced`: 수직 줄무늬 배경에서 가장자리 픽셀 열이 원본 같은 위치와 다릅니다.
  - `cachedWhenClean`: dirty가 아니면 두 번째 render가 같은 이미지 인스턴스를 돌려줍니다.
  - `reducedSkipsRefraction`: REDUCED에서 가장자리가 블러 결과와 같습니다.
- [ ] **Step 2:** FAIL → **Step 3:** 구현 → **Step 4:** PASS. `./check.sh perf`는 Q2가 붙이기 전까지 `GlassRendererTest.renderUnder4msAt1x`(400×60, 1배, 50회 평균 4ms 미만)로 대신합니다.
- [ ] **Step 5:** 커밋하고 PR을 올립니다.

### Task D4: 공용 컴포넌트

**Files:**
- Create: `src/market/ui/components/` 아래
  - `Card`, `KpiCard`, `Button`(+ `ButtonKind`), `FormField`, `MoneyField`, `QuantityField`, `SearchField`, `Badge`(+ `Tone`)
  - `DataTable`, `Column`, `EmptyState`, `Toast`, `ConfirmDialog`, `FormDialog`, `SegmentedControl`
  - `charts/LineChart`, `charts/BarChart`, `charts/DonutChart`, `charts/RunwayBar`
  - `Ui`(EDT 유틸)
- Create: `docs/ui-components.md`
- Test: `test/market/ui/components/*Test.java`

**Interfaces (Produces):** 아래 시그니처는 고정하고, 외관은 디자인 세션이 정합니다.
- `Ui.async(Supplier<T> work, Consumer<T> onSuccess)`: 백그라운드에서 실행한 뒤 EDT에서 콜백합니다. 실패하면 `AppException`이면 그 메시지로, 아니면 "알 수 없는 오류가 발생했습니다"로 `Toast.error`를 띄웁니다.
- `Ui.onEdt(Runnable)`
- `Toast.success(Component anchor, String msg)`, `Toast.error(...)`, `Toast.info(...)`: 유리 표면이고, 스프링으로 등장해 3초 뒤 사라집니다.
- `ConfirmDialog.confirm(Component parent, String title, String message, String confirmLabel, boolean danger) -> boolean`
- `FormDialog`: 필드를 넣으면 확인 시 `Function<FormDialog, R>` 검증과 저장을 실행합니다. `ValidationException`이 나면 해당 `field` 이름의 `FormField` 아래에 오류 문구를 표시하고 대화상자를 유지합니다.
- `FormField(String name, String label, JComponent input)`: `setError(String)`과 `clearError()`가 있습니다. `MoneyField.value() -> BigDecimal`과 `QuantityField.value() -> int`는 내부에서 `Inputs`로 검증합니다.
- `record Column<T>(String header, Function<T, Object> value, int widthPct, Align align, ProductSort sortKeyOrNull, Function<T, JComponent> rendererOrNull)`
- `DataTable<T>`
  - `DataTable(List<Column<T>> cols)`
  - `setRows(List<T>)`, `selected() -> List<T>`, `onSortRequested(BiConsumer<Object sortKey, Boolean asc>)`: 서버 정렬용으로, 열 머리글 클릭 시 호출됩니다.
  - `onRowActivated(Consumer<T>)`, `setEmptyState(EmptyState)`, `setLoading(boolean)`
  - 행을 고르면 하단에 유리 일괄 작업 바가 나타납니다. `addBulkAction(String label, Consumer<List<T>>)`
- `KpiCard(String label)`: `setValue(String formatted, String delta, Tone tone)`. 숫자 변화는 스프링 카운트업으로 보여 줍니다.
- `Badge(String text, Tone tone)`. `enum Tone { NEUTRAL, ACCENT, SUCCESS, WARNING, DANGER }`
- `LineChart.setSeries(List<LocalDate> x, List<Double> y, List<Double> compareOrNull)`, `BarChart.setBars(List<String> labels, List<Double> values, int highlightIndex)`, `DonutChart.setSlices(List<String> labels, List<Double> values)`, `RunwayBar.set(double daysLeft, double maxDays, Risk risk)`. 모든 차트는 마우스를 올리면 툴팁을 보여 줍니다.
- `EmptyState(String iconName, String title, String description)`

- [ ] **Step 1:** 테스트를 작성합니다.
  - `DataTableTest.sortHeaderCallsBack`: `PRICE` 열 머리글을 클릭하면 `(PRICE, true)`, 다시 클릭하면 `(PRICE, false)`가 전달됩니다.
  - `DataTableTest.emptyShowsEmptyState`
  - `FormDialogTest.validationErrorStaysOpenAndMarksField`: 필드 `price`에 `ValidationException("price", …)`이 나면 그 FormField의 error가 null이 아닙니다.
  - `MoneyFieldTest.parsesViaInputs`
  - `ChartsTest.renderWithoutData`: 빈 시리즈로 그려도 예외가 없습니다.
- [ ] **Step 2:** FAIL → **Step 3:** 구현합니다. 각 컴포넌트를 라이트/다크로 그려서 시안과 비교합니다. → **Step 4:** PASS
- [ ] **Step 5:** `docs/ui-components.md`를 쓰고 커밋한 뒤 PR을 올립니다. 공용 컴포넌트 PR은 `Frontend Developer` 검토도 받습니다.

### Task D5: 앱 셸

**Files:**
- Create: `src/market/ui/shell/{AppShell,Sidebar,TopBar,Router,Page,NavGroup,PageRegistry,AmbientBackground,GlobalErrorHandler,CommandHook}.java`, `src/market/ui/pages/Pages.java`, `src/market/ui/pages/dashboard/DashboardPage.java`(레이아웃만, 데이터는 W4)
- Test: `test/market/ui/shell/RouterTest.java`, `test/market/ui/shell/GlobalErrorHandlerTest.java`, `test/market/ui/shell/ResponsiveTest.java`

**Interfaces (Produces):**
- `interface Page { String id(); String title(); String icon(); NavGroup group(); JComponent view(); default void onShow() {} default void onHide() {} }`
- `enum NavGroup { OPERATIONS("운영"), INSIGHTS("인사이트"), SYSTEM("시스템") }`
- `PageRegistry.register(Page p)`, `pages()`, `find(String id)`
- `Pages.registerAll(PageRegistry r, AppContext ctx)`: 워커마다 이 메서드에 한 줄씩 추가합니다.
- `AppShell(AppContext ctx, PageRegistry r)`: `open()`, `navigate(String pageId)`, `frame()`
- `CommandHook`: W5가 Ctrl+K 팔레트를 붙이는 지점입니다. `AppShell.setCommandPalette(Supplier<JComponent> paletteFactory)`이고, 셸이 Ctrl+K를 바인딩해 유리 오버레이로 띄웁니다.
- 상단바는 유리 표면(`GlassStyle.BAR`)이고, 콘텐츠가 그 아래로 스크롤됩니다. 콘텐츠 영역이 `Backdrop`을 구현하고, 그 아래에 `AmbientBackground`(seed 색 번짐)를 깝니다.
- 사이드바는 펼침 240px과 접힘 72px을 스프링으로 전환합니다. 창 너비가 1100px 미만이면 자동으로 접힙니다. 아이콘만 남았을 때는 툴팁을 보여 줍니다.
- 화면 전환은 이전 화면이 흐려지고 다음 화면이 8px 아래에서 올라오는 스프링 애니메이션입니다.
- `AppShell.setLiveIndicator(String textOrNull)`: 상단바 오른쪽의 LIVE 표시입니다. null이면 숨깁니다. W2 시뮬레이터가 씁니다.
- `GlobalErrorHandler.install(AppShell)`: EDT에서 잡히지 않은 예외가 나면 `Toast.error`를 띄우고 앱은 계속 동작합니다.

- [ ] **Step 1:** 테스트를 작성합니다.
  - `RouterTest.navigateShowsPageAndCallsOnShow`
  - `ResponsiveTest.collapsesBelow1100`: 창 너비 1000이면 사이드바 폭이 72입니다(애니메이션 종료 후).
  - `GlobalErrorHandlerTest.uncaughtShowsToast`: EDT에서 RuntimeException을 던지면 Toast가 1개 표시되고 frame이 살아 있습니다.
- [ ] **Step 2:** FAIL → **Step 3:** 구현합니다. 대시보드 레이아웃(지표 카드 4개, 매출 추이, 재고 예측 미리보기, 최근 주문)을 시안대로 임시 데이터 없이 빈 상태로 둡니다. → **Step 4:** PASS
- [ ] **Step 5:** 커밋하고 PR을 올립니다. 병합되면 워커들에게 화면 작업을 시작해도 된다고 알립니다.

---

## 기능 워커 공통

- 각 워커는 Orca worktree에서 자기 이슈 브랜치로 작업합니다.
- DAO 구현은 `market.dao.jdbc.Jdbc<Name>Dao`, 서비스 구현은 `market.service.impl.<Name>ServiceImpl`입니다. 생성자는 `(Tx tx, <Dao…>, EventBus bus[, Clock clock])`입니다.
- 쓰기에 성공하면 해당 `AppEvent`를 발행합니다.
- 화면은 `market.ui.pages.<기능>`에 두고, `Pages.registerAll`에 한 줄을 추가합니다. 화면에서 DB 호출은 `Ui.async`로만 합니다.
- 화면은 관련 이벤트를 구독해 자동으로 새로 고침합니다. 화면이 사라질 때 구독을 해제합니다.
- 모든 DAO·서비스 테스트에는 `@Tag("db")`를 붙이고 `TestDb.fresh()`를 씁니다.
- 각 Task의 "입력 사례" 표는 PR 본문에 그대로 붙이고, 같은 내용이 테스트에 있어야 합니다.
- DB 규칙 (C2·C3 독립 검토에서 나온 것)
  - `Tx` 작업 안에서는 DAO만 호출하고 서비스는 호출하지 않습니다. 같은 스레드에서 Tx를 중첩하면 `IllegalStateException`입니다.
  - 교착 방지: `products`를 잠그거나 `products`를 참조하는 자식 행(`order_items`, `stock_ins`)을 한 트랜잭션에서 여러 개 쓰거나 재고를 바꿀 때는 항상 product_id 오름차순으로 합니다. 외래키 검사가 부모 행에 공유 잠금을 걸기 때문입니다. `planAll`, 주문 취소의 재고 복구도 마찬가지입니다.
  - 시각 열(`ordered_at`, `received_at`, `created_at`)은 DB 기본값에 기대지 않고 `Clock` 값으로 명시해서 넣습니다. 연결의 세션 시간대는 `+09:00`입니다.
  - 재고는 절대값으로 덮어쓰지 않습니다. 화면에서 재고를 고칠 때는 `WHERE id = ? AND stock = ?`(읽었던 값) 조건으로 써서, 그사이 시뮬레이터가 차감했으면 `ConflictException("다른 곳에서 재고가 바뀌었습니다. 새로 고친 뒤 다시 시도해 주세요")`을 냅니다.
  - 범위 초과(주문 합계 DECIMAL(12,2), 재고 INT)는 DB 오류가 나기 전에 서비스에서 `ValidationException`으로 막습니다.
  - CHECK 위반(오류 코드 3819)은 `SQLIntegrityConstraintViolationException`이 아니라 일반 `SQLException`으로 옵니다. 재고 음수 방지는 서비스 검사가 먼저이고 CHECK는 마지막 안전망입니다.
  - `utf8mb4_0900_ai_ci`라서 UNIQUE(`admins.username`, `customers.email`, `categories.name`)는 대소문자를 구분하지 않습니다.
  - seed.sql과 schema.sql의 문장은 줄 끝 `;`로 끝나고, `;` 뒤에 주석을 붙이지 않습니다(`SchemaInitializer.statements` 규칙).

### Task W1: 상품·카테고리·통계·콘솔 (A01~A07, A13 상품, 기존 기능)

**Files:**
- Create: `dao/jdbc/{JdbcProductDao,JdbcCategoryDao}.java`, `service/impl/{ProductServiceImpl,CategoryServiceImpl,StatsServiceImpl}.java`, `console/ConsoleApp.java`, `ui/pages/products/{ProductsPage,ProductForm}.java`, `ui/pages/categories/CategoriesPage.java`, `ui/pages/stats/StatsPage.java`
- Test: `test/market/service/{ProductServiceTest,CategoryServiceTest,StatsServiceTest}.java`, `test/market/console/ConsoleAppTest.java`

**Interfaces:**
- Consumes: C2의 `ProductDao`, `CategoryDao`, `ProductService`, `CategoryService`, `StatsService`, `Inputs`, `CsvExporter`, D4 컴포넌트
- Produces: `ConsoleApp(ProductService s, InputStream in, PrintStream out)` / `void run()`. 메뉴 문구는 원본과 같습니다(`===== 쇼핑몰 상품 관리 시스템 =====`, `1. 상품 등록` … `5. 종료`, `메뉴 선택: `). 성공 메시지도 원본과 같습니다(`상품 등록 완료!`, `상품 정보 수정 완료!`, `상품 삭제 완료!`).

**입력 사례 (테스트)**

| 테스트 | 입력 | 기대 |
|---|---|---|
| `ProductServiceTest.createValid` | 이름 "텀블러", 가격 24500, 재고 10 | id가 부여되고 `ProductsChanged` 1회 |
| `createRejectsBlankName` | 이름 "  " | `ValidationException("name")` |
| `createRejectsNegativePrice` | 가격 -1 | `ValidationException("price")` |
| `createRejectsUnknownCategory` | categoryId 999 | `ValidationException("categoryId")` |
| `updateMissingId` | id 999 | `NotFoundException` |
| `updateDetailsChangesNameAndDescription` (A06) | 새 이름과 설명 | 조회 결과 반영 |
| `deleteReferencedIsConflict` | 주문 상세가 있는 상품 | `ConflictException`, 메시지에 "주문" 포함 |
| `deleteMissingId` | 999 | `NotFoundException` |
| `searchByNameLike` (기존 4번) | "텀" | "텀블러" 포함 |
| `sortByPriceDesc` (A02) | `PRICE`, asc=false | 가격 내림차순 |
| `priceRange` (A03) | 10000~30000 | 범위 안만 |
| `priceRangeInverted` | min 30000 > max 10000 | `ValidationException("minPrice")` |
| `lowStockByThreshold` (A04) | maxStock 5 | stock ≤ 5만 |
| `belowSafetyStock` (A04) | belowSafetyStock=true | stock < safety_stock만 |
| `nameLikeEscapesWildcards` | "50%" | `%`가 문자로 검색됨 (`ESCAPE` 처리) |
| `CategoryServiceTest.createDuplicate` (A07) | 같은 이름 두 번 | `ValidationException("name")` |
| `deleteCategoryWithProducts` | 상품이 있는 카테고리 | `ConflictException` |
| `filterByCategory` | categoryId | 해당 카테고리 상품만 |
| `StatsServiceTest.computesStats` (A05) | 상품 3개(가격 1000/2000/3000, 재고 1/2/3) | 개수 3, 평균 2000.00, 총재고 6, 재고금액 14000 |
| `emptyDbGivesZeroes` | 빈 DB | 개수 0, 평균 0, 재고금액 0 (null 아님) |
| `ConsoleAppTest.legacyFlow` | `1\n텀블러\n설명\n24500\n10\n4\n텀\n5\n` | 출력에 `상품 등록 완료!`와 `이름: 텀블러` 포함, 정상 종료 |
| `ConsoleAppTest.invalidNumberReprompts` | 가격에 `abc`, 다음에 `1000` | 예외 없이 "숫자를 입력해 주세요" 뒤 등록 성공 |
| `ConsoleAppTest.updateMissingIdSaysNotFound` | 메뉴 2, id 999 | "찾을 수 없습니다" 출력, "완료" 미출력 |
| `ConsoleAppTest.eofExitsCleanly` | 빈 입력 | 예외 없이 종료 |

- [ ] **Step 1:** 표의 테스트를 작성합니다. → **Step 2:** `./check.sh test market.service.ProductServiceTest market.service.CategoryServiceTest market.service.StatsServiceTest market.console.ConsoleAppTest`가 FAIL인지 확인합니다.
- [ ] **Step 3:** DAO와 서비스를 구현합니다.
  - `search`는 조건이 있을 때만 WHERE 절을 붙이고, 정렬은 `ProductSort`를 열 이름에 매핑합니다(ID→`p.id`, NAME→`p.name`, PRICE→`p.price`, STOCK→`p.stock`). 동률이면 `p.id`로 정렬합니다.
  - 목록에는 `LEFT JOIN categories`로 카테고리 이름을 붙입니다.
  - 평균은 `COALESCE(AVG(price),0)`이고, 소수점 둘째 자리에서 HALF_UP으로 반올림합니다.
  - 콘솔은 `Scanner.nextLine()`과 `Inputs`로 숫자를 받고, 실패하면 다시 묻습니다.
- [ ] **Step 4:** PASS를 확인합니다. AppContext의 해당 줄을 구현 클래스로 바꿉니다. → 커밋합니다.
- [ ] **Step 5 (D5 병합 후):** 화면을 만듭니다.
  - `ProductsPage`
    - 상단 필터: 검색어, 카테고리, 가격 범위, "재고 ≤ N", "안전재고 미만" 토글
    - `DataTable`: ID, 이름, 카테고리, 가격, 재고, 상태 배지(안전재고 미만이면 WARNING, 0이면 DANGER). 열 머리글을 클릭하면 서버 정렬
    - 버튼: 새 상품, 가격·재고 수정(기존 2번), 상세 수정(A06), 삭제(확인 대화상자)
    - CSV 내보내기(현재 필터 그대로). 열은 ID, 이름, 카테고리, 가격, 재고, 안전재고
  - `CategoriesPage`: 목록(상품 수 포함), 추가, 이름 변경, 삭제. 카테고리를 클릭하면 상품 화면으로 이동하면서 필터를 적용합니다.
  - `StatsPage`: KPI 4개(상품 수, 평균 가격, 총재고, 재고 금액), 카테고리별 재고 금액 도넛 차트와 표

  `Pages.registerAll`에 세 줄을 추가합니다.
- [ ] **Step 6:** `./check.sh all && ./check.sh snapshots`를 실행하고, 스냅샷을 첨부해 PR을 올립니다.

### Task W2: 주문·입고·판매 이력·시뮬레이터 (A08~A10, A12, A13, C2)

**Files:**
- Create: `dao/jdbc/{JdbcOrderDao,JdbcStockInDao,JdbcSalesDao}.java`, `service/impl/{OrderServiceImpl,StockInServiceImpl,SalesServiceImpl,SimulatorServiceImpl}.java`, `ui/pages/orders/{OrdersPage,NewOrderDialog,OrderDetailPanel}.java`, `ui/pages/stockins/StockInsPage.java`, `ui/pages/sales/SalesHistoryPage.java`, `ui/pages/simulator/SimulatorPage.java`
- Test: `test/market/service/{OrderServiceTest,StockInServiceTest,SalesServiceTest,SimulatorServiceTest}.java`

**Interfaces:**
- Consumes: C2의 `OrderDao`, `StockInDao`, `SalesDao`, `ProductDao`(`lockStocks`, `addStock`), `CustomerDao`(`findById`, `findAll`), 서비스 인터페이스, `AnalyticsService.daily`(W4, 판매 이력 화면의 일별 합계)
- Produces: 구현 클래스. `SimulatorServiceImpl(OrderService orders, CustomerDao customers, ProductDao products, Tx tx, Clock clock, long randomSeed)`

**규칙**
- `place`는 설계 문서 6.4 절차를 따릅니다.
  - 같은 상품이 여러 줄이면 합칩니다.
  - 수량은 1 이상이어야 합니다.
  - 줄은 1개 이상이고 50개 이하입니다.
  - 고객이 없으면 `ValidationException("customerId")`입니다.
- 상태 전이: PAID→SHIPPED→DELIVERED. 취소는 PAID 또는 SHIPPED에서만 가능합니다. 나머지 전이는 `ValidationException("status")`입니다.
- `receive`는 PLANNED만 가능합니다. 하나의 트랜잭션에서 상태 변경과 `addStock`을 합니다.
- `planAll`은 `recommendedQty > 0`인 예측만 PLANNED로 등록합니다. 예정일은 오늘 + 리드타임이고, 메모는 "재고 예측 발주 제안"입니다.

**입력 사례 (테스트)**

| 테스트 | 입력 | 기대 |
|---|---|---|
| `OrderServiceTest.placeDeductsStock` (A08, A12) | 재고 10에 3개 주문 | 재고 7, 총액=단가×3, `OrdersChanged`와 `ProductsChanged` 발행 |
| `placeShortageRollsBack` | 재고 2에 3개 + 다른 상품 1개 | `InsufficientStockException`(부족 1건, requested 3, available 2), 두 상품 재고 그대로, 주문 0건 |
| `placeMergesDuplicateLines` | 같은 상품 2줄(1+2) | 상세 1줄, 수량 3 |
| `placeRejectsZeroQuantity` | 수량 0 | `ValidationException("quantity")` |
| `placeRejectsEmpty` | 줄 0개 | `ValidationException("lines")` |
| `placeUnknownCustomer` | 999 | `ValidationException("customerId")` |
| `unitPriceFrozen` | 주문 후 상품 가격 변경 | 주문 상세 단가는 그대로 |
| `cancelRestoresStock` | PAID 주문 취소 | 재고 복구, 상태 CANCELLED |
| `cancelDeliveredRejected` | DELIVERED 취소 | `ValidationException("status")` |
| `illegalTransition` | PAID→DELIVERED | `ValidationException("status")` |
| `StockInServiceTest.receiveAddsStock` (A09) | 계획 20 후 확정 | 재고 +20, receivedAt 설정 |
| `receiveTwiceRejected` | 두 번 확정 | `ValidationException("status")` |
| `planRejectsZero` | 수량 0 | `ValidationException("quantity")` |
| `planAllSkipsZero` | 추천 0인 예측 포함 | 0인 것은 건너뜀, 반환 개수 일치 |
| `SalesServiceTest.historyByRange` (A10) | 기간 필터 | 기간 안의 취소되지 않은 상세만, 금액=수량×단가 |
| `historyFromAfterTo` | from > to | `ValidationException("from")` |
| `SimulatorServiceTest.generatesOrders` (C2) | 분당 600건, 1초 | 주문 1건 이상, 리스너 이벤트 수 = 시도 수 |
| `rejectsWhenOutOfStock` | 재고 0 상품만 | accepted=false, reason에 "재고" 포함 |
| `stopsWithinTwoSeconds` | start 후 stop | 2초 안에 isRunning=false, 스레드 종료 |
| `concurrentDeleteIsRejectedNotDeadlocked` | 시뮬레이터 실행 중 주문 있는 상품 삭제 | `ConflictException`, 10초 안에 완료 |
| `rateValidation` | 0 또는 6001 | `ValidationException("rate")` (허용 1~6000) |

- [ ] **Step 1:** 표의 테스트를 작성합니다. → **Step 2:** FAIL을 확인합니다.
- [ ] **Step 3:** 구현합니다. 시뮬레이터는 `ScheduledExecutorService`(데몬 스레드 1개)로 돌고, 주문 간격은 평균 60/rate초의 지수분포입니다. 고객과 상품(1~3종, 수량 1~3)은 무작위로 고릅니다. 리스너는 실행 스레드에서 호출하고, UI가 직접 `invokeLater`합니다.
- [ ] **Step 4:** PASS를 확인하고 AppContext를 바꾼 뒤 커밋합니다.
- [ ] **Step 5 (D5 병합 후):** 화면을 만듭니다.
  - `OrdersPage`
    - 상태와 기간 필터, 목록, 상세 패널
    - 새 주문 대화상자: 고객 검색과 선택, 상품을 여러 개 추가하고 수량 입력, 합계를 실시간으로 표시. 재고가 부족하면 해당 줄에 표시합니다.
    - 상태 변경, 취소, CSV
  - `StockInsPage`: 예정/확정 탭, 입고 예정 등록, 확정 버튼, CSV
  - `SalesHistoryPage`: 기간 선택, 일별 합계 막대(`AnalyticsService.daily`), 상세 표, CSV
  - `SimulatorPage`
    - 시작/정지, 속도 슬라이더(분당 1~600)
    - 실시간 주문 피드(최근 50건, 시안 B의 스트림 스타일)
    - 성공/거절 카운터, 분당 처리량
    - 실행 중이면 상단바에 LIVE 표시(`AppShell` 상태 표시줄 API는 D5가 제공)

  `Pages.registerAll`에 네 줄을 추가합니다.
- [ ] **Step 6:** `./check.sh all && ./check.sh snapshots`를 실행하고 PR을 올립니다. SQL과 트랜잭션 변경이 있으므로 `Database Optimizer` 검토를 받습니다.

### Task W3: 고객·고객 등급 (A11, A13 고객, C4)

**Files:**
- Create: `dao/jdbc/JdbcCustomerDao.java`, `service/impl/{CustomerServiceImpl,SegmentServiceImpl}.java`, `service/impl/SegmentRules.java`, `ui/pages/customers/CustomersPage.java`, `ui/pages/segments/SegmentsPage.java`
- Test: `test/market/service/{CustomerServiceTest,SegmentServiceTest,SegmentRulesTest}.java`

**Interfaces:**
- Consumes: C2의 `CustomerDao`, `AnalyticsDao.rfm`(구현은 W4. W3 테스트는 W4 병합 전에 막히지 않도록 `SegmentRules` 단위 테스트를 먼저 하고, 통합 테스트는 W4 병합 후 켭니다)
- Produces: `final class SegmentRules { static Segment classify(int r, int f, int m, int orderCount, LocalDateTime firstOrderAt, LocalDate today); }`. 전략 패턴 자리이고, 규칙 우선순위는 설계 문서 6.3 C4 그대로입니다.

**입력 사례 (테스트)**

| 테스트 | 입력 | 기대 |
|---|---|---|
| `CustomerServiceTest.createValid` | 이름, `a@example.com`, `010-1234-5678` | 저장, `CustomersChanged` |
| `invalidEmail` | `a@` | `ValidationException("email")` |
| `duplicateEmail` | 같은 이메일 | `ValidationException("email")` |
| `invalidPhone` | `12345` | `ValidationException("phone")` (형식 `01x-xxxx-xxxx` 또는 숫자 10~11자리) |
| `deleteWithOrders` | 주문 있는 고객 | `ConflictException` |
| `searchByNameOrEmailOrPhone` | "1234" | 전화번호 일치 고객 |
| `SegmentRulesTest.vip` | r5 f4 m5 | VIP |
| `atRiskBeatsLoyal` | r2 f3 m3 | AT_RISK |
| `newCustomer` | 주문 1건, 첫 주문 10일 전 | NEW |
| `loyal` | r3 f3 m2 | LOYAL |
| `regular` | r3 f1 m1, 첫 주문 60일 전 | REGULAR |
| `SegmentServiceTest.noOrdersGivesEmpty` | 주문 0건 | `segments()` 빈 목록, `summary()`는 5개 등급 모두 0명·0원·비중 0.0 |
| `summarySharesSumToOne` | 시드 데이터 | 비중 합이 1.0 ± 0.001 |

- [ ] **Step 1~4:** TDD로 진행합니다(위 표). `SegmentServiceImpl`은 `AnalyticsDao.rfm(today, 180)` 결과에 `SegmentRules.classify`를 적용합니다.
- [ ] **Step 5 (D5 병합 후):** 화면을 만듭니다.
  - `CustomersPage`: 검색, 목록, 등록·수정 대화상자, 삭제, CSV. 고객을 선택하면 최근 주문 5건을 보여 줍니다(`OrderService.search`).
  - `SegmentsPage`: 등급별 카드 5개(고객 수, 매출 비중), 도넛 차트, 등급 필터가 있는 고객 표(R/F/M 점수 배지). 각 등급 카드에 "이 등급 고객 CSV로 저장"을 둡니다.

  `Pages.registerAll`에 두 줄을 추가합니다.
- [ ] **Step 6:** `./check.sh all && ./check.sh snapshots`를 실행하고 PR을 올립니다.

### Task W4: 분석·대시보드·재고 예측 (A05 대시보드 KPI, C1, 데이터에 반응하는 배치)

**Files:**
- Create: `dao/jdbc/JdbcAnalyticsDao.java`, `service/impl/{AnalyticsServiceImpl,ForecastServiceImpl}.java`, `ui/pages/dashboard/DashboardPage.java`(D5 레이아웃에 데이터 연결), `ui/pages/dashboard/CardPriority.java`, `ui/pages/forecast/ForecastPage.java`
- Test: `test/market/service/{AnalyticsServiceTest,ForecastServiceTest}.java`, `test/market/ui/pages/dashboard/CardPriorityTest.java`

**Interfaces:**
- Consumes: C2의 `AnalyticsDao`, `ProductDao.search`, `StockInService.planAll`(W2), D4 차트, D2 모션
- Produces: `JdbcAnalyticsDao`(W3이 쓰는 `rfm` 포함). `rfm`은 MySQL 8 `NTILE(5) OVER (ORDER BY …)`로 R(최근 주문일이 가까울수록 높음), F, M을 계산하고, 취소 주문은 뺍니다.
- `record CardPriority(String cardId, int score)`. `static List<String> order(DashboardKpi k, List<StockForecast> f, boolean simulatorRunning)`
  - 규칙: CRITICAL 예측이 있으면 `forecast`(100점)와 크게 보기, 시뮬레이터가 돌면 `live`(90점), 기본은 `sales`(50), `orders`(40)
  - 점수 순으로 정렬하고, 동률이면 기본 순서를 따릅니다.

**계산 규칙(C1)**
- `avgDaily = 최근 14일 취소 제외 판매 수량 ÷ 14`
- `daysLeft = avgDaily > 0 ? stock / avgDaily : null`
- `recommended = max(0, ceil(avgDaily × (leadTime + 14)) + safetyStock − stock − incoming)`
- `risk`
  - `NO_SALES`: avgDaily = 0
  - `CRITICAL`: daysLeft ≤ 3
  - `WARNING`: daysLeft ≤ 7
  - `OK`: 그 밖
- 정렬: CRITICAL → WARNING → OK → NO_SALES 순, 같은 등급 안에서는 daysLeft 오름차순

**입력 사례 (테스트)** 날짜는 `Clock`을 고정해서 씁니다.

| 테스트 | 입력 | 기대 |
|---|---|---|
| `ForecastServiceTest.computesDaysLeftAndQty` | 14일간 28개 판매(avg 2), 재고 4, 안전재고 10, 리드타임 3, 입고 예정 0 | daysLeft 2.0, recommended = ceil(2×17)+10−4 = 40, CRITICAL |
| `incomingReducesRecommendation` | 위 + 입고 예정 15 | recommended 25 |
| `cancelledExcluded` | 위 판매 중 취소 14개 | avg 1.0 |
| `outsideWindowExcluded` | 15일 전 판매 | avg에 포함 안 됨 |
| `noSalesGivesNullDaysLeft` | 판매 0 | daysLeft null, NO_SALES, recommended = max(0, safety−stock) |
| `AnalyticsServiceTest.kpiOnEmptyDb` | 빈 DB | 모든 값 0, 예외 없음 |
| `kpiTodayVsYesterday` | 오늘 2건(1만, 3만), 어제 1건(2만) | todaySales 40000, todayOrders 2, yesterdaySales 20000, AOV 20000 |
| `dailyFillsGaps` | 7일 중 3일만 판매 | 7개 항목, 빈 날은 0 |
| `rfmUsesNtile` | 고객 5명의 서로 다른 주문 | 각 고객의 R/F/M이 1~5이고, 가장 최근 주문 고객의 R=5 |
| `CardPriorityTest.criticalForecastFirst` | CRITICAL 1개 | 첫 카드 `forecast` |
| `simulatorRaisesLive` | 시뮬레이터 실행, CRITICAL 없음 | 첫 카드 `live` |

- [ ] **Step 1~4:** TDD로 진행합니다(위 표).
- [ ] **Step 5 (D5 병합 후):** 화면을 만듭니다.
  - `DashboardPage`
    - KPI 4개: 오늘 매출과 전일 대비, 주문 수, 평균 객단가, 품절 임박 수
    - 매출 추이 14/30/90일 선 차트, 비교선은 직전 기간
    - 재고 예측 미리보기 상위 3개(`RunwayBar`)와 "추천 수량으로 입고 예정 등록" 버튼
    - 최근 주문 5건
    - `OrdersChanged`, `ProductsChanged`, `StockInsChanged`를 구독해 갱신하고, `CardPriority`로 카드 순서를 스프링 애니메이션으로 재배치합니다.
  - `ForecastPage`: 전체 예측 표(남은 일수 런웨이 막대, 위험 배지, 일평균, 입고 예정, 추천 수량), 위험 필터, 선택 항목만 또는 전체를 입고 예정으로 등록(확인 대화상자 후 `planAll`), CSV

  `Pages.registerAll`에 한 줄(forecast)을 추가합니다. 대시보드는 D5가 등록합니다.
- [ ] **Step 6:** `./check.sh all && ./check.sh snapshots`를 실행하고 PR을 올립니다. `rfm` SQL이 있으므로 `Database Optimizer` 검토를 받습니다.

### Task W5: 로그인·명령 팔레트·설정 (A14, C3)

**Files:**
- Create: `dao/jdbc/JdbcAdminDao.java`, `service/impl/AuthServiceImpl.java`, `service/impl/PasswordHasher.java`, `ui/login/LoginDialog.java`, `ui/palette/{CommandPalette,Command,CommandRegistry,PaletteSearch}.java`, `ui/pages/settings/SettingsPage.java`, `src/market/app/Preferences.java`
- Test: `test/market/service/{AuthServiceTest,PasswordHasherTest}.java`, `test/market/ui/palette/{PaletteSearchTest,CommandPaletteTest}.java`

**Interfaces:**
- Consumes: C2의 `AdminDao`, `AuthService`, D5 `AppShell.setCommandPalette`, `PageRegistry`, D1 `Theme`, D3 `GlassStyle`, C4 `SeedLoader.reseed`
- Produces:
  - `PasswordHasher(int iterations)`: `byte[] salt()`(16바이트 `SecureRandom`), `byte[] hash(char[] pw, byte[] salt)`(PBKDF2WithHmacSHA256, 256비트), `boolean matches(char[] pw, byte[] salt, byte[] hash)`(`MessageDigest.isEqual`)
  - 운영 반복 횟수는 600,000이고, 테스트에서는 1,000을 씁니다. `AuthServiceImpl(Tx, AdminDao, PasswordHasher, Clock)`
  - `record Command(String id, String title, String keywords, String icon, Runnable action)`
  - `CommandRegistry.add(Command)`, `all()`. 셸이 화면마다 "이동: <제목>" 명령을 자동으로 등록합니다.
  - `PaletteSearch(CommandRegistry r, ProductService p, CustomerService c, OrderService o)`: `List<PaletteItem> search(String q)`. 명령은 퍼지 매칭으로 찾고 결과는 최대 20개입니다. 상품명, 고객명·이메일, `#숫자` 주문번호도 찾습니다. 두 글자 이상부터 DB를 조회합니다.
  - `Preferences`(`java.util.prefs`): 테마 모드, seed 색, 유리 효과 줄이기, 모션 줄이기

**규칙**
- 로그인 실패 5회째부터 30초 동안 잠급니다. 잠긴 동안은 `AuthException(…, 남은 초)`를 던집니다. 성공하면 카운터를 초기화합니다. 아이디별로 메모리에 기록합니다.
- 아이디가 없을 때와 비밀번호가 틀렸을 때 같은 메시지를 씁니다: "아이디 또는 비밀번호가 올바르지 않습니다".
- `ensureDefaultAdmin`은 관리자가 0명이면 `admin` / `market1234!`를 만듭니다. 이 계정은 README에 적습니다.
- 비밀번호 `char[]`는 사용 후 0으로 채웁니다.

**입력 사례 (테스트)**

| 테스트 | 입력 | 기대 |
|---|---|---|
| `PasswordHasherTest.sameSaltSameHash` / `differentSaltDifferentHash` / `matchesCorrect` / `rejectsWrong` | | 각각 참·참·true·false |
| `AuthServiceTest.loginSuccess` | admin / 올바른 비밀번호 | Admin 반환 |
| `wrongPasswordGenericMessage` | 틀린 비밀번호 | `AuthException`, 메시지 일반 문구 |
| `unknownUserSameMessage` | 없는 아이디 | 위와 같은 메시지 |
| `locksAfterFiveFailures` | 5회 실패 후 올바른 비밀번호 | `AuthException`, lockedSeconds 1~30 |
| `unlocksAfter30s` | 고정 Clock을 31초 진행 | 로그인 성공 |
| `blankInput` | 빈 아이디 | `ValidationException("username")` |
| `ensureDefaultAdminOnce` | 두 번 호출 | 관리자 1명 |
| `PaletteSearchTest.matchesCommandFuzzy` | "ㅅㅁㄹ" 또는 "simul" | "시뮬레이터" 명령 포함 (초성 검색 지원) |
| `ordersByHash` | "#12" | 주문 12 |
| `shortQueryNoDb` | "a" | DB 조회 없음(가짜 서비스 호출 0회) |
| `CommandPaletteTest.keyboardNavigation` | ↓ ↓ Enter | 세 번째 항목 action 실행 |
| `escCloses` | Esc | 오버레이가 보이지 않음 |

- [ ] **Step 1~4:** TDD로 진행합니다(위 표).
- [ ] **Step 5 (D5 병합 후):** 화면을 만듭니다.
  - `LoginDialog`: 유리 카드, 아이디·비밀번호, Enter로 제출, 잠금 중이면 남은 초 카운트다운, 실패 시 흔들림(스프링)
  - `CommandPalette`
    - 유리 오버레이(`GlassStyle.PANEL`), 입력창, 그룹별 결과(명령, 상품, 고객, 주문), 오른쪽 단축키 표시
    - 기본 명령: 각 화면 이동, 새 상품, 새 주문, 테마 전환, 시뮬레이터 시작/정지, 로그아웃
    - 입력이 멈춘 뒤 150ms 디바운스하고 `Ui.async`로 조회합니다.
  - `SettingsPage`
    - 테마(라이트/다크/시스템), 포인트 색(프리셋 6개와 직접 선택, 즉시 적용)
    - 유리 효과 줄이기, 모션 줄이기
    - "가상 데이터 다시 만들기"(확인 대화상자 후 `SeedLoader.reseed`)
    - 관리자 비밀번호 변경
- [ ] **Step 6:** `./check.sh all && ./check.sh snapshots`를 실행하고 PR을 올립니다. 인증 코드가 있으므로 `Security Engineer` 검토를 받습니다.

---

## 세션별 시작 지시 (Orca 디스패치용)

코디네이터가 C1을 끝낸 뒤 각 세션에 아래 지시를 보냅니다. 공통으로 들어가는 내용은 다음과 같습니다.
- 저장소 경로와 맡은 이슈 번호
- 이 계획의 해당 Task 절과 Global Constraints, Review Focus를 먼저 읽을 것
- 설계 문서를 읽을 것
- `docs/ai-log.md`에 기록할 것
- 끝나면 PR 링크와 함께 코디네이터에게 보고할 것

| 세션 | 지시 핵심 |
|---|---|
| QA | Q1을 즉시 시작합니다. 끝나면 워커 PR 검토 루프를 운영하고, C4와 D5가 병합되면 Q2를 진행합니다. 마지막에 Q3을 합니다. |
| 디자인 | D0(캔버스 시안)을 D1~D4와 나란히 진행하고, D1→D2→D3→D4→D5 순서로 진행합니다. 캔버스에서 먼저 조정하고, 공용 API는 위 시그니처를 지킵니다. 병합할 때마다 `docs/ui-components.md`를 갱신합니다. |
| W1~W5 | C4 병합 알림을 받으면 DAO와 서비스를 TDD로 진행합니다. D5 병합 알림을 받으면 화면을 만듭니다. 다른 워커의 서비스는 인터페이스로만 씁니다. |
