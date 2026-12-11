# AI 활용 기록

과제 제출물의 "AI 활용 내용(프롬프트, 에러 포함)"에 쓰는 원자료입니다. 각 세션은 작업 단위가 끝날 때마다 아래 형식으로 기록합니다.

```
## <날짜 시각> <세션> <이슈>
- 프롬프트(요지):
- AI가 작성한 부분:
- 발생한 에러와 해결:
- 직접 판단하거나 고친 부분:
```

## 2026-12-11 기획 세션 (설계·계획)
- 프롬프트(요지): 과제 안내문 분석, 프로젝트 A/B 비교와 선택, A01~A15 전부와 창의 기능 기획, Swing으로 상용 웹 수준 디자인이 가능한지 검토, 리퀴드 글래스·Material 3 Expressive 구현 가능성 조사, 검증 게이트 설계, 저장소 운영 규칙 설계
- AI가 작성한 부분: 설계 문서, 구현 계획, 대시보드 시안 3종(HTML), 리퀴드 글래스 실험 데모(Java2D)
- 발생한 에러와 해결:
  - 실험 데모에서 가로 스크롤바가 생겨 콘텐츠가 잘림 → 가로 스크롤 정책을 끔
  - 의존성 조회 시 최신 버전이 마일스톤(JUnit 6.2.0-M1)으로 나옴 → 안정판 JUnit Platform 1.14.5로 고정
  - ArchUnit이 요구하는 SLF4J 버전과 맞지 않게 적음(2.0.17) → POM을 확인해 2.0.19로 수정
  - 윈도우 PowerShell 5.1이 BOM 없는 UTF-8 스크립트를 ANSI로 읽어 한글이 깨질 위험 → `.ps1` 파일을 ASCII 전용으로 작성
- 직접 판단하거나 고친 부분: 프로젝트 A 선택, 시안 A/B를 라이트/다크로 채택, 접히는 사이드바, 리퀴드 글래스 채택, 공개 저장소, JUnit 5·CI·린트 도입, 와이어프레임을 캔버스에 두기로 결정

## 2026-12-11 코디네이터 세션 C2 (#2)
- 프롬프트(요지): 계획 Task C2대로 도메인 record·enum, 예외 계층, DbConfig, Tx, EventBus, 입력 검증, CSV 내보내기, DAO·서비스 인터페이스, AppContext를 작성하고 테스트를 먼저 쓰기
- AI가 작성한 부분: `src/market/{domain,error,config,db,event,util,dao,service,app}` 전체와 테스트 34개
- 발생한 에러와 해결:
  - 테스트를 먼저 작성해 컴파일 실패(83개 오류)를 확인한 뒤 구현함
  - 구현이 없는 서비스를 그냥 null로 두면 화면 작업 중 NullPointerException이 날 수 있어, 호출하면 한국어 메시지로 UnsupportedOperationException을 던지는 자리표시자(동적 프록시)를 넣음
- 직접 판단하거나 고친 부분: 금액 입력은 전각 숫자·쉼표·공백을 받아들이고 지수 표기·음수·소수 셋째 자리를 거부하는 규칙, CSV 수식 주입 방지(`=`, `+`, `-`, `@`, 탭)
- 독립 검토(새 검토 에이전트) 결과 반영:
  - 숫자 사이의 쉼표·공백을 위치와 상관없이 지워 `"12,5"`가 125가 되던 문제 → 세 자리 쉼표만 허용하고 숫자 사이 공백은 거부
  - 금액의 scale이 입력마다 달라 DB 값과 equals 비교가 어긋나던 문제 → 항상 scale 2로 맞춤
  - MySQL 계정 오류가 "데이터 처리 중 오류"로 보이던 문제 → 계정 오류, DB 없음 메시지를 따로 둠
  - 커밋 뒤 연결 닫기 실패를 실패로 보고해 재시도 시 주문이 두 번 들어갈 수 있던 문제 → 커밋 이후 닫기 실패는 로그만 남김
  - Tx 안에서 서비스를 다시 부르면 교착이 생길 수 있음 → 같은 스레드의 Tx 중첩을 막고 계획에 규칙으로 적음
  - CSV에서 음수가 텍스트(`'-500`)로 바뀌던 문제, CR로 시작하는 값, 실패 시 반쯤 쓴 파일 → 순수 숫자는 그대로 두고, CR도 막고, 임시 파일에 쓴 뒤 옮김
  - 빈 `tools/`·`config/`가 git에 없어 새 worktree에서 `check.sh build`가 조용히 실패하던 문제 → `check.sh`가 없는 디렉터리를 건너뛰게 고침(main)

