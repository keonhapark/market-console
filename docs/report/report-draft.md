# 마켓 콘솔 결과보고서

---

## 1. 표지

- **과제명:** 자바프로그래밍 기말고사 대체과제 — 마켓 콘솔(Market Console)
- **선택 프로젝트:** 프로젝트 A (`LAB02_ShoppingMallManagement.java`, 쇼핑몰 상품 관리 프로그램)
- **학번 / 이름:** 2021203033 / 박건하
- **제출일:** 2026-12-11
- **저장소:** https://github.com/keonhapark/market-console

---

## 2. 개요와 선택 이유

### 2.1 프로젝트 개요

마켓 콘솔(Market Console)은 수업에서 제공된 콘솔 기반 쇼핑몰 상품 관리 프로그램(`legacy/LAB02_ShoppingMallManagement.java`, 170줄)의 기존 기능을 그대로 유지하면서, 대형 온라인 쇼핑몰 운영자가 사용하는 관리자 데스크톱 앱(백오피스)으로 확장한 Java Swing + MySQL 8.0 애플리케이션입니다.

- 기존 콘솔 메뉴(상품 등록·가격/재고 수정·삭제·이름 검색)는 서비스 계층을 통해 그대로 동작합니다(`run.sh console` / `run.bat console`).
- 과제 목록의 추가 기능 A01~A15를 전부 구현하고, 운영 관점의 창의 기능 4개(C1~C4)를 추가로 기획해 구현했습니다.
- 단일 파일 절차형 코드를 도메인·DAO·서비스·UI 계층으로 분리하고, SOLID 원칙과 디자인 패턴, JUnit 5·ArchUnit·정적 분석·CI로 품질을 자동 검증했습니다.

### 2.2 프로젝트 A 선택 이유와 기술 스택

1. **도메인 확장성과 동시성 검증:** 상품 관리(`products`)는 카테고리, 고객, 주문, 입고, 판매 이력, 재고 예측, 고객 등급 분석으로 자연스럽게 확장됩니다. 실시간 주문 시뮬레이터(C2)와 입고 확정(A09)을 통해 행 잠금(`SELECT ... FOR UPDATE`), 교착 방지(상품 ID 오름차순 잠금), 장부 불변식 검증까지 하나의 도메인에서 일관되게 보여 줄 수 있습니다.
2. **Java 17 호환(`--release 17`) + Swing + FlatLaf 3.8:** 수업에서 배운 Swing 이벤트 모델을 유지하면서 FlatLaf와 `Graphics2D` 직접 그리기로 라이트/다크 테마, 리퀴드 글래스 조작 층, 스프링 모션, 동적 색상을 구현했습니다.
3. **빌드 도구 없는 수업 환경 호환:** Maven/Gradle 없이 `javac`와 `lib/` jar, 실행 스크립트(`run.sh`·`run.bat`)만으로 실행할 수 있습니다.

---

## 3. 기존 기능 분석

### 3.1 기존 기능 유지 방식

| 기존 메서드 (`LAB02_ShoppingMallManagement`) | 유지 및 확장 방식 |
|---|---|
| `initializeDatabase()` | `SchemaInitializer`와 `sql/schema.sql`로 분리했습니다. 기존 `products` 5개 열(`id, name, description, price, stock`)을 보존하면서 새 열과 6개 테이블을 추가합니다. |
| `addProduct()` | 콘솔 메뉴 1(`ConsoleApp`)과 GUI 상품 등록에서 `ProductService.create()`를 호출합니다. |
| `updateProduct()` | 콘솔 메뉴 2와 GUI 상품 수정에서 `ProductService.updatePriceAndStock()`을 호출합니다. 콘솔은 읽은 재고를 함께 넘겨 동시 수정 덮어쓰기를 막습니다. |
| `deleteProduct()` | 콘솔 메뉴 3과 GUI 상품 삭제에서 `ProductService.delete()`를 호출합니다. 주문·입고에서 참조 중인 상품은 삭제를 막고 이유를 안내합니다. |
| `searchProduct()` | 콘솔 메뉴 4와 GUI 검색에서 `ProductService.searchByName()`을 호출합니다. `LIKE` 특수 문자(`%`, `_`)를 이스케이프합니다. |

