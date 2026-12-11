마켓 콘솔 (Market Console)
====================================================================

자바프로그래밍 기말고사 대체과제입니다.
기존 콘솔 쇼핑몰 상품 관리 프로그램(legacy/LAB02_ShoppingMallManagement.java)의
기능을 유지하면서, Java Swing과 MySQL 8.0으로 대형 온라인 쇼핑몰 관리자 앱으로
확장한 프로젝트입니다.

저장소: https://github.com/keonhapark/market-console


1. 요구 환경
--------------------------------------------------------------------
- JDK 17 이상 (--release 17 호환 컴파일 및 테스트)
  * 로컬에서 check.sh lint / check.bat lint 실행 시 JDK 21 이상 필요
- MySQL 8.0 (기본 데이터베이스 이름: shop_db, 문자셋: utf8mb4)
- 운영체제: Windows, macOS, Linux(Ubuntu)


2. 데이터베이스 설정 (db.properties)
--------------------------------------------------------------------
실제 MySQL 비밀번호는 저장소와 제출물에 포함하지 않습니다.
db.properties.example을 복사해 db.properties를 만들고 접속 정보를 입력합니다.

  macOS / Linux: cp db.properties.example db.properties
  Windows:       copy db.properties.example db.properties

db.properties 예시:
  host=localhost
  port=3306
  user=root
  password=여기에_MySQL_비밀번호를_입력합니다
  database=shop_db

앱 시작 시 스키마가 없으면 자동으로 생성하며, 기존 products 테이블이 있으면
기존 행을 유지한 채 추가 열과 테이블을 마이그레이션합니다.
주문이 0건이면 가상 데이터(sql/seed.sql)를 자동으로 적재합니다.


3. 실행 방법
--------------------------------------------------------------------
[Windows]
  run.bat           Swing GUI 모드 실행
  run.bat console   기존 콘솔 메뉴(1~4 + 종료) 실행

[macOS / Linux]
  ./run.sh          Swing GUI 모드 실행
  ./run.sh console  기존 콘솔 메뉴(1~4 + 종료) 실행


4. 기본 관리자 계정
--------------------------------------------------------------------
관리자 계정이 하나도 없을 때 앱이 자동으로 생성하는 기본 계정입니다.

  아이디:        admin
  초기 비밀번호: market1234!

* 이 비밀번호는 평가와 최초 실행을 위한 공개된 초기값이며 실제 MySQL 비밀번호와는
  무관합니다. 실제 사용 시 첫 로그인 후 비밀번호를 변경하시기를 권합니다.
* 비밀번호는 PBKDF2WithHmacSHA256(600,000회, 16바이트 솔트)으로 해시해 저장하며,
  5회 연속 실패 시 30초 동안 로그인을 잠급니다.
* 콘솔 모드는 기존 과제 코드와 같은 조건으로 동작을 확인하기 위해 로그인 없이
  실행됩니다.


5. 테스트와 정적 분석 실행
--------------------------------------------------------------------
(1) 개발용 의존성 받기 (최초 1회, 제출물 미포함)
  macOS / Linux: ./scripts/fetch-dev-deps.sh
  Windows:       powershell -NoProfile -ExecutionPolicy Bypass -File scripts/fetch-dev-deps.ps1

(2) 테스트 DB 설정
  test.properties.example을 복사해 test.properties를 만들거나
  환경 변수(MARKET_TEST_DB_URL, MARKET_TEST_DB_USER, MARKET_TEST_DB_PASSWORD)를
  지정합니다. MySQL이 없는 환경에서 DB 테스트를 제외하려면 MARKET_SKIP_DB_TESTS=1을
  설정합니다.

(3) 빌드·린트·테스트
  ./check.sh all      (Windows: check.bat all)   빌드 -> 린트 -> 테스트 전체
  ./check.sh build    (Windows: check.bat build) 컴파일 (--release 17, 경고 0)
  ./check.sh lint     (Windows: check.bat lint)  BOM/비밀번호, 서식, Checkstyle, PMD
  ./check.sh test     (Windows: check.bat test)  JUnit 5 + ArchUnit 테스트


6. 제출물 구성
--------------------------------------------------------------------
  src/                     애플리케이션 Java 소스
  res/                     클래스패스 리소스 (schema.sql, seed.sql, 글꼴, 아이콘, 테마)
  lib/                     실행용 외부 jar (MySQL Connector/J, FlatLaf 등)
  sql/                     제출용 SQL (schema.sql, seed.sql)
  test/                    JUnit 5 및 ArchUnit 테스트 소스
  tools/                   시드·ERD 생성 보조 도구
  config/                  Checkstyle·PMD 규칙 파일
  legacy/                  제공된 원본 콘솔 코드 (비교용)
  screenshots/             기능별 실행 화면 캡처
  report/                  결과보고서 (report.docx, report.pdf)
  docs/                    설계문서.md(요구사항 분석·설계 결정), 구현계획.md(작업 분해·검증 기준)
  scripts/                 빌드·검사·패키징 보조 스크립트
  run.sh, run.bat          실행 스크립트
  check.sh, check.bat      빌드·린트·테스트 스크립트
  db.properties.example    DB 접속 설정 예시
  README.txt               이 안내 문서


7. 외부 라이브러리와 라이선스
--------------------------------------------------------------------
[실행용 - 제출물 포함]
- MySQL Connector/J 9.2.0           GPLv2 + Universal FOSS Exception
- FlatLaf / FlatLaf Extras 3.8      Apache License 2.0
- JSVG 2.2.0                        MIT
- material-color-utilities (Java)   Apache License 2.0
- MarketSans (Pretendard 1.3.9 서브셋) SIL Open Font License 1.1
- Lucide Icons 1.90.0               ISC

[개발용 - 제출물 미포함, fetch-dev-deps로 내려받음]
- JUnit Platform Console 1.14.5     Eclipse Public License 2.0
- ArchUnit 1.5.1                    Apache License 2.0
- SLF4J API 2.0.19                  MIT
- google-java-format 2.0.0          Apache License 2.0
- Checkstyle 14.5.0                 LGPL 2.1
- PMD 7.30.0                        BSD 스타일
