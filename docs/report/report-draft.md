# 마켓 콘솔 결과보고서 (초안)

> 이 문서는 설계 문서 12장의 항목 순서에 따라 미리 작성한 결과보고서 초안입니다. 화면 구현·통합·QA 측정이 끝난 뒤 채워야 하는 부분은 `(화면 완료 후)`로 표시했습니다.

---

## 1. 표지

- 과제명: 자바프로그래밍 기말고사 대체과제 — 마켓 콘솔(Market Console)
- 선택 프로젝트: 프로젝트 A (`LAB02_ShoppingMallManagement.java`, 쇼핑몰 상품 관리 프로그램)
- 학번 / 이름: 2021203033 / 박건하
- 제출일: 2026-12-11
- 저장소: https://github.com/keonhapark/market-console

---

## 2. 개요와 선택 이유

### 2.1 프로젝트 개요

마켓 콘솔(Market Console)은 수업에서 제공된 콘솔 기반 쇼핑몰 상품 관리 프로그램(`legacy/LAB02_ShoppingMallManagement.java`, 170줄)의 기존 기능을 그대로 유지하면서, 대형 온라인 쇼핑몰 운영자가 사용하는 관리자 데스크톱 앱(백오피스)으로 확장한 Java Swing + MySQL 8.0 애플리케이션입니다.

- 기존 콘솔 메뉴(상품 등록·가격/재고 수정·삭제·이름 검색)는 서비스 계층을 통해 그대로 동작합니다(`run.sh console` / `run.bat console`).
- 과제 목록의 추가 기능 A01~A15를 전부 구현하고, 운영 관점의 창의 기능 4개(C1~C4)를 추가로 기획해 구현했습니다.
- 단일 파일 절차형 코드를 도메인·DAO·서비스·UI 계층으로 나누고, SOLID 원칙과 디자인 패턴, 자동화된 테스트·정적 분석·CI를 적용했습니다.

### 2.2 프로젝트 A 선택 이유

1. **도메인 확장성:** 상품 관리(`products`)는 카테고리, 고객, 주문, 입고, 판매 이력, 재고 예측, 고객 등급 분석으로 자연스럽게 이어져 관계형 데이터베이스 설계와 트랜잭션 처리를 보여 주기에 적합합니다.
2. **실무형 동시성 문제:** 실시간 주문 시뮬레이터(C2)와 입고 확정(A09)을 통해 행 잠금(`SELECT ... FOR UPDATE`), 교착 상태 방지(상품 ID 오름차순 잠금), 장부 불변식 검증까지 하나의 도메인 안에서 일관되게 다룰 수 있습니다.
3. **시각화 요소:** 일별 매출 추이, 재고 소진 런웨이, RFM 고객 등급 비중 등 대시보드와 차트로 표현할 지표가 풍부합니다.

### 2.3 기술 스택 선택

- **Java 17 호환(`--release 17`) + Swing + FlatLaf 3.8:** 수업에서 배운 Swing 이벤트 처리 모델을 유지하면서도 FlatLaf 테마와 `Graphics2D` 직접 그리기로 라이트/다크 테마, 리퀴드 글래스 조작 층, 스프링 모션, 동적 색상을 구현했습니다. JavaFX나 내장 브라우저(JCEF)는 과제 요구(A15 Swing 전환)와 채점 환경 호환성 때문에 제외했습니다.
- **MySQL 8.0 + `mysql-connector-j-9.2.0.jar`:** 빌드 도구(Maven/Gradle) 없이 수업 환경과 동일하게 `javac`와 `lib/` jar로 빌드·실행할 수 있도록 구성했습니다.

---

## 3. 기존 기능 분석

### 3.1 기존 기능 유지 방식

