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
## 2026-12-11 디자인 세션 D2 (#8)
- 프롬프트(요지): 계획 D2 시그니처(`SpringSpec`, `Spring`, `Animator`, `Animation`)대로 스프링 모션을 TDD로 구현
- AI가 작성한 부분: `market.ui.motion` 4개 클래스, `SpringTest` 4개 테스트
- 발생한 에러와 해결:
  - 새 worktree에 빈 `tools/` 폴더가 없어 `check.sh`의 `find src test tools`가 실패하고 `set -euo pipefail` 때문에 `fmt`가 메시지 없이 종료됨 → 로컬에서 `tools/`를 만들어 진행하고 코디네이터에게 알림(main f188472에서 고쳐짐)
- 직접 판단하거나 고친 부분: 감쇠비를 감쇠 계수 `2ζ√k`(질량 1)로 바꾸어 적분, 거리 0.0005·속도 0.005 아래면 목표에 붙여 멈춤, 한 번에 처리하는 시간을 0.25초로 제한해 창이 멈췄다 돌아와도 튀지 않게 함, 모션 줄이기에서는 `onFrame(to)`와 `onDone`만 EDT에서 한 번 호출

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