## 2026-12-11 코디네이터 세션 C3 (#3)
- 프롬프트(요지): 계획 Task C3대로 7개 테이블 스키마와 기존 products 마이그레이션, 여러 번 실행해도 같은 결과
- AI가 작성한 부분: `res/schema.sql`(= `sql/schema.sql`), `SchemaInitializer`, 테스트 7개
- 발생한 에러와 해결:
  - MySQL 8.0은 `ADD COLUMN IF NOT EXISTS`를 지원하지 않음 → `information_schema`를 조회해 `PREPARE`/`EXECUTE`로 없을 때만 ALTER하도록 SQL 안에서 처리. 그래서 Workbench에서 이 파일만 실행해도 같은 결과가 남
  - 원본 코드는 음수 재고 입력을 막지 않아, 기존 DB에 음수가 있으면 CHECK 제약 추가가 실패함 → 제약을 걸기 전에 음수를 0으로 맞추고 테스트로 확인
- 직접 판단하거나 고친 부분: 앱과 제출용 SQL이 한 파일을 쓰도록 `-- >>> standalone` 구간(DB 생성·USE)을 앱에서만 건너뜀. 두 파일이 같은지 테스트로 확인
- 독립 검토(DB 검토 에이전트) 결과 반영:
  - MySQL Workbench 기본값(Safe Updates)에서 제출용 `sql/schema.sql`이 음수 정리 UPDATE에서 멈춤(ERROR 1175) → 그 구간만 `sql_safe_updates`를 잠시 끄고 되돌림. `mysql --safe-updates`로 두 번 실행해 확인
  - 원본 코드가 latin1 서버에서 만든 DB면 새 테이블도 latin1이 되어 한글 INSERT가 실패함 → 모든 테이블에 utf8mb4 지정, DB 문자셋 변경, products는 utf8mb4가 아닐 때만 변환
  - 세션 시간대 `Asia/Seoul`을 쓰려 했더니 MySQL 시간대 테이블이 없는 설치에서 `Unknown or incorrect time zone`으로 접속 자체가 실패함 → 이름 대신 오프셋(`+09:00`) 사용
  - 외래키 검사의 공유 잠금 때문에 입고 일괄 등록과 주문 처리가 교착(1213)될 수 있음 → 워커 공통 규칙에 product_id 오름차순 원칙을 추가
## 2026-12-11 20:30 QA 세션 Q1 (#5)
- 프롬프트(요지): 계획의 Task Q1대로 Checkstyle·PMD 규칙, ArchUnit 계층 규칙 6개, 세 OS CI, PR 검토 기준(`review-brief.md`)을 작성하고, 각 규칙이 위반을 실제로 잡는지 임시 위반 클래스로 확인하기
- AI가 작성한 부분: `config/checkstyle.xml`, `config/pmd.xml`, `test/market/arch/LayerRulesTest.java`, `.github/workflows/ci.yml`, `docs/review-brief.md`, `check.sh`·`scripts/check.ps1`의 lint 디렉터리 처리
- 발생한 에러와 해결:
  - Checkstyle 14.5.0의 `MissingJavadocMethod`에 `accessModifiers` 속성이 없어 설정 로드 실패 → `scope=public`으로 바꿈
  - `tools/`가 없을 때 PMD가 `No such file tools`로 종료 코드 1을 냄 → 있는 디렉터리만 넘기도록 lint를 고침
  - `test/`·`tools/`가 없으면 `set -o pipefail` 때문에 `./check.sh build`가 메시지 없이 종료 코드 1로 끝남 → 코디네이터가 main에서 같은 방식으로 고쳐 그 수정을 따름
  - google-java-format 2.0.0과 Checkstyle 14.5.0이 JDK 21용 class file(65)이라 JDK 17에서 `UnsupportedClassVersionError` → CI에서 빌드·테스트는 JDK 17, lint만 JDK 21로 나눔
  - C2 병합 뒤 rebase하니 `scripts/scan-secrets.sh`가 `InputsTest`의 숫자 리터럴 안에 든 비밀번호 부분 문자열을 출력하고도 통과시킴. 없는 대상 디렉터리 때문에 grep이 종료 코드 2를 냈고, `if grep`이 이를 "일치 없음"으로 처리한 것이 원인 → 있는 경로만 검사하고 grep 오류도 실패로 처리하도록 고침. 리터럴은 코디네이터 승인을 받아 같은 자릿수의 다른 숫자로 바꿈
  - C2 코드에서 PMD 6건(`AvoidCatchingGenericException` 등) → 코디네이터 승인을 받아 의도한 코드에 `// NOPMD: <이유>`를 붙이고, 메서드 하나짜리 인터페이스마다 나오는 `ImplicitFunctionalInterface`는 규칙에서 뺌
  - google-java-format이 한글 Javadoc을 다시 접어 `./check.sh lint`가 서식 오류를 냄 → `./check.sh fmt`로 맞춤