| 기존 메서드 (`LAB02_ShoppingMallManagement`) | 유지 및 확장 방식 |
|---|---|
| `initializeDatabase()` | `SchemaInitializer`와 `sql/schema.sql`로 분리했습니다. 기존 `products` 테이블 5개 열(`id, name, description, price, stock`)을 보존하면서 새 열과 6개 테이블을 추가합니다. |
| `addProduct()` | 콘솔 메뉴 1(`ConsoleApp`)과 GUI 상품 등록에서 `ProductService.create()`를 호출합니다. |
| `updateProduct()` | 콘솔 메뉴 2와 GUI 상품 수정에서 `ProductService.updatePriceAndStock()`을 호출합니다. 콘솔은 읽은 재고를 함께 넘겨 동시 수정 덮어쓰기를 막습니다. |
| `deleteProduct()` | 콘솔 메뉴 3과 GUI 상품 삭제에서 `ProductService.delete()`를 호출합니다. 주문·입고에서 참조 중인 상품은 삭제를 막고 이유를 안내합니다. |
| `searchProduct()` | 콘솔 메뉴 4와 GUI 검색에서 `ProductService.searchByName()`을 호출합니다. `LIKE` 특수 문자(`%`, `_`)를 이스케이프합니다. |

콘솔 모드는 원본과 동일한 조건에서 "기존 기능 유지"를 확인할 수 있도록 로그인 없이 실행되며, GUI 모드와 같은 서비스 계층을 공유합니다.

### 3.2 기존 코드 결함과 개선 표

| 구분 | 기존 코드(`LAB02_ShoppingMallManagement.java`)의 결함 | 개선 내용 | 검증 근거 |
|---|---|---|---|
| 입력 예외 처리 | `Scanner.nextInt()`/`nextDouble()`에 문자를 넣으면 `InputMismatchException`으로 즉시 종료됩니다. | `Inputs` 유틸리티가 전각 숫자·세 자리 쉼표·앞뒤 공백을 정규화하고, 문자·지수 표기·범위 초과를 `ValidationException`으로 잡아 한국어 안내 후 계속 실행합니다. | `InputsTest`, `ConsoleAppTest` |
| 음수·범위 검증 부재 | 음수 가격이나 음수 재고를 그대로 DB에 저장합니다. `double`로 금액을 다루어 부동소수점 오차가 생깁니다. | 금액은 `BigDecimal`(scale 2, 0~99,999,999.99)로 처리하고, DB에도 `CHECK (price >= 0 AND stock >= 0)` 제약을 추가했습니다. | `InputsTest`, `SchemaInitializerTest` |
| 없는 ID 오안내 | `UPDATE`/`DELETE` 영향 행 수를 확인하지 않아 없는 ID에도 "완료!"를 출력합니다. | 영향 행 수가 0이면 `NotFoundException`을 던져 한국어로 안내합니다. | `ProductServiceTest`, `ConsoleAppTest` |
| 오류 출력 방식 | `catch (SQLException e) { e.printStackTrace(); }`로 스택 트레이스를 그대로 노출하고 계속 진행합니다. | `DataAccessException.of(SQLException)`가 연결 실패·인증 오류·DB 없음 등을 한국어 메시지로 바꾸며, ArchUnit과 PMD로 `printStackTrace`를 금지합니다. | `DataAccessExceptionTest`, `LayerRulesTest`, PMD |
| 비밀번호 하드코딩 | `DB_PASSWORD` 상수에 실제 MySQL 비밀번호가 평문으로 들어 있습니다. | 접속 정보를 `.gitignore` 대상인 `db.properties`로 분리하고 예시 파일(`db.properties.example`)만 포함합니다. 비밀 문자열 검사 스크립트(`scan-secrets.sh`)를 CI에 넣었습니다. | `DbConfigTest`, `./check.sh lint` |
| 연결·구조 중복 | 메서드마다 `DriverManager.getConnection`과 SQL·입출력이 한 파일(170줄)에 섞여 있습니다. | `ConnectionProvider`, `Tx`, DAO, Service, UI/Console 계층으로 분리하고 `AppContext`에서 조립합니다. | `LayerRulesTest`, `TxTest` |
| 데이터 무결성 부재 | 외래키나 트랜잭션이 없어 주문·재고 간 불일치가 생길 수 있습니다. | 모든 외래키에 `ON DELETE RESTRICT`를 두고, 주문·취소·입고 확정을 단일 트랜잭션과 행 잠금으로 처리합니다. | `SchemaInitializerTest`, `LedgerCheckerTest` |

