# 외부 라이브러리와 라이선스

버전을 고정해 사용합니다. 실행용은 `lib/`, 개발용(테스트·린트)은 `lib/dev/`에 있습니다. 개발용은 `scripts/fetch-dev-deps.sh`(윈도우는 `scripts/fetch-dev-deps.ps1`)로 받습니다.

## 실행용 (`lib/`, 제출물 포함)

| 이름 | 버전 | 라이선스 | 용도 |
|---|---|---|---|
| MySQL Connector/J | 9.2.0 | GPLv2 + Universal FOSS Exception | JDBC 드라이버 (과제 제공 파일) |
| FlatLaf | 3.8 | Apache License 2.0 | Swing 룩앤필 |
| FlatLaf Extras | 3.8 | Apache License 2.0 | SVG 아이콘(`FlatSVGIcon`) |
| JSVG | 2.2.0 | MIT | FlatLaf Extras의 SVG 렌더러 |
| material-color-utilities (Java) | 커밋 `e7dd2e6` (2026-12-10) | Apache License 2.0 (jar 안 `META-INF/LICENSE`) | 포인트 색에서 강조색 계산 (`SchemeFidelity`) |

## 리소스 (`res/`, 제출물 포함)

| 이름 | 버전 | 라이선스 | 용도 |
|---|---|---|---|
| MarketSans (Pretendard 1.3.9 서브셋) | 1.3.9 (Regular, SemiBold, Bold, 숫자 전용 SemiBold) | SIL Open Font License 1.1 (`res/fonts/Pretendard-LICENSE.txt`) | 앱 글꼴 |
| Lucide 아이콘 (`lucide-static`) | 1.90.0 | ISC (`res/icons/LICENSE.txt`) | 메뉴·버튼 아이콘 SVG |

## 개발용 (`lib/dev/`, 제출물 미포함)

| 이름 | 버전 | 라이선스 | 용도 |
|---|---|---|---|
| JUnit Platform Console Standalone (Jupiter 5.14.5) | 1.14.5 | Eclipse Public License 2.0 | 테스트 실행 |
| ArchUnit (+ junit5 api/engine) | 1.5.1 | Apache License 2.0 | 계층 규칙 테스트 |
| SLF4J API | 2.0.19 | MIT | ArchUnit 의존성 |
| google-java-format | 2.0.0 | Apache License 2.0 | 코드 서식 |
| Checkstyle | 14.5.0 | LGPL 2.1 | 코드 규칙 검사 |
| PMD | 7.30.0 | BSD 스타일 | 정적 분석 |

## 직접 가공한 항목

### MarketSans (Pretendard 서브셋)

- 원본: [Pretendard](https://github.com/orioncactus/pretendard) 1.3.9 릴리스 `Pretendard-1.3.9.zip`의 `public/static/Pretendard-{Regular,SemiBold,Bold}.otf` (zip SHA-256 `04be351a74d6bf7d60c480a3087e51d185485d35a52023142af1df19eb8c428a`)
- 가공: `scripts/subset-fonts.py`(fontTools, opentype-feature-freezer)로 KS X 1001 완성형 한글 2,350자, 한글 호환 자모, 기본 라틴과 라틴-1 보충, 전각 ASCII, 앱에서 쓰는 기호(₩ · … ← → 등)만 남겼습니다. 원본 각 약 1.5MB가 각 약 345KB로 줄었습니다.
- 숫자 전용 `MarketSansNum-SemiBold.otf`는 SemiBold에서 tnum(고정폭 숫자) 기능을 기본 글리프로 고정하고 라틴·기호만 남긴 것입니다. Swing은 OpenType 기능을 켤 수 없어서 이렇게 만들었습니다.
- 이름: SIL OFL 1.1은 수정본에 예약 글꼴 이름(Pretendard)을 쓰지 못하게 하므로 글꼴 이름을 MarketSans로 바꾸었습니다. 저작권 표기와 라이선스 항목은 그대로 두었습니다.
- 다시 만드는 방법: 저장소 밖에 가상 환경을 만들고 `pip install fonttools opentype-feature-freezer` 후 `python scripts/subset-fonts.py`를 실행합니다. fontTools는 저장소에 넣지 않습니다.

### material-color-utilities jar

- 원본: [material-foundation/material-color-utilities](https://github.com/material-foundation/material-color-utilities) 커밋 `e7dd2e6b54aa20d9a820aa11598a020e04ff9aa1`의 `java/` 폴더
- 공식 Maven 배포본이 없어서 `scripts/build-mcu-jar.sh`로 직접 빌드합니다. 바꾼 것은 androidx·errorprone 어노테이션 제거뿐이고(동작에 영향 없음), 쓰지 않는 `quantize`, `score` 패키지는 뺐습니다. 소스로 넣지 않고 jar로 넣어서 서식 검사, Checkstyle, PMD 대상에서 자연스럽게 빠집니다.

### Lucide 아이콘

- 원본: npm `lucide-static` 1.90.0의 `icons/*.svg`를 고치지 않고 `res/icons/`에 복사했습니다. 파일마다 라이선스 주석이 남아 있습니다.