### 3.2 기존 코드 결함과 개선 표

| 구분 | 기존 코드의 결함 | 개선 내용 | 검증 근거 |
|---|---|---|---|
| 입력 예외 처리 | 숫자 칸에 문자를 넣으면 `InputMismatchException`으로 즉시 종료됩니다. | `Inputs`가 전각 숫자·세 자리 쉼표·공백을 정규화하고 잘못된 입력을 `ValidationException`으로 잡아 한국어 안내 후 계속 실행합니다. | `InputsTest` (38), `ConsoleAppTest` (11) |
| 음수·금액 정밀도 | 음수 가격·재고를 검사하지 않으며 `double`로 금액을 다루어 오차가 생깁니다. | `BigDecimal`(scale 2, 0~99,999,999.99)과 DB `CHECK (price >= 0 AND stock >= 0)` 제약을 적용했습니다. | `InputsTest`, `SchemaInitializerTest` |
| 없는 ID 오안내 | `UPDATE`/`DELETE` 영향 행 수를 확인하지 않아 없는 ID에도 "완료!"를 출력합니다. | 영향 행 수가 0이면 `NotFoundException`을 던져 한국어로 안내합니다. | `ProductServiceTest`, `ConsoleAppTest` |
| 오류 출력 방식 | `e.printStackTrace()`로 스택 트레이스를 노출합니다. | `DataAccessException.of()`가 연결 실패·인증 오류·DB 없음 등을 한국어 메시지로 바꾸며, ArchUnit과 PMD로 `printStackTrace`를 금지합니다. | `DataAccessExceptionTest`, `LayerRulesTest`, PMD |
| 비밀번호 하드코딩 | `DB_PASSWORD` 상수에 실제 MySQL 비밀번호가 평문으로 들어 있습니다. | `.gitignore` 대상인 `db.properties`로 분리하고 `db.properties.example`만 포함합니다. `scan-secrets.sh`로 혼입을 차단합니다. | `DbConfigTest`, `./check.sh lint` |
| 구조·무결성 부재 | 단일 파일(170줄)에 연결·SQL·UI가 섞여 있고 외래키·트랜잭션이 없습니다. | 계층 분리, 모든 외래키 `ON DELETE RESTRICT`, 단일 트랜잭션과 행 잠금을 적용했습니다. | `LayerRulesTest`, `TxTest`, `LedgerCheckerTest` |

---

## 4. 추가 기능 설계

### 4.1 대표 추가 기능 (핵심 3종)

1. **C2. 실시간 주문 시뮬레이터:** 백그라운드 스레드가 설정한 속도(분당 N건)로 가상 주문을 생성해 실제 `OrderService.place()`를 호출합니다. 상품 ID 오름차순 `SELECT ... FOR UPDATE` 행 잠금으로 교착 상태와 음수 재고를 방지하며, 재고 부족 시 거절 사유를 피드에 표시합니다. 정지 시 진행 중인 주문이 끝날 때까지 최대 2초 안에 안전하게 종료합니다.
2. **C1. 재고 소진 예측과 발주 제안:** 취소 주문을 제외한 최근 14일(+오늘 경과 시간 비례) 일평균 판매량으로 품절까지 남은 일수와 위험도(`CRITICAL ≤ 3일`, `WARNING ≤ 7일`, `OK`, `NO_SALES`)를 정수 비교로 정확히 판정합니다. 추천 발주량(`ceil(일평균 × (리드타임 + 14)) + 안전재고 − 현재 재고 − 입고 예정 수량`, 하한 0)을 입고 예정(A09)으로 일괄 등록합니다.
3. **A12. 주문 관리 및 A08·A10 판매 이력 통합:** 고객과 여러 상품을 선택해 단일 트랜잭션으로 주문을 생성하고 주문 당시 단가(`unit_price`)를 보존합니다. 상태 전환(`PAID → SHIPPED → DELIVERED`)과 주문 취소(재고 복구)를 트랜잭션으로 처리하며, 판매 이력(A10)은 주문 상세에서 기간·상품별로 조회합니다.

### 4.2 전체 추가 기능 목록 (A01~A15, C1~C4)