---

## 4. 추가 기능 설계

### 4.1 대표 추가 기능 (배점 핵심 3종)

1. **C2. 실시간 주문 시뮬레이터:** 백그라운드 스레드가 설정한 속도(분당 N건)로 가상 주문을 생성해 실제 `OrderService.place()`를 호출합니다. 상품 ID 오름차순 `SELECT ... FOR UPDATE` 행 잠금으로 교착 상태와 음수 재고를 방지하며, 재고 부족 시 거절 사유를 피드에 표시합니다. 종료 시 2초 이내에 스레드가 정리됩니다.
2. **C1. 재고 소진 예측과 발주 제안:** 취소 주문을 제외한 최근 14일 일평균 판매량으로 품절까지 남은 일수(`재고 ÷ 일평균`)와 위험도(`CRITICAL`/`WARNING`/`OK`/`NO_SALES`)를 계산합니다. 추천 발주량(`ceil(일평균 × (리드타임 + 14)) + 안전재고 − 현재 재고 − 입고 예정 수량`, 하한 0)을 입고 예정(A09)으로 일괄 등록할 수 있습니다.
3. **A12. 주문 관리 (A08 판매 관리 통합):** 고객과 여러 상품을 선택해 단일 트랜잭션으로 주문을 생성하고 주문 당시 단가(`unit_price`)를 보존합니다. 상태 변경(`PAID → SHIPPED → DELIVERED`)과 주문 취소(재고 복구)를 트랜잭션으로 처리합니다.

### 4.2 전체 추가 기능 목록 (A01~A15, C1~C4)

| 코드 | 기능명 | 핵심 구현 내용 |
|---|---|---|
| A01 | 전체 상품 조회 | 카테고리, 가격, 재고, 안전재고 기준 상태 배지를 표로 표시합니다. |
| A02 | 가격순 정렬 | `ProductSort` enum 화이트리스트로 SQL `ORDER BY` 정렬을 수행합니다. |
| A03 | 가격 범위 검색 | 최저가·최고가 `BETWEEN` 조회와 범위 역전·음수 검증을 수행합니다. |
| A04 | 재고 부족 조회 | 기준 수량 이하 필터와 상품별 안전재고 미만 필터를 제공합니다. |
| A05 | 상품 통계 | 상품 수, 평균 가격, 전체 재고, 재고 금액(`SUM(price * stock)`), 카테고리별 집계를 제공합니다. |
| A06 | 상품 상세정보 수정 | 상품명과 설명을 수정합니다. |
| A07 | 상품 분류 관리 | 카테고리 등록·이름 변경·삭제를 지원하며 상품이 속한 카테고리는 삭제를 막습니다. |
| A08 | 상품 판매 관리 | 주문 생성 시 행 잠금으로 재고를 검증·차감합니다(별도 판매 테이블 없이 주문과 통합). |
| A09 | 상품 입고 관리 | 입고 예정 등록과 입고 확정을 지원하며 확정 시 재고를 증가시킵니다. |
| A10 | 판매 이력 관리 | 주문 상세 기준으로 기간·상품별 판매 이력과 일별 합계를 조회합니다. |
| A11 | 고객 관리 | 고객 등록·수정·삭제·검색을 지원하며 주문이 있는 고객은 삭제를 막습니다. |
| A12 | 주문 관리 | 다중 상품 주문 생성, 상태 전환, 취소 및 재고 복구를 트랜잭션으로 처리합니다. |
| A13 | CSV 파일 저장 | UTF-8 BOM(Excel 한글 호환), CRLF, RFC 4180 따옴표, 수식 주입(`=`, `+`, `-`, `@`, 탭, CR) 방어를 적용합니다. |
| A14 | 관리자 로그인 | `PBKDF2WithHmacSHA256`(600,000회, 16바이트 솔트) 해시, 상수 시간 비교, 5회 연속 실패 시 30초 잠금을 적용합니다. |
| A15 | Swing GUI 전환 | FlatLaf + `Graphics2D` 기반 라이트/다크 테마, 리퀴드 글래스, 스프링 모션, 반응형 레이아웃을 제공합니다. |
| C1 | 재고 소진 예측·발주 제안 | 최근 14일 판매량 기반 품절 잔여일 계산과 추천 발주 일괄 등록을 제공합니다. |
| C2 | 실시간 주문 시뮬레이터 | 백그라운드 동시 주문 생성과 실시간 피드·속도 조절을 제공합니다. |
| C3 | Ctrl+K 명령 팔레트 | 명령(초성·퍼지 검색)과 상품·고객·`#주문번호` DB 검색을 단일 오버레이에서 제공합니다. |
| C4 | 고객 등급 분석 | 최근 180일 주문 대상 MySQL 8 `NTILE(5)` RFM 점수 계산과 5등급(VIP·이탈 위험·신규·단골·일반) 분류를 제공합니다. |

