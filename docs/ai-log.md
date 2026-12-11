# AI 활용 기록

과제 제출물의 "AI 활용 내용(프롬프트, 에러 포함)"에 쓰는 원자료입니다. 각 세션은 작업 단위가 끝날 때마다 아래 형식으로 기록합니다.

```

> 여러 세션이 이 파일 끝에 동시에 덧붙여 병합할 때마다 충돌이 났습니다. 그래서 2026-12-11 이후 기록은 세션별 파일 `docs/ai-log/<세션>.md`(coordinator, qa, design, w1~w5)에 남깁니다. 이 파일은 그 전까지의 기록이고, 보고서용 정리는 C6에서 두 곳을 합쳐 만듭니다.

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

## 2026-12-11 디자인 세션 D1 (#7)
- 프롬프트(요지): 계획 D1 시그니처대로 테마·글꼴·아이콘 구현, 제출 용량 때문에 Pretendard 서브셋, material-color-utilities 포함 방식 결정, Lucide 아이콘과 라이선스 기록
- AI가 작성한 부분: `market.ui.theme`(Theme, ThemeMode, Tokens, Fonts, Icons, DynamicPalette, ColorMath), `res/theme/*.properties`, `scripts/subset-fonts.py`, `scripts/build-mcu-jar.sh`, `ThemeTest`, `ContrastTest`, `docs/ui-components.md`
- 발생한 에러와 해결:
  - 계획대로 `SchemeTonalSpot`을 쓰면 seed `#4F46E5`의 라이트 강조색이 `#5A5892`가 되어 ΔE 10 테스트를 통과할 수 없음 → seed 채도를 유지하는 `SchemeFidelity`로 바꾸고 코디네이터에게 확인
  - material-color-utilities는 공식 Maven 배포본이 없고, 소스를 넣으면 androidx·errorprone 어노테이션과 `-Xlint` 경고, 린트 제외가 필요함 → 고정 커밋을 받아 어노테이션만 지우고 컴파일하는 jar 빌드 스크립트를 만듦
  - jar 빌드에서 `@CheckReturnValue`가 남아 컴파일 실패 → 지우는 어노테이션 목록에 추가
  - SIL OFL의 예약 글꼴 이름 조항 때문에 서브셋 글꼴은 Pretendard라는 이름을 쓸 수 없음 → 글꼴 이름을 MarketSans로 바꿈
- 직접 판단하거나 고친 부분: 배경·글자·상태 색은 seed와 상관없이 시안 A/B 값을 유지하고 강조색 계열만 동적으로 만듦, 라이트에서 흰 글자 대비가 4.5:1 이상이면 시안처럼 흰색을 씀, seed 하나(`#4F46E5`)로 라이트·다크를 모두 만듦(사용자 결정: 두 테마의 포인트 색을 맞춤). 다크 primary(톤 80, `#C3C0FF`)는 채도 35로 탁해 보여 같은 팔레트의 톤 65(`#9492FF`, 채도 56, 다크 표면 대비 6.8:1)를 다크 강조색으로 씀, Swing에서 tnum을 켤 수 없어 숫자 전용 글꼴을 따로 만듦, 초성 검색 입력과 전각 숫자 입력이 보이도록 호환 자모와 전각 ASCII를 서브셋에 넣음
- 포인트 색 변경(사용자 요청: 적당히 진한 파스텔 파랑): 예시 범위 `#4A7FD6`~`#5B8DEF`는 흰 글자 대비가 3.2~3.96:1이라 AA를 넘지 못해, 같은 색상각(266°)·채도(52)에서 한 단계 진한 `#3D6FC4`(흰 글자 4.92:1, 라이트 배경 4.59:1)를 고름. 다크 강조색은 톤 65 `#6E9DF5`(다크 표면 6.79:1)
- QA 차단 해소(서브셋 밖 글자): `Font.createFont`로 읽은 글꼴에는 대체 글꼴이 없어, 2,350자 밖 한글(똠·햏·뷁)과 €·中이 네모로 보임 → 등록한 이름으로 FlatLaf `FontUtils.getCompositeFont`를 불러 시스템 대체 글꼴이 붙은 합성 글꼴을 씀
  - 리눅스에서는 "MarketSans Bold"를 전체 이름으로 찾지 못해 Bold만 대체 글꼴이 빠짐(데스크탑 WSL에서 €로 확인) → 패밀리+굵게로도 찾고, 찾은 글꼴 이름이 원래와 같을 때만 씀
  - 맥 JDK는 기본 Dialog 글꼴이 합성 글꼴이 아니라서, 직접 읽은 글꼴에 대체 글꼴을 붙이지 않음(오프스크린 렌더링으로도 네모 확인) → 테스트는 "시스템이 그릴 수 있는 글자는 앱 글꼴도 그린다"를 윈도우·리눅스에서 확인하고 맥에서는 건너뜀. 맥은 개발 기기에만 해당

## 2026-12-11 디자인 세션 D0 (#6)
- 프롬프트(요지): 시안 캔버스에 주요 화면 시안(상품, 주문, 새 주문, 시뮬레이터, 고객 등급, 재고 예측, 로그인, 명령 팔레트, 사이드바 접힘, 다크 대시보드)을 라이트 기준 1440폭 아트보드로 추가하고 워커 이슈에 링크 댓글 달기
- AI가 작성한 부분: 아트보드 10장(HTML), 이슈 #6·#12~#16 댓글
- 발생한 에러와 해결: 헤드리스 Chrome으로 그려 확인했을 때 주문·고객 등급 표가 좁고 시뮬레이터 조작 패널이 늘어나 있음 → 열 폭과 배치를 고침. 시안 A의 주문 #312 합계가 상세 합과 맞지 않음 → 상세 합(₩141,000)으로 맞춤
- 직접 판단하거나 고친 부분: 기존 아트보드(A, B, C)는 건드리지 않고 새 파일만 추가, 위험 등급 표기를 긴급·주의·여유·판매 없음으로 정함, 캔버스는 Google Fonts만 쓸 수 있어 시안 A의 글꼴(IBM Plex Sans KR, Inter)을 유지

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

## 2026-12-11 디자인 세션 D3 (#9)
- 프롬프트(요지): 승인된 실험 데모(GlassSpike)의 리퀴드 글래스 알고리즘을 계획 D3 시그니처로 옮기고, 절반 해상도 블러·변위 맵 캐시·dirty 아닐 때 재사용을 넣기
- AI가 작성한 부분: `market.ui.glass`(Backdrop, GlassStyle, GlassRenderer, GlassSurface, DisplacementMap, FastBlur), `GlassRendererTest` 5개 테스트, 측정용 임시 프로그램(저장소 밖)
- 발생한 에러와 해결:
  - `edgeIsDisplaced`가 20px 줄무늬에서 실패함. 변위가 줄무늬 경계를 거의 넘지 않는 배치 문제였음 → 10px 줄무늬, 가장자리 19px 구간으로 바꿈(굴절이 없으면 0개가 달라져 여전히 실패하는 테스트임)
  - `GlassSurface` 생성자의 `setOpaque`가 `-Xlint:this-escape` 경고로 빌드 실패 → 하위 클래스 상태를 읽지 않음을 주석으로 적고 생성자에만 경고를 끔
  - 첫 측정(2배, 헤드리스)에서 패널 640×380이 25ms, 캐시된 그리기도 9ms → 채도 보정을 절반 해상도 캡처에 한 번만 하고, 샘플 좌표를 행·열 인덱스로 미리 계산하고, 틴트·광택·테두리를 이미지로 캐시해 다시 그릴 때만 유리 버퍼에 얹고, 이미지를 장치 좌표로 1:1 블릿하게 바꿔 15ms·4ms로 줄임
  - main(Q1)의 PMD 규칙에 D1 `Icons`(UseProperClassLoader), D2 `SpringSpec`(LogicInversion)이 걸림 → 각 브랜치에서 고침
- 직접 판단하거나 고친 부분: 틴트·광택·테두리·그림자는 렌더러가 아니라 `GlassSurface`가 맡게 나눔(테스트가 순수 굴절 결과를 비교할 수 있도록), 라이트 틴트 알파를 120에서 70으로 낮춤(유리 뒤가 비치도록), 전역 "유리 효과 줄이기" 스위치를 W5 설정 화면용으로 둠

## 2026-12-11 디자인 세션 D4 (#10)
- 프롬프트(요지): 계획 D4의 고정 시그니처대로 공용 컴포넌트(카드, 지표 카드, 버튼, 입력, 표, 토스트, 대화상자, 토글, 차트 4종, EDT 유틸)를 만들고 라이트·다크로 그려 시안과 비교하기
- AI가 작성한 부분: `market.ui.components` 전체와 `charts` 하위 패키지(차트는 하위 에이전트가 따로 작업한 것을 옮겨 옴), 테스트 4개 클래스(`DataTableTest`, `FormDialogTest`, `MoneyFieldTest`, `ChartsTest`), `docs/ui-components.md` 컴포넌트 절, 스냅숏 2장
- 발생한 에러와 해결:
  - `DataTable`에서 `JTable`을 필드 초기화로 만들었더니 열 정의가 대입되기 전에 모델이 열 수를 물어 NPE → 생성자에서 열 정의를 넣은 뒤 만들도록 옮김
  - `List.of`로 만든 목록 필드가 `-Xlint:serial` 경고(직렬화 불가 타입)로 빌드 실패 → `transient`로 표시
  - 갤러리 렌더에서 선택한 행이 칠해지지 않음. `printAll`로 그리면 JTable이 인쇄용으로 판단해 선택을 그리지 않기 때문이었음 → 컴포넌트 문제가 아니어서 갤러리만 `paint`로 바꿈
  - 지표 카드 숫자가 보이지 않음. 공간이 모자랄 때 GridBagLayout이 최소 크기(0)로 줄였기 때문 → 숫자 영역 최소 크기를 선호 크기로 맞춤
  - 높이가 낮은 선 그래프에서 세로축 글자가 겹침 → 줄 간격이 글자 높이보다 좁으면 글자만 건너뛰게 함
- 직접 판단하거나 고친 부분: CI(우분투)가 화면 없는 환경이라 `JDialog`를 만들 수 없음 → `FormDialog`를 대화상자로 감싸지는 패널로 만들고 검증 흐름(`submit`)을 창 없이 시험할 수 있게 함. 토스트도 창 없이 레이어드 패널만 있으면 뜨게 해 D5의 전역 오류 처리기 테스트가 개수를 셀 수 있게 함. 선택한 행은 옅은 포인트 색(`accentSoft`)으로는 구분이 안 돼 표면색에 포인트 색 12%를 섞음
- 독립 검토(Frontend Developer 에이전트) 결과 반영:
  - `MoneyField.setValue`가 소수를 반올림해, 12,000.50원 상품을 손대지 않고 저장해도 12,001원이 됨 → 소수를 유지하는 형식으로 바꾸고 다시 읽어 같은 금액인지 테스트
  - 저장 중에 Esc나 창 닫기로 폼이 닫히면 저장은 끝났는데 화면은 취소로 처리함 → 닫기 동작을 폼이 가로채 저장 중에는 무시하고, 입력 칸도 잠금. 결과가 null인 폼을 위해 `wasSaved()` 추가
  - 지표 카드에 "—"를 넣어도 진행 중이던 카운트업이 숫자를 다시 그림, "2026년"이 "2,026년"이 됨 → 애니메이션을 취소하고 쉼표는 원래 글자에 있을 때만 넣음
  - 기본 로케일이 독일어면 금액 칸에 "12.000"이 들어가 12원으로 읽힘 → 모든 숫자 형식에 `Locale.KOREA` 지정
  - 창이 닫힌 뒤 `Ui.async` 오류 토스트가 보이지 않는 패널에 붙음 → 보이는 호스트·창을 먼저 찾고 기본 호스트는 약한 참조로 보관. 실패 뒤 정리용 `Ui.async(work, onSuccess, onFailure)` 추가
  - 일괄 작업 바 유리가 스크롤 뒤 갱신되지 않고 마지막 행을 가림, 표 칸 배지·런웨이 막대 툴팁이 사라짐, 테마 전환 뒤 일부 글자색이 남음, 토글·배지가 화면 읽기 프로그램에 노출되지 않음 → 각각 고침
- D2 QA 권고 반영(코디네이터 요청, 이 브랜치에서): `Animation.retarget(double)`·`value()` 추가(지표 카드 연속 갱신과 토글 연타에서 속도를 이어받음), 애니메이션마다 만들던 Swing 타이머를 공용 타이머 하나로 바꿈, from·to가 NaN이면 타이머가 끝나지 않던 문제를 예외로 막음, 마지막 프레임 안에서 취소해도 onDone이 불리던 문제 수정, `cancelled`를 volatile로. `AnimatorTest` 5개 추가

## 2026-12-11 디자인 세션 D5 (#11)
- 프롬프트(요지): 계획 D5 시그니처(`Page`, `NavGroup`, `PageRegistry`, `Pages.registerAll`, `AppShell(ctx, registry)`의 open·navigate·frame·setCommandPalette·setLiveIndicator, `GlobalErrorHandler.install`)를 그대로 지키며 앱 셸과 대시보드 배치를 만들기
- AI가 작성한 부분: `market.ui.shell`(AppShell, Sidebar, TopBar, Router, Page, NavGroup, PageRegistry, AmbientBackground, GlobalErrorHandler, CommandHook), `market.ui.pages.Pages`, `DashboardPage`(배치만), 테스트 4개 클래스, 스냅숏 3장
- 발생한 에러와 해결:
  - CI(우분투)는 화면이 없어 `JFrame`을 만들면 `HeadlessException` → 창을 처음 필요할 때 만들도록 하고, 셸의 배치·전환·오류 토스트는 창 없이 시험하게 함. 로컬에서도 `-Djava.awt.headless=true`로 돌려 확인
  - 화면이 없는 환경에서 `Toolkit.getMenuShortcutKeyMaskEx()`가 `HeadlessException`을 던짐 → 그때는 Ctrl을 씀
  - 상단바 단추의 "⌘K"가 깨져 보임. 줄인 글꼴(MarketSans)에 ⌘ 글리프가 없기 때문 → command 아이콘 옆에 K만 씀
  - 일반 `JComponent`는 `getAccessibleContext()`가 null이라 사이드바·LIVE 표시에 읽기 이름을 넣다 NPE가 날 수 있었음 → 각각 접근성 객체를 만들어 돌려줌
  - PMD `UseLocaleWithCaseConversions`(운영체제 이름 소문자 변환) → `Locale.ROOT` 지정
- 직접 판단하거나 고친 부분: 사용자가 직접 접은 사이드바는 창을 넓혀도 펼치지 않음. 같은 오류 문구가 짧은 시간에 반복되면 토스트를 한 번만 띄움. 명령 팔레트는 W5가 붙이므로 팩토리가 없을 때는 상단바 단추를 숨김
- 독립 검토(프론트엔드 개발 에이전트) 결과 반영:
  - 1100px 미만 창에서 사이드바를 펼치면 레이아웃 때마다 다시 접혀 펼 수 없음 → 경계를 넘을 때만 반응하게 하고 `userCanExpandInNarrowWindow` 테스트 추가
  - 화면의 `onShow`·`onHide`가 예외를 던지면 전환이 멈추고 그 화면을 떠날 수 없음 → 각각 감싸 전역 처리기로 넘기고 전환은 끝까지 진행, `pageCallbackErrorDoesNotBlockNavigation` 테스트 추가
  - 테마를 바꿔도 지금 보이지 않는 화면은 LAF가 바뀌지 않음 → 테마 리스너에서 나머지 화면에도 `updateComponentTreeUI`
  - 표가 있는 화면에서 스크롤바가 두 겹으로 생김 → `AppShell.FILL_VIEWPORT` 속성으로 화면 높이를 창에 맞출 수 있게 함
  - 화면이 많거나 창이 낮으면 메뉴가 접기 단추 밑으로 들어가 누를 수 없음 → 메뉴 영역을 잘라 그리고 휠·방향키로 스크롤
  - Tab 자동 스크롤 시 초점 칸이 상단바 밑에 숨음, 유리 갱신 타이머가 멈추지 않음, 전환 스냅샷이 페이지 전체 크기·저해상도·스크롤 위치 불일치 → 각각 고침
  - 닫힌 팔레트의 Esc·Ctrl+K 액션이 같은 창의 다른 키 동작을 가로챔, 팔레트 초점 복원·Tab 가둠·화면 이동 시 닫기 없음, `setLiveIndicator`의 EDT 계약 없음, 반복 예외 로그 폭주, 명령 단추 읽기 이름 "K" → 각각 고침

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

## 2026-12-11 기능 워커 W1 1단계(백엔드) (#12)
- 프롬프트(요지): 계획 Task W1의 Step 1~4대로 상품·카테고리·통계 DAO와 서비스, 기존 메뉴 1~4를 유지하는 콘솔을 테스트부터 작성하고 AppContext에 연결하기. 재고 덮어쓰기 금지 규칙을 따르기
- AI가 작성한 부분: `JdbcProductDao`, `JdbcCategoryDao`, `ProductServiceImpl`, `CategoryServiceImpl`, `StatsServiceImpl`, `ConsoleApp`, AppContext의 W1 세 줄, 테스트 59개(입력 사례 표 24개와 경계 사례)
- 발생한 에러와 해결:
  - 테스트를 먼저 작성해 컴파일 실패(47개 오류)를 확인한 뒤 구현함
  - C2 계약의 `updatePriceAndStock(id, price, stock)`에는 사용자가 읽은 재고를 넘길 자리가 없어 `WHERE id = ? AND stock = ?` 규칙을 지킬 수 없음 → 코디네이터 승인을 받아 `expectedStock`을 받는 판을 DAO·서비스에 덧붙이고, 기존 판은 행을 잠근 뒤 덮어쓴다고 Javadoc에 적음
  - PMD가 `java.sql.Timestamp` 사용(`ReplaceJavaUtilDate`), `search`의 순환 복잡도 16, 집계 쿼리의 `rs.next()` 미확인을 잡음 → `LocalDateTime`을 `setObject`/`getObject`로 넘기고, WHERE 조립과 가격 범위 검사를 메서드로 나누고, `rs.next()` 결과를 확인함
  - 카테고리 삭제 경쟁에서 FK 오류(1451)를 `ConflictException`으로 바꾸는 곳에 PMD `PreserveStackTrace` → `ConflictException`에 원인 인자가 없어 `// NOPMD: 원인 인자 없음`으로 남김
- 직접 판단하거나 고친 부분:
  - LIKE 이스케이프 문자를 역슬래시 대신 `!`로 함(sql_mode `NO_BACKSLASH_ESCAPES`에 따라 뜻이 달라지지 않게)
  - 상품 삭제는 행을 `FOR UPDATE`로 잠근 뒤 참조 여부를 확인해, 확인과 삭제 사이에 주문이 끼어들지 못하게 함
  - 카테고리 이름 중복은 계획 표대로 `ValidationException("name")`으로 하고 `CategoryService` Javadoc을 고침(코디네이터 확인)
  - 카테고리별 통계에는 상품이 있는 카테고리만 나오고, 카테고리 없는 상품은 '미분류' 한 줄로 묶음
  - 콘솔 2번 메뉴는 먼저 상품을 조회해 현재 가격·재고를 보여 주고, 읽은 재고를 `expectedStock`으로 넘김. 검색 결과가 없으면 "검색 결과가 없습니다."를 출력함
- 독립 검토(DB 검토·테스트 분석 에이전트) 결과 반영:
  - 필터를 함께 쓸 때 자리표시자 순서, NAME·STOCK 정렬, `update(id, draft)` 성공 경로, `updateDetails` 빈 이름 검사 테스트가 없음 → 테스트 4개 추가
  - 기존 3인자 수정 메서드가 판매된 재고를 지울 수 있다는 지적 → 계약상 남겨 두되 Javadoc에 화면·콘솔은 쓰지 않는다고 분명히 적음
## 2026-12-11 기능 워커 W5 1단계 백엔드 (#16)
- 프롬프트(요지): 계획 Task W5의 Step 1~4만 진행. AuthServiceImpl, PasswordHasher(PBKDF2WithHmacSHA256, 운영 600,000회·테스트 1,000회, 솔트 16바이트, 5회 실패 시 30초 잠금), Preferences, 명령 팔레트의 화면 아닌 부분(Command, CommandRegistry, PaletteSearch)을 TDD로 만들고 AppContext에 연결
- AI가 작성한 부분: `JdbcAdminDao`, `AuthServiceImpl`, `PasswordHasher`, `Preferences`, `ui/palette/{Command,CommandRegistry,PaletteItem,PaletteSearch}`, AppContext의 로그인 서비스 한 줄, 테스트 7개 클래스 56개
- 발생한 에러와 해결:
  - 테스트를 먼저 쓰고 빌드하니 구현 클래스가 없어 컴파일 오류 66건(의도한 실패) → 구현 후 55개 통과. AppContext 테스트는 자리표시자 프록시가 반환되어 실패하는 것을 확인한 뒤 한 줄을 바꿔 통과
  - PMD 4건: `ResultSet.next()` 반환값 미확인 2건 → 결과가 없으면 `SQLException`을 던지도록 고침. 중복 키를 `ConflictException`으로 바꿀 때 원인을 잃는다는 `PreserveStackTrace` → C2 계약의 `ConflictException`에 원인 인자가 없어 이유를 적고 `NOPMD` 처리. `SimplifyBooleanReturns` 1건 → 식 하나로 합침
  - google-java-format이 람다 들여쓰기를 바꿔 놓아 스크립트로 한 문자열 치환이 적용되지 않음 → 서식을 맞춘 뒤의 파일을 읽고 다시 고침
- 직접 판단하거나 고친 부분(계획과 다르게 정한 점):
  - `AdminDao.insert`에 시각 인자가 없어, `created_at`을 Clock 값으로 넣으려고 `JdbcAdminDao` 생성자에서 `Clock`을 받음(인터페이스는 그대로)
  - 5번째 실패 자체도 잠금 메시지와 30초를 돌려줌. 잠금이 풀리면 실패 횟수도 0부터 다시 셈
  - 없는 아이디도 같은 방식으로 실패를 세고 잠그며, 더미 솔트로 해시를 한 번 계산해 응답 시간으로 아이디 존재 여부가 드러나지 않게 함
  - 잠금 키는 소문자 아이디(DB 정렬 규칙이 대소문자를 구분하지 않으므로)
  - `createAdmin`은 비밀번호 8~128자, 같은 아이디는 `ConflictException`. 해시 계산은 트랜잭션 밖에서 함
  - `PaletteSearch` 결과 타입으로 `PaletteItem`(sealed: 명령·상품·고객·주문)을 추가. 상품·고객은 그룹마다 최대 5개라 명령이 많아도 데이터 결과가 밀려나지 않음. 서비스 오류는 삼키지 않고 올림
  - `Preferences`의 테마 기본값은 시스템 설정 따르기
- 독립 검토(Security Engineer) 결과 반영:
  - 잠금 키가 입력 아이디의 소문자라, DB 정렬 규칙이 같은 아이디로 보는 변형(`ádmin`, `ＡＤＭＩＮ`, 결합 악센트, U+200C)으로 잠금을 우회할 수 있었음 → 먼저 조회하고 계정이 있으면 DB의 정규 아이디로 잠금 키를 정함. 회귀 테스트 `lockIgnoresAccentAndWidthVariants`로 수정 전 실패를 확인함
  - 권고(실패 기록 정리, README 기본 계정 안내, `ensureDefaultAdmin` 호출 위치, 화면에서 `Admin` 보관 범위)는 화면 단계(Step 5)에서 다룸
## 2026-12-11 기능 워커 W3 (#14, 백엔드 단계)
- 프롬프트(요지): 계획 Task W3의 Step 1~4대로 고객 DAO·서비스와 고객 등급 규칙·서비스를 테스트부터 작성하고 AppContext에 연결하기. AnalyticsDao JDBC 구현은 W4 담당이라 등급 서비스는 가짜 DAO로 시험하기
- AI가 작성한 부분: `JdbcCustomerDao`, `CustomerServiceImpl`, `SegmentRules`, `SegmentServiceImpl`, AppContext의 W3 두 줄, 테스트 44개(`CustomerServiceTest` 24, `SegmentServiceTest` 6, `SegmentRulesTest` 14)
- 발생한 에러와 해결:
  - 테스트를 먼저 작성해 컴파일 실패(오류 26개)를 확인한 뒤 구현함
  - PMD `PreserveStackTrace`: 중복 키 오류를 `ValidationException`으로 바꿀 때 원인이 사라짐 → `initCause`로 원래 SQLException을 붙임
  - 테스트에 넣은 전화번호 숫자 리터럴이 비밀번호 검사(`scan-secrets.sh`)에 걸림 → 다른 숫자로 바꿈
  - `CustomerDao.insert`에 시각 인자가 없어 created_at을 DB 기본값에 맡기게 되는 문제 → 계약을 바꾸지 않고 `JdbcCustomerDao` 생성자로 `Clock`을 받아 명시적으로 넣음
- 직접 판단하거나 고친 부분:
  - C2 Javadoc(중복 이메일은 ConflictException)과 계획 표(ValidationException)가 어긋나 코디네이터에게 물었고, "UNIQUE 입력 중복은 입력칸을 짚는 ValidationException, 참조 중 삭제는 ConflictException" 원칙에 따라 표대로 구현하고 Javadoc 한 줄을 고침
  - 주문 유무 검사 뒤 다른 연결이 주문을 넣는 경우에도 외래키 오류(1451)를 `ConflictException`으로 바꿔 SQL 원문이 사용자에게 가지 않게 함
  - 테스트 커버리지 검토 에이전트 의견을 반영해 규칙 우선순위(VIP·이탈 위험이 신규보다 먼저), VIP의 R·F 경계, 값이 같은 수정, 실패 시 이벤트 미발행, 이메일·주소 길이 상한, 전화번호 형식 경계, LIKE 이스케이프 사례를 추가함
  - 신규 규칙의 "30일 이내"는 30일 전 당일을 포함하는 것으로 정함
  - 가상 데이터에서 NTILE(5) 점수를 임시 쿼리로 계산해 규칙을 적용해 보니 고객 120명이 VIP 36, 이탈 위험 13, 신규 20, 단골 23, 일반 28로 다섯 등급이 모두 나옴. 실제 DB 통합 테스트는 W4 병합 뒤 추가함
## 2026-12-11 21:00 QA 세션 Q2 일부 (#17)
- 프롬프트(요지): Q2 가운데 먼저 할 수 있는 `LedgerChecker`(SQL만으로 장부 불변식 검사)와 그 자체 테스트를 작성하고, 일부러 장부를 깨뜨린 DB에서 위반이 잡히는지 확인하기
- AI가 작성한 부분: `test/market/gate/LedgerChecker.java`, `test/market/gate/LedgerCheckerTest.java`
- 발생한 에러와 해결:
  - 음수 재고를 만들려 해도 `chk_products_nonneg` CHECK 제약이 막음 → 테스트 안에서만 `ALTER CHECK … NOT ENFORCED`로 끄고 검사기가 음수를 잡는지 확인함
  - 로컬에서 여러 세션이 같은 `shop_db_test`를 동시에 지우고 만들어, 다른 세션의 DB 테스트가 "Unknown database"나 "database exists"로 실패함 → PR 코드와 무관한 환경 경합으로 판단하고 DB 테스트를 다시 돌리거나 `MARKET_SKIP_DB_TESTS=1`로 구분해 확인함
- 직접 판단하거나 고친 부분: 계획의 "현재 재고 = 기준 재고 + Σ 입고 확정 − Σ 취소 안 된 주문 수량"을, 상품별 역산 기준 재고(재고 − Σ 입고 확정 + Σ 취소 안 된 주문 수량)가 스냅숏 때와 같은지로 검사하도록 바꿈. 이렇게 하면 스냅숏에 이미 있던 주문·입고를 따로 빼지 않아도 됨. 스냅숏 뒤에 추가된 상품은 기준 재고가 없으므로 장부 검사에서 뺌

## 2026-12-11 기능 워커 W4 1단계 백엔드 (#15)
- 프롬프트(요지): 계획 Task W4의 Step 1~4(테스트 → 실패 확인 → DAO·서비스 구현 → 통과 확인, AppContext 연결). W3가 쓰는 `rfm`, `avgDailySales`, `plannedIncoming`을 먼저 끝내 PR로 올리기
- AI가 작성한 부분: `JdbcAnalyticsDao`, `AnalyticsServiceImpl`, `ForecastServiceImpl`, `CardPriority`, AppContext의 W4 두 줄, 테스트 3개 클래스(26개)와 테스트 도우미 `SalesFixture`, `ProductSearchOnlyDao`
- 발생한 에러와 해결:
  - `CardPriority`의 정적 메서드 이름을 `score`로 지었더니 레코드 접근자 `score()`와 겹쳐 `CardPriority::score` 메서드 참조가 모호하다는 컴파일 오류가 남 → 정적 메서드를 `scores`로 바꿈
  - PMD `CheckResultSet`이 집계 쿼리의 `rs.next()` 반환값을 버린다고 지적함 → 행이 없으면 `SQLException`을 던지는 `requireRow`로 바꿈
  - 처음에 시각을 `Timestamp.valueOf`로 넘겼는데, 접속 URL이 세션 시간대를 `+09:00`으로 고정하므로 JVM 기본 시간대가 UTC인 CI에서는 9시간 밀릴 수 있음 → `LocalDateTime`을 `setObject`/`getObject`로 그대로 주고받음
- 직접 판단하거나 고친 부분:
  - 일평균 판매량은 인터페이스 설명대로 "오늘 이전 14일"(어제까지의 완결된 날)로 계산하고 오늘 판매는 넣지 않음
  - 평균 객단가는 오늘 주문 기준, 품절 임박 수는 `stock < safety_stock`인 상품 수
  - `rfm`의 첫 주문 시각은 180일 기간과 상관없이 고객의 가장 이른 주문(취소 제외)으로 둠. 기간 안 첫 주문으로 두면 오래된 고객이 W3의 "신규"로 잘못 분류될 수 있어서
  - 추천 수량의 올림은 `1/14 × 14`가 1을 살짝 넘는 부동소수 오차로 1이 커지지 않도록 아주 작은 값을 빼고 올림
  - W1의 `JdbcProductDao`가 아직 없어 예측 테스트는 테스트 전용 최소 `ProductDao`를 쓰고, AppContext의 상품 DAO는 W1이 넣을 때까지 자리표시자로 둠
- 독립 검토 결과 반영:
  - DB 검토 에이전트: `NTILE(5)`가 주문 수·금액이 같은 고객도 id 순서에 따라 경계 양쪽으로 나눠, 이력이 같은 두 고객이 다른 등급이 될 수 있음(시드 데이터에서 실제로 확인됨) → NTILE 뒤에 `MAX(…) OVER (PARTITION BY 값)`으로 같은 값끼리 위 구간 점수로 맞춤. 고치기 전 코드에서 실패하는 `rfmTiesGetSameScore` 추가
  - 테스트 분석 에이전트: 계획 표의 숫자로는 평균 객단가를 오늘 기준으로 내든 이틀 치로 내든 같은 20000이 나와 구분되지 않고, `rfmUsesNtile`은 R·F·M 순위가 같아 열을 바꿔 써도 통과함 → 두 경우를 가르는 테스트(`kpiAverageOrderValueUsesTodayOnly`, `rfmScoresColumnsIndependently`)를 추가. 일평균 기간의 0시 경계, 입고 예정 여러 건 합산, 첫 주문에서 취소 제외, 고객 5명 미만일 때 NTILE 상한도 테스트로 고정