| 코드 | 기능명 | 핵심 구현 내용 |
|---|---|---|
| A01~A04 | 상품 조회·정렬·범위·재고 부족 | `ProductSort` enum 화이트리스트 SQL 정렬, 가격 `BETWEEN` 검색, 기준 수량·안전재고 미만 필터 |
| A05~A07 | 상품 통계·상세 수정·분류 관리 | 상품 수·평균가·총 재고·재고 금액·카테고리별 집계, 이름/설명 수정, 참조 중인 카테고리 삭제 차단 |
| A08~A10 | 판매·입고·판매 이력 관리 | 주문 시 행 잠금 재고 차감, 입고 예정/확정(재고 증가), 주문 상세 기반 기간·상품별 판매 이력 조회 |
| A11~A12 | 고객 관리·주문 관리 | 고객 CRUD(주문 있는 고객 삭제 차단), 다중 품목 주문·상태 변경·취소 재고 복구 |
| A13 | CSV 파일 저장 | UTF-8 BOM(Excel 호환), CRLF, RFC 4180 따옴표, 수식 주입(`= + - @` 탭 CR) 방어, 임시 파일 원자적 쓰기 |
| A14 | 관리자 로그인 | `PBKDF2WithHmacSHA256`(600,000회, 16B 솔트), 상수 시간 비교, 정규 아이디 기준 5회 실패 30초 잠금 |
| A15 | Swing GUI 전환 | FlatLaf + `Graphics2D` 라이트/다크 테마, 리퀴드 글래스, 스프링 모션, 동적 색상, 반응형 앱 셸 |
| C1~C4 | 예측·시뮬레이터·팔레트·등급 | 14일 재고 예측, 실시간 동시 주문 시뮬레이터, Ctrl+K 초성·DB 명령 팔레트, 180일 `NTILE(5)` RFM 5등급 |

### 4.3 계층 구조와 적용한 원칙·패턴

```text
market/
  Main.java      진입점 (console 인자 → ConsoleApp, 기본 → Swing GUI)
  app/           AppContext(의존성 조립), Preferences(사용자 설정)
  config/        DbConfig(db.properties 읽기·검증)
  db/            ConnectionProvider, Tx(트랜잭션 템플릿), SchemaInitializer, SeedLoader
  domain/        불변 record와 enum (외부 의존성 없음)
  dao/           DAO 인터페이스 + dao/jdbc/ JDBC 구현 (PreparedStatement 전용)
  service/       서비스 인터페이스 + service/impl/ 비즈니스 규칙 구현
  error/         AppException 계층 (Validation, NotFound, Conflict, InsufficientStock, DataAccess, Auth)
  event/         EventBus, sealed AppEvent
  util/          Inputs, CsvExporter, Clock, SalesWindow
  console/       ConsoleApp (기존 콘솔 메뉴 1~4 + 종료)
  ui/            theme, motion, glass, components, shell, palette, pages
```

| 원칙 / 패턴 | 적용 위치 | 효과 |
|---|---|---|
| SRP (단일 책임) | `domain`, `dao`, `service`, `ui`/`console` | SQL, 업무 규칙, UI 렌더링의 변경 사유를 분리했습니다. |
| DIP (의존성 역전) | `service` → `dao` 인터페이스, `AppContext` | 서비스가 JDBC 구현에 묶이지 않아 단위 테스트가 용이합니다. |
| OCP (개방-폐쇄) | `ui/pages/` 등록, `CommandRegistry` | 기존 셸·팔레트를 고치지 않고 새 화면과 명령을 추가합니다. |
| DAO / 템플릿 메서드 | `market.dao`, `Tx.read()`/`write()` | SQL 격리와 트랜잭션 시작·커밋·롤백·예외 변환을 통일했습니다. |
| 옵서버 / 커맨드 / 전략 | `EventBus`, `Command`, `SegmentRules`·`CsvColumn` | 화면 간 느슨한 갱신, 명령 검색·실행, 분류·CSV 열 확장을 분리했습니다. |

### 4.4 ArchUnit 아키텍처 규칙 (`LayerRulesTest`)