### 4.3 계층 구조와 적용한 원칙·패턴

```text
market/
  app/         Main(진입점), AppContext(의존성 조립), Preferences(사용자 설정)
  config/      DbConfig(db.properties 읽기·검증)
  db/          ConnectionProvider, Tx(트랜잭션 템플릿), SchemaInitializer, SeedLoader
  domain/      불변 record와 enum (외부 의존성 없음)
  dao/         DAO 인터페이스 + dao/jdbc/ JDBC 구현 (PreparedStatement 전용)
  service/     서비스 인터페이스 + service/impl/ 비즈니스 규칙 구현
  error/       AppException 계층 (Validation, NotFound, Conflict, InsufficientStock, DataAccess, Auth)
  event/       EventBus, sealed AppEvent
  util/        Inputs, CsvExporter, Clock
  console/     ConsoleApp (기존 콘솔 메뉴 1~4 + 종료)
  ui/          theme, motion, glass, components, shell, palette, pages
```

| 원칙 / 디자인 패턴 | 적용 위치 | 적용 이유와 효과 |
|---|---|---|
| 단일 책임 원칙(SRP) | `domain`, `dao`, `service`, `ui`/`console` 분리 | SQL, 업무 규칙, 화면 렌더링의 변경 사유를 분리했습니다. |
| 의존성 역전 원칙(DIP) | `service` → `dao` 인터페이스, `AppContext` 조립 | 서비스 구현이 JDBC 세부 사항에 묶이지 않고 가짜 DAO로 단위 테스트가 가능합니다. |
| 개방-폐쇄 원칙(OCP) | `ui/pages/` 페이지 등록, `CommandRegistry` | 기존 셸이나 팔레트 코어를 수정하지 않고 새 화면과 명령을 추가합니다. |
| DAO 패턴 | `market.dao`, `market.dao.jdbc` | 모든 SQL과 `ResultSet` 매핑을 영속성 계층으로 격리합니다. |
| 템플릿 메서드 패턴 | `Tx.read()` / `Tx.write()` | 커넥션 획득·트랜잭션 시작·커밋·롤백·예외 변환을 한곳에서 강제합니다. |
| 옵서버 패턴 | `EventBus`, `AppEvent` | 주문·입고·상품 변경 시 대시보드·예측·재고 화면이 느슨하게 연동되어 갱신됩니다. |
| 커맨드 패턴 | `ui/palette/Command`, `CommandRegistry` | 화면 이동, 테마 전환, 시뮬레이터 제어 등을 명령 객체로 통일해 검색·실행합니다. |
| 전략 패턴 | `SegmentRules`(고객 등급 규칙), `CsvColumn<T>`(CSV 열 매핑) | 분류 규칙과 내보내기 열 구성을 호출 측 로직과 분리해 재사용합니다. |

### 4.4 ArchUnit 아키텍처 규칙 (`LayerRulesTest`)

계층 분리와 금지 규칙이 문서에만 머무르지 않도록 ArchUnit 테스트로 매 빌드·CI마다 자동 검증합니다.

