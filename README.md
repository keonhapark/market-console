# 마켓 콘솔

[![CI](https://github.com/keonhapark/market-console/actions/workflows/ci.yml/badge.svg)](https://github.com/keonhapark/market-console/actions/workflows/ci.yml)

자바프로그래밍 기말고사 대체과제입니다. 기존 콘솔 쇼핑몰 상품 관리 프로그램(`legacy/LAB02_ShoppingMallManagement.java`)의 기능을 유지하면서, Java Swing과 MySQL 8.0으로 대형 온라인 쇼핑몰 관리자 앱으로 확장한 프로젝트입니다.

> 화면 통합과 최종 제출 패키지(Task C5·C6 후반)는 진행 중이며, 이 문서는 현재 확정된 환경·설정·실행·테스트 기준을 정리한 초안입니다.

## 요구 환경

- **JDK 17 이상:** 앱은 `--release 17`로 컴파일하며, 실행과 테스트는 JDK 17 환경에서 검증합니다.
  - 로컬에서 `./check.sh lint`(google-java-format 2.0.0, Checkstyle 14.5.0)를 실행하려면 **JDK 21 이상**이 필요합니다.
- **MySQL 8.0:** 기본 데이터베이스 이름은 `shop_db`이며, 문자셋은 `utf8mb4`입니다.
- **운영체제:** macOS, Linux(Ubuntu), Windows를 지원합니다(빌드 도구 없이 `javac`와 `lib/` jar로 실행합니다).

## 데이터베이스 설정 (`db.properties`)

실제 MySQL 비밀번호는 저장소와 제출물에 포함하지 않습니다. 예시 파일을 복사해 로컬 접속 정보를 입력합니다.

```bash
cp db.properties.example db.properties
```

`db.properties` 예시:

```properties
host=localhost
port=3306
user=root
password=여기에_MySQL_비밀번호를_입력합니다
database=shop_db
```

- `db.properties`는 `.gitignore`에 등록되어 있어 Git과 제출 zip에 포함되지 않습니다.
- 앱 시작 시 스키마가 없으면 자동으로 생성하며, 기존 `products` 테이블이 있는 경우 기존 행을 유지한 채 추가 열과 테이블을 마이그레이션합니다. 주문이 0건이면 가상 데이터(`sql/seed.sql`)를 자동으로 적재합니다.

## 실행 방법

### macOS / Linux

```bash
./run.sh          # Swing GUI 모드 실행
./run.sh console  # 기존 콘솔 메뉴(1~4 + 종료) 실행
```

### Windows

```bat
run.bat           :: Swing GUI 모드 실행
run.bat console   :: 기존 콘솔 메뉴(1~4 + 종료) 실행
```

## 기본 관리자 계정

관리자 계정이 하나도 없을 때 앱이 자동으로 만드는 기본 계정입니다(`src/market/service/impl/AuthServiceImpl.java`).

| 항목 | 초기값 |
|---|---|
| 아이디 | `admin` |
| 초기 비밀번호 | `market1234!` |

- 이 비밀번호는 평가와 최초 실행을 위한 **공개된 초기값**이며 실제 MySQL 비밀번호와는 무관합니다. 실제 사용 시 첫 로그인 이후 비밀번호를 변경하거나 새 관리자 계정을 등록해 사용하시기를 권합니다.
- 로그인 화면의 '계정 만들기'로 새 관리자를 만들 수 있습니다.
- 비밀번호는 `PBKDF2WithHmacSHA256`(600,000회, 16바이트 솔트)으로 해시해 저장하며, 5회 연속 실패 시 30초 동안 로그인을 잠급니다.
- 콘솔 모드(`run.sh console` / `run.bat console`)는 기존 과제 코드와 동일한 조건에서 동작을 확인하기 위해 로그인 없이 실행됩니다.

## 테스트와 정적 분석 실행

### 1. 개발용 의존성 받기 (최초 1회)

테스트와 린트 도구(`lib/dev/`, 제출물 미포함)는 아래 스크립트로 고정 버전 jar를 내려받습니다.

```bash
# macOS / Linux
./scripts/fetch-dev-deps.sh

# Windows (PowerShell)
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/fetch-dev-deps.ps1
```

### 2. 테스트 DB 설정

DB 통합 테스트는 기본적으로 `shop_db_test`를 매번 초기화해 사용합니다.

```bash
cp test.properties.example test.properties
```

- `test.properties`에 로컬 MySQL 접속 정보를 입력하거나, 환경 변수(`MARKET_TEST_DB_URL`, `MARKET_TEST_DB_USER`, `MARKET_TEST_DB_PASSWORD`)로 지정할 수 있습니다.
- 여러 작업이 동시에 테스트할 때는 `export MARKET_TEST_DB_NAME=shop_db_test_<이름>`으로 테스트 DB 이름을 분리할 수 있습니다.
- MySQL이 없는 환경에서 DB 테스트만 제외하려면 `MARKET_SKIP_DB_TESTS=1`을 설정합니다.

### 3. 빌드·린트·테스트 명령

```bash
./check.sh all                  # build → lint → test 전체 실행
./check.sh build                # src, tools, test 컴파일 (--release 17, 경고 0)
./check.sh lint                 # BOM·비밀번호 검사, 서식 검사, Checkstyle, PMD
./check.sh fmt                  # google-java-format 자동 적용
./check.sh test                 # 전체 JUnit 5 및 ArchUnit 테스트 실행
./check.sh test market.db.TxTest # 특정 테스트 클래스만 실행
```

윈도우에서는 같은 하위 명령을 `check.bat`(예: `check.bat all`)으로 실행합니다.

### 4. ERD 재생성

실제 DB의 `information_schema`에서 Mermaid ERD(`docs/erd.mmd`)와 PNG를 다시 생성할 수 있습니다.

```bash
./check.sh build
java -cp "out/tools:out/main:lib/*" market.tools.ErdGenerator docs/erd.mmd
npx -y @mermaid-js/mermaid-cli -i docs/erd.mmd -o docs/report/erd.png -b transparent
```

## CI 구성

GitHub Actions(`.github/workflows/ci.yml`)에서 제출 실행 환경인 Windows(`windows-latest`)의 `build-windows` 잡을 필수 검사로 실행합니다.

- **Windows (`build-windows`):** JDK 17로 빌드·테스트하고 JDK 21로 린트를 실행합니다. MySQL 8.0 설치를 시도하며, 러너 환경에서 설치나 접속이 실패할 경우 `MARKET_SKIP_DB_TESTS=1`로 DB 없는 단위·아키텍처 테스트까지 검증합니다.
- **macOS (로컬):** 개발 환경에서는 `./check.sh all`로 전체 빌드·린트·DB 통합 테스트를 확인합니다.

## 외부 라이브러리와 라이선스

상세 버전, 출처, 가공 내역은 [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)에 정리되어 있습니다.

### 실행용 (`lib/`, `res/` — 제출물 포함)

| 이름 | 버전 | 라이선스 | 용도 |
|---|---|---|---|
| MySQL Connector/J | 9.2.0 | GPLv2 + Universal FOSS Exception | JDBC 드라이버 (과제 제공) |
| FlatLaf / FlatLaf Extras | 3.8 | Apache License 2.0 | Swing 룩앤필 및 SVG 아이콘 |
| JSVG | 2.2.0 | MIT | SVG 렌더링 |
| material-color-utilities (Java) | `e7dd2e6` | Apache License 2.0 | 동적 강조색 팔레트 생성 |
| MarketSans (Pretendard 서브셋) | 1.3.9 | SIL OFL 1.1 | 앱 전용 한글·숫자 글꼴 |
| Lucide Icons (`lucide-static`) | 1.90.0 | ISC | UI 아이콘 SVG |

### 개발용 (`lib/dev/` — 제출물 미포함)

| 이름 | 버전 | 라이선스 | 용도 |
|---|---|---|---|
| JUnit Platform Console Standalone | 1.14.5 | Eclipse Public License 2.0 | 단위·통합 테스트 실행 |
| ArchUnit | 1.5.1 | Apache License 2.0 | 계층 의존성 규칙 검증 |
| SLF4J API | 2.0.19 | MIT | ArchUnit 의존성 |
| google-java-format | 2.0.0 | Apache License 2.0 | 코드 서식 고정 |
| Checkstyle | 14.5.0 | LGPL 2.1 | 이름·import·Javadoc 검사 |
| PMD | 7.30.0 | BSD 스타일 | 정적 분석 |

## 문서

- 설계 문서: [docs/superpowers/specs/2026-12-11-market-console-design.md](docs/superpowers/specs/2026-12-11-market-console-design.md)
- 구현 계획: [docs/superpowers/plans/2026-12-11-market-console.md](docs/superpowers/plans/2026-12-11-market-console.md)
- 결과보고서 초안: [docs/report/report-draft.md](docs/report/report-draft.md)
- ERD: [docs/erd.mmd](docs/erd.mmd) / [docs/report/erd.png](docs/report/erd.png)
- AI 활용 기록: [docs/ai-log.md](docs/ai-log.md) 및 `docs/ai-log/*.md`
- 외부 라이브러리 라이선스: [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)