| 규칙 이름 | 강제 내용 |
|---|---|
| `uiDoesNotTouchPersistence` | `market.ui..`는 `market.dao..`, `market.db..`, `java.sql..`에 의존하지 않습니다. |
| `daoIsolated` | `market.dao..`는 `market.service..`, `market.ui..`에 의존하지 않습니다. |
| `domainIsPure` | `market.domain..`은 `java..`와 `market.domain..`에만 의존합니다. |
| `servicesUseDaoInterfaces` | `market.service..`는 `market.dao.jdbc..`에 의존하지 않습니다. |
| `systemOutOnlyInConsole` | `market.console..` 밖에서 `System.out`을 참조하지 않습니다. |
| `noPrintStackTrace` | 전체 앱 코드에서 `Throwable.printStackTrace()` 호출을 금지합니다. |

---

## 5. 데이터베이스 설계

### 5.1 테이블 구성과 호환성

데이터베이스는 기존과 동일한 `shop_db`(`utf8mb4` / `utf8mb4_0900_ai_ci`, 세션 시간대 `+09:00`)입니다.

| 테이블 | 주요 열과 제약 | 역할 |
|---|---|---|
| `products` | **기존 열:** `id`(PK), `name`, `description`, `price DECIMAL(10,2)`, `stock`<br>**추가 열:** `category_id`(FK, NULL 허용), `safety_stock`(10), `lead_time_days`(3), `created_at`, `updated_at`<br>**제약:** `CHECK (price >= 0 AND stock >= 0 AND safety_stock >= 0 AND lead_time_days >= 0)` | 기존 과제 호환 유지 및 확장 |
| `categories` | `id`(PK), `name`(UK), `created_at` | 상품 분류(A07) |
| `customers` | `id`(PK), `name`, `email`(UK), `phone`, `address`, `created_at` | 고객 관리(A11) |
| `orders` | `id`(PK), `customer_id`(FK), `ordered_at`, `status`(ENUM), `total_amount DECIMAL(12,2)`<br>**인덱스:** `(ordered_at)`, `(customer_id, ordered_at)` | 주문 헤더(A12) |
| `order_items` | `id`(PK), `order_id`(FK), `product_id`(FK), `quantity`(>0), `unit_price DECIMAL(10,2)`<br>**인덱스:** `(product_id)` | 주문 상세·판매 이력(A08, A10) |
| `stock_ins` | `id`(PK), `product_id`(FK), `quantity`(>0), `status`(ENUM), `expected_date`, `received_at`, `memo`, `created_at`<br>**인덱스:** `(product_id, status)` | 입고 예정·확정(A09) |
| `admins` | `id`(PK), `username`(UK), `password_hash VARBINARY(64)`, `salt VARBINARY(32)`, `created_at` | 관리자 인증(A14) |

- 5개 외래키 모두 `ON DELETE RESTRICT`이며, `sql/schema.sql`은 `information_schema` 기반 동적 `ALTER`로 여러 번 실행해도 안전합니다.
- `sql/seed.sql`(`SeedGenerator`, 고정 시드 `20261211`)은 카테고리 6개, 상품 40개, 고객 120명, 최근 90일 주문 약 2,500건을 `NOW()` 기준 상대 날짜로 생성하며, 기존 사용자 상품은 보존합니다.

### 5.2 ERD

`tools/market/tools/ErdGenerator.java`가 실제 MySQL `information_schema`에서 7개 테이블과 5개 외래키 관계를 추출해 `docs/erd.mmd`와 아래 이미지를 자동 생성했습니다.

![마켓 콘솔 ERD](erd.png)

---

## 6. 주요 코드

### 6.1 트랜잭션 템플릿(`Tx`)과 중첩 차단

`src/market/db/Tx.java`는 `read()`와 `write()`로 트랜잭션 경계를 강제합니다. `write()`는 자동 커밋을 끄고 커밋·롤백·`DataAccessException` 변환을 처리하며, 같은 스레드에서 중첩 `Tx` 호출로 행 잠금 교착이 생기지 않도록 `ThreadLocal`로 즉시 차단합니다.

### 6.2 주문 행 잠금(`OrderServiceImpl`)과 시뮬레이터(`SimulatorServiceImpl`)