| 규칙 이름 | 강제 내용 | 의미 |
|---|---|---|
| `uiDoesNotTouchPersistence` | `market.ui..`는 `market.dao..`, `market.db..`, `java.sql..`에 의존하지 않습니다. | 화면이 DB를 직접 호출하지 않고 반드시 서비스를 거칩니다. |
| `daoIsolated` | `market.dao..`는 `market.service..`, `market.ui..`에 의존하지 않습니다. | 영속성 계층의 역방향 의존을 차단합니다. |
| `domainIsPure` | `market.domain..`은 `java..`와 `market.domain..`에만 의존합니다. | 도메인 모델을 순수 값 객체로 유지합니다. |
| `servicesUseDaoInterfaces` | `market.service..`는 `market.dao.jdbc..`에 의존하지 않습니다. | 의존성 역전 원칙(DIP)을 테스트로 증명합니다. |
| `systemOutOnlyInConsole` | `market.console..` 밖에서 `System.out`을 참조하지 않습니다. | 디버그 출력 남용과 콘솔 의존을 막습니다. |
| `noPrintStackTrace` | 전체 앱 코드에서 `Throwable.printStackTrace()` 호출을 금지합니다. | 기존 코드의 결함 재발을 구조적으로 차단합니다. |

---

## 5. 데이터베이스 설계

### 5.1 테이블 구성과 기존 호환성

데이터베이스 이름은 기존 과제와 동일한 `shop_db`이며, 문자셋은 한글 저장을 위해 `utf8mb4` / `utf8mb4_0900_ai_ci`, 세션 시간대는 한국 시각 오프셋(`+09:00`)을 사용합니다.

| 테이블 | 주요 열과 제약 | 역할 |
|---|---|---|
| `products` | **기존 열:** `id`(PK), `name`, `description`, `price DECIMAL(10,2)`, `stock`<br>**추가 열:** `category_id`(FK, NULL 허용), `safety_stock`(기본 10), `lead_time_days`(기본 3), `created_at`, `updated_at`<br>**제약:** `CHECK (price >= 0 AND stock >= 0 AND safety_stock >= 0 AND lead_time_days >= 0)` | 기존 과제 테이블과 호환을 유지하며 카테고리·안전재고·리드타임을 확장했습니다. |
| `categories` | `id`(PK), `name`(UK), `created_at` | 상품 분류(A07)를 관리합니다. |
| `customers` | `id`(PK), `name`, `email`(UK), `phone`, `address`, `created_at` | 고객 정보(A11)를 관리합니다. |
| `orders` | `id`(PK), `customer_id`(FK), `ordered_at`, `status`(ENUM), `total_amount DECIMAL(12,2)`<br>**인덱스:** `(ordered_at)`, `(customer_id, ordered_at)` | 주문 헤더(A12)와 매출 집계 기준입니다. |
| `order_items` | `id`(PK), `order_id`(FK), `product_id`(FK), `quantity`(>0), `unit_price DECIMAL(10,2)`<br>**인덱스:** `(product_id)` | 주문 상세 및 판매 이력(A08, A10)의 단일 진실 원천입니다. |
| `stock_ins` | `id`(PK), `product_id`(FK), `quantity`(>0), `status`(ENUM: `PLANNED`/`RECEIVED`), `expected_date`, `received_at`, `memo`, `created_at`<br>**인덱스:** `(product_id, status)` | 입고 예정 및 확정 이력(A09)을 관리합니다. |
| `admins` | `id`(PK), `username`(UK), `password_hash VARBINARY(64)`, `salt VARBINARY(32)`, `created_at` | 관리자 인증 정보(A14)를 저장합니다. |

- **외래키 정책:** 5개 외래키 모두 `ON DELETE RESTRICT`입니다. 참조되는 카테고리·상품·고객을 삭제하려 하면 DB와 서비스 양쪽에서 차단하고 한국어 이유(`ConflictException`)를 안내합니다.
- **멱등 마이그레이션:** MySQL 8.0에는 `ADD COLUMN IF NOT EXISTS`가 없으므로 `sql/schema.sql`에서 `information_schema`를 조회해 없는 열과 제약만 동적 `ALTER TABLE`로 추가합니다. 기존 DB에 음수 가격·재고가 있으면 `CHECK` 제약 전에 0으로 정리하며, Workbench Safe Updates 모드에서도 오류 없이 반복 실행됩니다.
- **가상 데이터(`sql/seed.sql`):** `SeedGenerator`(고정 시드 `20261211`)가 카테고리 6개, 상품 40개, 고객 120명, 최근 90일 주문 약 2,500건을 `NOW()` 기준 상대 날짜로 생성합니다. 앱 시작 시 주문이 0건이면 자동 적용되며 기존 사용자 상품은 보존합니다.