- 직접 판단하거나 고친 부분: 윈도우·macOS MySQL은 `shogo82148/actions-setup-mysql`(세 OS 모두 8.0.46 바이너리 제공)로 설치를 시도하고, 설치나 접속 확인이 실패할 때만 `MARKET_SKIP_DB_TESTS=1`로 DB 테스트를 건너뛰게 함. ArchUnit 검사에서 테스트 클래스(`out/test`)는 제외함. PMD에서 Swing 관용구와 겹치는 규칙(`ConstructorCallsOverridableMethod`, `AccessorMethodGeneration` 등)과 다른 도구가 이미 검사하는 규칙(`SystemPrintln`, `MissingSerialVersionUID`)을 뺌

## 2026-12-11 코디네이터 세션 C4 (#4)
- 프롬프트(요지): 계획 Task C4대로 고정 씨앗의 가상 데이터 생성기, NOW() 기준 상대 날짜, 기존 상품 보존, 다시 만들기
- AI가 작성한 부분: `SeedCatalog`(카테고리 6, 상품 40), `tools/market/tools/SeedGenerator`, `res/seed.sql`(= `sql/seed.sql`), `SeedLoader`, 테스트 7개
- 발생한 에러와 해결:
  - 기존 상품이 있으면 자동 증가 ID가 밀려 주문 상세가 엉뚱한 상품을 가리킬 수 있음 → 시작할 때 `@pb`, `@cb`, `@ob`에 기존 최대 ID를 담고 모든 ID를 그 뒤에 이어 붙임
  - 오늘 날짜 주문을 `CURDATE() + 분`으로 만들면 미래 시각 주문이 생김 → 오늘 주문은 `NOW() - n분`으로 생성
  - 사용자가 가상 카테고리에 자기 상품을 넣은 뒤 다시 만들기를 하면 외래키 때문에 카테고리 삭제가 실패함 → 사용 중인 카테고리는 남기고 `INSERT IGNORE`로 다시 씀
- 직접 판단하거나 고친 부분: 주문 상태를 무작위가 아니라 최근 주문일수록 결제·배송 중이 많게 생성(오래된 주문이 "결제 완료"로 남는 비현실성 제거). 고객을 큰손·신규·이탈 위험·단골·일반 유형으로 나눠 RFM 등급이 고르게 나오게 함
- 독립 검토(테스트 분석 에이전트) 결과 반영:
  - 자정 직후 불러오면 오늘 주문이 0건이 되고 어제가 2배가 됨 → 오늘 주문을 0시~불러온 시각 사이에 비율로 배치. `SET TIMESTAMP`로 00:05·23:59를 흉내 내는 테스트 추가
  - 사용자가 `user001@example.com` 고객을 먼저 등록하면 시드가 매번 중복 키로 실패 → 가상 이메일을 `seed.cNNN@example.com`으로 변경
  - 다시 만들기가 이름만 같은 사용자 상품을 지움 → 이름과 설명이 모두 같을 때만 삭제
  - 다시 만들기 중간 실패 시 롤백을 확인하는 테스트가 없음 → 트리거로 일부러 실패시켜 전후 행 수가 같은지 확인
  - 결제 완료·배송 중 주문이 너무 적고 신규 고객 등급이 3명뿐 → 최근 구간 상태 비율 조정, 신규 유형 고객은 1건만 주문