- `OrderServiceImpl.place()`는 중복 상품 줄을 합친 뒤 상품 ID 오름차순으로 `ProductDao.lockStocks()`(`SELECT ... FOR UPDATE`)를 호출해 교착 상태를 방지합니다. 하나라도 재고가 부족하면 전체를 롤백하고 부족 품목 목록을 담은 `InsufficientStockException`을 던집니다.
- `SimulatorServiceImpl`은 백그라운드 스레드에서 설정 속도대로 `OrderService.place()`를 호출하며, `stop()` 호출 시 진행 중인 주문을 마감 시간(2초) 안에 정리하고 종료 뒤 늦은 이벤트를 차단합니다.

### 6.3 정수 경계 재고 예측(`ForecastServiceImpl`, `SalesWindow`)

`17 ÷ (34 ÷ 14)`처럼 부동소수점 나눗셈에서 `7.000000000000001`이 되어 `WARNING`이 `OK`로 오판되는 문제를 없애기 위해, 남은 일수 경계 비교(`stock × 창 초 ≤ N × 판매 × 86400`)와 추천 발주량 올림을 모두 정수 연산으로 처리했습니다(`ForecastBoundaryTest` 검증).

### 6.4 입력 검증·CSV 방어·인증·리퀴드 글래스

- `Inputs`: 전각 숫자·세 자리 쉼표 정규화, `BigDecimal` scale 2 고정, 범위 초과·지수 표기 차단.
- `CsvExporter`: UTF-8 BOM + CRLF + RFC 4180 + 수식 주입 방어(`= + - @` 탭 CR 앞 `'` 접두, 순수 음수 보존) + 임시 파일 원자적 이동.
- `AuthServiceImpl` / `PasswordHasher`: `PBKDF2WithHmacSHA256`(600,000회, 16B 솔트), 더미 솔트로 아이디 존재 여부 은닉, DB 정규 아이디 기반 5회 실패 30초 잠금, `finally`에서 `char[]` 0 초기화.
- `GlassRenderer` / `GlassSurface` / `Spring`: 배경 절반 해상도 블러 + 변위 맵 굴절·캐시 + 배경 캡처 재진입 방지, 단일 공유 타이머 기반 스프링 물리 모션.

---

## 7. 실행 결과

### 7.1 Swing 앱 셸 및 라이트·다크 테마 (A15)

FlatLaf 3.8과 `Graphics2D` 리퀴드 글래스 상단바·토스트, 접히는 사이드바, 동적 강조색(`#3D6FC4` / 다크 `#6E9DF5`)을 적용한 메인 앱 셸입니다.

![앱 셸 라이트 테마](../../screenshots/A15_앱셸_light.png)

![앱 셸 다크 테마](../../screenshots/A15_앱셸_dark.png)

### 7.2 공용 컴포넌트 및 차트·표·일괄 작업 바 (A15)

외부 차트 라이브러리 없이 `Graphics2D`로 직접 그린 선·도넛·막대·런웨이 차트, 선택 유지와 리퀴드 글래스 일괄 작업 바를 지원하는 데이터 표, 인라인 입력 검증입니다.

![공용 컴포넌트 라이트 테마](../../screenshots/A15_공용컴포넌트_light.png)

### 7.3 대표 기능 시연 (C2 시뮬레이터, C1 재고 예측, A12 주문·판매 이력)

- **C2 실시간 주문 시뮬레이터:** 백그라운드 동시 주문 생성, 행 잠금 기반 재고 차감, 재고 부족 시 거절 피드 표시 및 2초 이내 안전 정지를 `SimulatorServiceTest`(13개)와 `OrderServiceTest`(23개)로 검증했습니다. (개별 화면 캡처: 화면 PR 병합 후 추가)
- **C1 재고 소진 예측과 발주 제안:** 시드 DB 기준 `CRITICAL` 5개·`WARNING` 2개 상품을 실시간 산출하고 추천 수량을 입고 예정으로 일괄 등록하는 흐름을 `ForecastServiceTest`(16개), `ForecastBoundaryTest`(7개), `ForecastSeedTest`(1개)로 검증했습니다. (개별 화면 캡처: 화면 PR 병합 후 추가)
- **A12 주문 관리 및 A10 판매 이력:** 다중 품목 주문 생성, 주문 당시 단가 고정, 상태 전환, 취소 재고 복구, 기간·상품별 판매 이력 조회를 `OrderServiceTest`(23개)와 `SalesServiceTest`(7개)로 검증했습니다. (개별 화면 캡처: 화면 PR 병합 후 추가)