### 5.2 ERD

`tools/market/tools/ErdGenerator.java`가 실제 MySQL `information_schema`(COLUMNS, KEY_COLUMN_USAGE)에서 7개 테이블과 5개 외래키 관계를 추출해 Mermaid `erDiagram`(`docs/erd.mmd`)과 PNG 이미지를 자동 생성했습니다.

![마켓 콘솔 ERD](erd.png)

---

## 6. 주요 코드

### 6.1 트랜잭션 템플릿(`Tx`)과 중첩 방지

`src/market/db/Tx.java`는 `read()`와 `write()` 메서드로 트랜잭션 경계를 통일합니다. `write()`는 자동 커밋을 끄고 성공 시 커밋, 예외 발생 시 롤백하며 `SQLException`을 한국어 `DataAccessException`으로 변환합니다. 같은 스레드에서 트랜잭션이 중첩되어 행 잠금 교착이 발생하지 않도록 `ThreadLocal`로 중첩 호출을 즉시 차단합니다.

### 6.2 입력 검증(`Inputs`)과 CSV 수식 주입 방어(`CsvExporter`)

- `Inputs.parseMoney()`는 앞뒤 공백·전각 숫자·세 자리 쉼표만 허용하고 지수 표기(`1e10`)·음수·소수 셋째 자리·자릿수가 틀린 쉼표(`12,5`)를 거부하며 항상 scale 2 `BigDecimal`을 반환합니다.
- `CsvExporter.write()`는 Excel 한글 호환을 위해 UTF-8 BOM과 CRLF를 사용하고, RFC 4180 따옴표 규칙과 수식 시작 문자(`=`, `+`, `-`, `@`, 탭, CR) 앞 `'` 접두 처리를 적용합니다(순수 음수 숫자는 보존). 임시 파일에 기록한 뒤 원자적으로 이동해 실패 시 반쯤 쓴 파일이 남지 않습니다.

### 6.3 관리자 인증(`AuthServiceImpl`, `PasswordHasher`)

- `PBKDF2WithHmacSHA256`(운영 600,000회, 16바이트 `SecureRandom` 솔트, 256비트 키)와 상수 시간 비교(`MessageDigest.isEqual`)를 사용합니다.
- 존재하지 않는 아이디도 더미 솔트로 동일 비용의 해시를 계산해 응답 시간으로 아이디 존재 여부가 드러나지 않게 합니다.
- MySQL 정렬 규칙(`utf8mb4_0900_ai_ci`)을 악용한 악센트·전각 변형 우회를 막기 위해 DB의 정규 아이디를 잠금 키로 사용하며, 5회 연속 실패 시 30초간 잠급니다. 비밀번호 `char[]`는 모든 경로의 `finally`에서 0으로 지웁니다.

### 6.4 주문 행 잠금·예측·UI 핵심 코드

`(화면 완료 후)` — 주문 시뮬레이터(`OrderServiceImpl`, `SimulatorServiceImpl`), 재고 예측(`ForecastServiceImpl`), 리퀴드 글래스·스프링 모션·대표 화면 핵심 코드 발췌를 이 절에 추가합니다.

---

## 7. 실행 결과

### 7.1 대표 기능 시연 (C2, C1, A12)

`(화면 완료 후)` — 대표 기능 3개(C2 실시간 주문 시뮬레이터, C1 재고 소진 예측과 발주 제안, A12 주문 관리)의 라이트/다크 실행 화면 캡처와 시연 설명을 추가합니다.

### 7.2 전체 화면 및 콘솔 모드 실행 결과

`(화면 완료 후)` — A01~A15 및 C3·C4 화면 캡처, 콘솔 모드(`run.sh console`) 실행 결과를 추가합니다.

