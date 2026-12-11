# 외부 라이브러리와 라이선스

버전을 고정해 사용합니다. 실행용은 `lib/`, 개발용(테스트·린트)은 `lib/dev/`에 있습니다. 개발용은 `scripts/fetch-dev-deps.sh`(윈도우는 `scripts/fetch-dev-deps.ps1`)로 받습니다.

## 실행용 (`lib/`, 제출물 포함)

| 이름 | 버전 | 라이선스 | 용도 |
|---|---|---|---|
| MySQL Connector/J | 9.2.0 | GPLv2 + Universal FOSS Exception | JDBC 드라이버 (과제 제공 파일) |
| FlatLaf | 3.8 | Apache License 2.0 | Swing 룩앤필 |
| FlatLaf Extras | 3.8 | Apache License 2.0 | SVG 아이콘(`FlatSVGIcon`) |
| JSVG | 2.2.0 | MIT | FlatLaf Extras의 SVG 렌더러 |

## 리소스 (`res/`, 제출물 포함)

| 이름 | 버전 | 라이선스 | 용도 |
|---|---|---|---|
| Pretendard | 1.3.9 (Regular, SemiBold, Bold) | SIL Open Font License 1.1 (`res/fonts/Pretendard-LICENSE.txt`) | 앱 글꼴 |

## 개발용 (`lib/dev/`, 제출물 미포함)

| 이름 | 버전 | 라이선스 | 용도 |
|---|---|---|---|
| JUnit Platform Console Standalone (Jupiter 5.14.5) | 1.14.5 | Eclipse Public License 2.0 | 테스트 실행 |
| ArchUnit (+ junit5 api/engine) | 1.5.1 | Apache License 2.0 | 계층 규칙 테스트 |
| SLF4J API | 2.0.19 | MIT | ArchUnit 의존성 |
| google-java-format | 2.0.0 | Apache License 2.0 | 코드 서식 |
| Checkstyle | 14.5.0 | LGPL 2.1 | 코드 규칙 검사 |
| PMD | 7.30.0 | BSD 스타일 | 정적 분석 |