---

## 8. 테스트 결과

### 8.1 검증 체계와 CI 구성

- **빌드·정적 분석:** `javac --release 17 -Xlint:all,-path -Werror`(경고 0건), `scan-secrets.sh`(UTF-8 BOM·실제 비밀번호 차단), google-java-format 2.0.0, Checkstyle 14.5.0, PMD 7.30.0, ArchUnit 1.5.1.
- **CI (`.github/workflows/ci.yml`):** 제출 실행 환경인 Windows(`windows-latest`)에서 `build-windows` 잡을 필수 검사로 운영합니다(빌드·테스트 JDK 17, 린트 JDK 21, MySQL 8.0 연동 및 미설치 시 `MARKET_SKIP_DB_TESTS=1` 폴백). macOS 개발 환경은 로컬 `./check.sh all`로 검증합니다.

### 8.2 자동화 테스트 결과표 (`./check.sh test`)

2026-12-11 기준 전체 **54개 테스트 클래스, 428개 테스트 중 427개 통과, 0개 실패, 1개 건너뜀**(macOS 합성 글꼴 1건, Windows CI에서 검증)입니다. 상세 클래스별 목록과 요구사항 추적표는 `docs/traceability.md`에 기록했습니다.

| 영역 | 테스트 클래스 수 | 테스트 수 | 통과 | 실패 | 대표 검증 내용 |
|---|---:|---:|---:|---:|---|
| 코어·DB·시드·부트스트랩·도구 | 10 | 80 | 80 | 0 | `Inputs`(38), `SchemaInitializer`(12), `SeedLoader`(13), `Tx`(6), `DbConfig`(6), `ErdGenerator`(3), `MainFlowTest`(2) |
| 아키텍처·장부 불변식 | 2 | 17 | 17 | 0 | `LayerRulesTest`(6), `LedgerCheckerTest`(11: 재고≥0·주문총액·역산 장부 일치) |
| 콘솔·인증·설정 | 5 | 47 | 47 | 0 | `ConsoleApp`(11), `AuthService`(23), `PasswordHasher`(8), `Preferences`(4), `AppContextAuth`(1) |
| 상품·분류·통계·고객·등급 | 6 | 93 | 93 | 0 | `ProductService`(35), `CustomerService`(24), `SegmentRules`(14), `CategoryService`(9), `SegmentService`(6), `StatsService`(5) |
| 주문·입고·판매·예측·시뮬레이터 | 8 | 96 | 96 | 0 | `OrderService`(23), `ForecastService`(16), `AnalyticsService`(15), `StockInService`(14), `SimulatorService`(13), `SalesService`(7), `ForecastBoundary`(7), `ForecastSeed`(1) |
| UI (테마·모션·글래스·컴포넌트·셸·팔레트) | 23 | 95 | 94 | 0 | `PaletteSearch`(14), `ThemeTest`(7, macOS 1 건너뜀), `GlassRenderer`(6), `Charts`(6), `DataTable`(6), `Animator`(5), `CardPriority`(5), `Router`(4) 등 |
| **합계** | **54** | **428** | **427** | **0** | **실패 0건 (건너뜀 1건: macOS 글꼴)** |

### 8.3 측정된 리퀴드 글래스 성능 (`GlassPerf`, D3)

| 표면 유형 | 측정 결과 (p95) | 비고 |
|---|---|---|
| 상단바 (`BAR`) | 6.9 ms | 16 ms 프레임 예산 이내 |
| 오버레이 패널 (`PANEL`) | 17.2 ms (캐시 적중 시 4.0 ms) | 배경 불변 시 캐시 재사용으로 4.0 ms 유지 |
| 토스트·일괄 작업 바 (`PILL`) | 2.9 ms | 16 ms 프레임 예산 이내 |

---

## 9. 개발 소감

**(사용자 작성)**