---

## 8. 테스트 결과

### 8.1 검증 체계와 정적 분석 도구

| 도구 | 역할 | 실행 명령 |
|---|---|---|
| `javac --release 17 -Xlint:all,-path -Werror` | Java 17 호환 및 컴파일 경고 0건 강제 | `./check.sh build` |
| `scripts/scan-secrets.sh` / `.ps1` | UTF-8 BOM 및 실제 DB 비밀번호 혼입 차단 | `./check.sh lint` |
| google-java-format 2.0.0 | 다중 세션 코드 서식 통일 | `./check.sh fmt` / `lint` |
| Checkstyle 14.5.0 | 이름 규칙, 와일드카드 import 금지, public Javadoc, 줄 길이 100 | `./check.sh lint` |
| PMD 7.30.0 | 빈 catch, `printStackTrace`, 미사용 코드, 순환 복잡도(15) 검사 | `./check.sh lint` |
| JUnit 5 + ArchUnit 1.5.1 | 단위·DB 통합 테스트 및 계층 규칙 강제 | `./check.sh test` |

### 8.2 CI 구성 (`.github/workflows/ci.yml`)

GitHub Actions에서 세 운영체제 잡을 병렬 실행하며, 세 잡 모두 통과해야 `main` 브랜치에 병합할 수 있습니다.

| CI 잡 | 실행 환경 | JDK 구성 | DB 테스트 방식 |
|---|---|---|---|
| `build-ubuntu` | `ubuntu-latest` | 빌드·테스트 JDK 17, 린트 JDK 21 | MySQL 8.0 서비스 컨테이너로 전체 테스트 및 스냅샷 실행 |
| `build-windows` | `windows-latest` | 빌드·테스트 JDK 17, 린트 JDK 21 | `actions-setup-mysql`로 MySQL 8.0 설치 시도(실패 시 `MARKET_SKIP_DB_TESTS=1`로 전환) |
| `build-macos` | `macos-latest` | 빌드·테스트 JDK 17, 린트 JDK 21 | `actions-setup-mysql`로 MySQL 8.0 설치 시도(실패 시 `MARKET_SKIP_DB_TESTS=1`로 전환) |

### 8.3 테스트 결과표와 불변식·부하·성능 수치

`(화면 완료 후)` — Q3 추적표(`docs/traceability.md`) 기준 전체 테스트 통과 수, 기능별 입력 사례 결과표, `LedgerChecker` 장부 불변식 검사 결과, 8스레드 동시 주문 부하 테스트 수치, 리퀴드 글래스 오프스크린 프레임 시간(16ms 기준), 최종 CI 통과 기록을 이 절에 채웁니다.

---

## 9. 개발 소감

`(화면 완료 후)` — 전체 화면 통합, 동시성·성능 검증, 최종 제출 패키지 검수까지 마친 뒤 설계·구현·협업 과정에서 배운 점을 정리합니다.

---

## 10. AI 활용 내역

원본 기록은 `docs/ai-log.md`와 세션별 파일(`docs/ai-log/*.md`)에 누적 관리하고 있습니다. 아래는 현재까지 완료된 세션의 요약입니다.