## 2026-12-11 21:10 기능 워커 W2 1단계 백엔드 (#13)
- 프롬프트(요지): 계획 Task W2의 Step 1~4(입력 사례 표 테스트 작성 → 실패 확인 → 주문·입고·판매 이력 DAO와 서비스, 주문 시뮬레이터 구현 → 통과 확인). Review Focus 5(시뮬레이터 실행 중 수정·삭제·종료) 테스트를 핵심으로 하고, 재고 복구와 일괄 발주는 product_id 오름차순으로 처리하기
- AI가 작성한 부분: `JdbcOrderDao`, `JdbcStockInDao`, `JdbcSalesDao`, `OrderServiceImpl`, `StockInServiceImpl`, `SalesServiceImpl`, `SimulatorServiceImpl`, 테스트 54개(`OrderServiceTest` 23, `StockInServiceTest` 14, `SalesServiceTest` 7, `SimulatorServiceTest` 10), 테스트 지원 클래스(`test/market/testsupport/`)
- 발생한 에러와 해결:
  - 상품·고객 DAO 구현(W1·W3)이 아직 없어 테스트와 시뮬레이터를 조립할 수 없음 → 코디네이터에게 물어, 계약 인터페이스를 그대로 구현한 최소 DAO를 `test/market/testsupport/`에만 두기로 함. 상품 삭제 경쟁 테스트는 ProductService.delete 대신 같은 절차(Tx 안에서 isReferenced 확인 후 delete)를 테스트에서 실행
  - 테스트를 먼저 쓰고 빌드해 컴파일 실패(18개 오류)를 확인한 뒤 구현함
  - PMD `ReplaceJavaUtilDate` 위반 → 시각을 `java.sql.Timestamp` 대신 `LocalDateTime`으로 주고받음. 이렇게 하면 JVM 시간대가 UTC인 CI에서도 저장 값이 바뀌지 않아 `TZ=UTC`로도 테스트를 돌려 확인함
  - 같은 주문을 두 스레드가 동시에 취소하면 둘 다 "결제 완료"를 읽고 재고를 두 번 되돌릴 수 있음 → 쓰기 트랜잭션 안의 `findById`가 주문 행을 `FOR UPDATE OF o`로 잠그게 하고 동시 취소 테스트를 추가
- 직접 판단하거나 고친 부분:
  - 주문 처리에서 재고를 먼저 잠근 뒤 고객·상품을 읽음. 일반 SELECT가 잠금 이후의 최신 값을 보게 하려는 순서임
  - 시각은 초 단위로 잘라 저장(DATETIME이 소수 초를 반올림해 23:59:59.7이 다음 날이 되는 것을 막음)
  - 계약의 `StockInDao.insert`에 시각 인자가 없어 `JdbcStockInDao`가 생성자로 `Clock`을 받아 created_at을 채움
  - 시뮬레이터는 실행마다 스케줄러를 따로 두고, 정지 시 대기 중인 예약은 버리고 처리 중인 한 건만 끝까지 마치게 한 뒤 최대 1.5초 기다림. 리스너 안에서 stop()을 불러도 자기 스레드를 기다리지 않음
- 독립 검토(Database Optimizer) 결과 반영: 차단 0건. 권고 가운데 두 가지를 고침
  - 입고 등록·일괄 발주가 상품을 잠그지 않고 존재만 확인해, 그사이 상품이 지워지면 외래키 오류(1452)가 사용자에게 갈 수 있음 → 등록 전에 `lockStocks`로 product_id 오름차순 잠금 후 확인
  - 입고 예정일이 MySQL DATE 범위를 넘으면 SQL 오류가 남 → `ValidationException("expected")`로 막고 테스트 2개 추가