> *초안 메모: 단일 파일 170줄의 콘솔 쇼핑몰 코드를 계층형 Swing + MySQL 앱으로 확장하면서, 기능 구현만큼이나 트랜잭션 경계·행 잠금·입력 검증·자동화 테스트가 소프트웨어 품질을 좌우한다는 점을 체감했습니다. 특히 ArchUnit과 린트, 장부 불변식 검사기를 초기에 세워 둔 덕분에 여러 기능을 병렬로 개발하면서도 코드 스타일과 데이터 정합성을 일관되게 유지할 수 있었습니다. Swing에서도 FlatLaf와 Java2D를 조합해 리퀴드 글래스와 스프링 모션을 구현하며 UI 성능 최적화(캐싱·절반 해상도 블러)의 원리를 익혔습니다.*

---

## 10. AI 활용 내역

원본 기록은 `docs/ai-log.md`와 세션별 파일(`docs/ai-log/*.md`)에 누적 저장했습니다.

| 세션 / 단계 | 주요 프롬프트 요지 | AI 작성 산출물 | 주요 에러와 해결 | 직접 판단·수정한 사항 |
|---|---|---|---|---|
| 기획·설계 | 과제 분석, A01~A15·C1~C4 기획, Swing 디자인·검증 게이트 설계 | 설계 문서, 구현 계획, HTML 시안, 유리 데모 | JUnit 마일스톤 오류 → 안정판 고정; PowerShell 5.1 한글 깨짐 → ASCII 전용화 | 프로젝트 A 선택, 라이트/다크 시안 채택, 리퀴드 글래스·CI 도입 |
| 기반 C2·C3·C4 | 코어 계층·인터페이스, 7테이블 스키마, 상대 날짜 시드 TDD | 코어·스키마·시드·테스트 59개 | MySQL 8 `ADD COLUMN IF NOT EXISTS` 미지원 → 동적 ALTER; Workbench Safe Updates 오류 → 구간 해제; 자정 직후 오늘 주문 0건 → 비율 배치 | 전각 숫자 허용, CSV 수식 방어, Tx 중첩 차단, 날짜 구간별 주문 상태 분포 |
| QA Q1·Q2 | Checkstyle·PMD·ArchUnit·CI·`LedgerChecker` 구축 | 린트 설정, `LayerRulesTest`, `ci.yml`, `LedgerChecker` | JDK 17/21 린트 분리; `scan-secrets.sh` grep 종료 코드 2 오판 수정; 다중 세션 DB 경합 → `MARKET_TEST_DB_NAME` 분리 | 윈도우 단일 CI 잡 축소, 역산 기준 재고 방식 장부 불변식 검사 |
| 디자인 D0~D5 | 시안 10장, 테마·글꼴·아이콘, 스프링, 리퀴드 글래스, 공용 컴포넌트, 앱 셸 | `ui/{theme,motion,glass,components,shell}`, 스냅샷 7장 | `SchemeTonalSpot` 채도 저하 → `SchemeFidelity`; OFL 이름 제약 → `MarketSans`; `GlassSurface` 배경 캡처 재귀 → 재진입 방지; 표 선택 유지·AA 대비 보정 | 포인트 색 `#3D6FC4` 선정, 숫자 전용 tnum 글꼴 분리, 배지 대비 자동 보정 |
| 기능 백엔드 W1~W5 | 상품·분류·통계·콘솔, 주문·입고·판매·시뮬레이터, 고객·등급, 분석·예측, 로그인·팔레트 | 전체 DAO·서비스 구현과 테스트 280+개 | 악센트·전각 아이디 로그인 잠금 우회 → DB 정규 아이디 잠금 키 적용; 예측 부동소수점 경계 오판 → 정수 비교 전환; 시뮬레이터 `stop()` 스레드 잔류 → `join` 마감 대기 | `expectedStock` 재고 덮어쓰기 방지, UNIQUE=`ValidationException` / 참조삭제=`ConflictException` 원칙 |
| 문서·제출 C6·Q3 | ERD 생성기·테스트, 추적표·테스트 결과표, 보고서 docx/PDF, 제출 zip 스크립트 | `ErdGenerator`, `erd.mmd`/`erd.png`, `traceability.md`, `report.docx`/`pdf`, `make-submission.sh` | Checkstyle Javadoc 중괄호 파싱 오류 수정; `tools/` 테스트 클래스패스 및 ArchUnit 제외 경로 정비 | W5 보안 권고 반영한 README 기본 계정 안내, 10MB·비밀번호·BOM 자동 검증 zip 구성 |