| 단계 / 세션 | 주요 프롬프트 요지 | AI가 작성한 산출물 | 발생한 주요 에러와 해결 | 직접 판단·수정한 사항 |
|---|---|---|---|---|
| 기획 (설계·계획) | 과제 분석, 프로젝트 A 선택, A01~A15·C1~C4 기획, Swing 디자인·검증 게이트 설계 | 설계 문서, 구현 계획, HTML 시안, 유리 실험 데모 | JUnit 마일스톤 버전 오류 → 안정판 고정; PowerShell 5.1 한글 깨짐 → `.ps1` ASCII 전용화 | 프로젝트 A 선택, 라이트/다크 시안 채택, 리퀴드 글래스·CI 도입 결정 |
| 코디네이터 C2 (#2) | 도메인·예외·DbConfig·Tx·EventBus·입력 검증·CSV·인터페이스 TDD 구현 | 코어 계층 전체와 테스트 34개 | 쉼표 위치 무관 제거·금액 scale 불일치·Tx 중첩 교착·CSV 음수 처리 → 독립 검토 반영해 수정 | 전각 숫자 허용 규칙, CSV 수식 주입 방어, 자리표시자 동적 프록시 도입 |
| 코디네이터 C3 (#3) | 7테이블 스키마, 기존 `products` 멱등 마이그레이션 | `schema.sql`, `SchemaInitializer`, 테스트 7개 | MySQL 8 `ADD COLUMN IF NOT EXISTS` 미지원 → `information_schema` 동적 ALTER; Workbench Safe Updates 오류(1175) → 구간 해제·복원; `Asia/Seoul` 시간대 실패 → `+09:00` 오프셋 | 앱·제출용 SQL 단일화(`standalone` 구간 분리), `utf8mb4` 강제 |
| 코디네이터 C4 (#4) | 고정 시드 가상 데이터, `NOW()` 상대 날짜, 기존 상품 보존 | `SeedGenerator`, `seed.sql`, `SeedLoader`, 테스트 7개 | 기존 상품 ID 밀림 → `@pb/@cb/@ob` 오프셋 적용; 자정 직후 오늘 주문 0건 → 0시~현재 시각 비율 배치; 이메일 중복 → `seed.cNNN@example.com` | 날짜 구간별 현실적 주문 상태 분포, 고객 유형별 분포 설계 |
| QA Q1·Q2 (#5, #17) | Checkstyle·PMD·ArchUnit·3 OS CI·검토 기준·`LedgerChecker` 구축 | 린트 설정, `LayerRulesTest`, `ci.yml`, `review-brief.md`, `LedgerChecker` | JDK 17/21 도구 호환 분리; `scan-secrets.sh` grep 종료 코드 2 오판 수정; 다중 세션 DB 경합 → `MARKET_TEST_DB_NAME` 분리 | Swing 관용구 PMD 예외 기준, 역산 기준 재고 방식의 장부 불변식 검사 |
| 디자인 D0·D1·D2 (#6, #7, #8) | 화면 시안 10장, 테마·글꼴·아이콘, 스프링 모션 | 아트보드 10장, `ui/theme`, `ui/motion`, 폰트 서브셋·MCU 빌드 스크립트 | `SchemeTonalSpot` 채도 저하 → `SchemeFidelity`; OFL 예약 이름 제약 → `MarketSans` 개명; 서브셋 밖 글자 네모 → 합성 글꼴 적용 | 파스텔 파랑 포인트 색(`#3D6FC4`) 대비 AA 충족, 숫자 전용 tnum 글꼴 분리 |
| 워커 W1·W3·W5 백엔드 (#12, #14, #16) | 상품·카테고리·통계·콘솔, 고객·등급, 로그인·명령 팔레트 백엔드 TDD | 각 도메인 DAO·서비스·콘솔·팔레트 검색과 테스트 159개 | 재고 덮어쓰기 방지용 `expectedStock` 오버로드 추가; `utf8mb4_0900_ai_ci` 악센트·전각 변형으로 로그인 잠금 우회(Security Engineer 지적) → DB 정규 아이디를 잠금 키로 수정 | UNIQUE 중복은 `ValidationException`, 참조 중 삭제는 `ConflictException` 원칙 확정 |
| 문서 세션 (C6 일부, #20) | ERD 자동 생성기·테스트, 보고서·README 초안 선행 작성 | `ErdGenerator`, `ErdGeneratorTest`, `erd.mmd`, `erd.png`, `report-draft.md`, `README.md` | Checkstyle Javadoc `{@code ||--o{}` 파싱 오류 수정; `tools/` 테스트 클래스패스 및 ArchUnit 제외 경로 정비 | 테스트 DB 스키마 기반 ERD 생성·검증, W5 보안 권고 반영한 README 기본 계정 안내 |

`(화면 완료 후)` — 워커 W2·W4 백엔드, 디자인 D3·D4·D5, W1~W5 화면, 통합(C5), QA 최종 검증(Q2·Q3) 세션의 AI 활용 요약을 이 표에 이어 붙입니다.
