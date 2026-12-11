# UI 공용 API

디자인 세션이 만든 공용 계층(`market.ui.theme`, `motion`, `glass`, `components`, `shell`)의 시그니처와 쓰임새입니다. 병합할 때마다 갱신합니다. 화면 배치는 시안 캔버스(https://claude.ai/artifact/5NRabzQF6m9caFANQq4zwE)를 기준으로 합니다.

## 테마 (`market.ui.theme`)

| API | 설명 | 예시 |
|---|---|---|
| `Theme.install(ThemeMode mode, Color seed)` | FlatLaf 설정, 토큰 계산, 열린 창 갱신(색 전환 애니메이션), 리스너 호출. EDT에서 호출합니다 | `Theme.install(ThemeMode.SYSTEM, Theme.DEFAULT_SEED);` |
| `Theme.tokens() -> Tokens` | 현재 색·반경·간격 | `g.setColor(Theme.tokens().surface());` |
| `Theme.addListener(Runnable) -> Runnable` | 테마가 바뀌면 호출됩니다. 돌려받은 Runnable을 실행하면 해제됩니다 | `Runnable off = Theme.addListener(this::repaint);` |
| `Theme.mode()`, `Theme.isDark()` | 현재 모드, 실제 다크 여부 | `if (Theme.isDark()) { … }` |
| `Theme.DEFAULT_SEED` | 기본 포인트 색 `#3D6FC4`(부드러운 파랑). 라이트 강조색은 `#3D6FC4`, 다크 강조색은 같은 팔레트의 톤 65인 `#6E9DF5`입니다 | |
| `ThemeMode { LIGHT, DARK, SYSTEM }` | 시안 A, 시안 B, 운영체제 설정 | |
| `Tokens` | `bg, surface, surfaceAlt, border, text, textMuted, accent, onAccent, accentSoft, success, warning, danger, successSoft, warningSoft, dangerSoft, radiusSm(8), radiusMd(10), radiusLg(14), space1(4) … space8(40)` | `new EmptyBorder(t.space4(), t.space5(), t.space4(), t.space5())` |
| `DynamicPalette.from(Color seed, boolean dark) -> Tokens` | seed에서 토큰 전체를 만듭니다. 강조색은 material-color-utilities `SchemeFidelity`, 나머지는 시안 값입니다 | |
| `ColorMath.contrast(a, b)`, `deltaE(a, b)`, `hex(c)` | WCAG 대비, CIE76 ΔE, `#RRGGBB` | |
| `Fonts.regular(float)`, `semibold(float)`, `bold(float)` | MarketSans(Pretendard 서브셋). 한글 2,350자와 기본 기호만 있습니다 | `label.setFont(Fonts.semibold(16));` |
| `Fonts.numeric(float)` | 숫자 폭이 일정한 세미볼드(한글 없음). 금액·수량에 씁니다 | `kpi.setFont(Fonts.numeric(28));` |
| `Icons.get(String name, int size) -> Icon` | Lucide 아이콘, 현재 본문 글자색 | `Icons.get("package", 18)` |
| `Icons.get(String name, int size, Color c) -> Icon` | 지정 색 | `Icons.get("zap", 16, t.accent())` |

아이콘 이름은 Lucide 원래 이름이고, `res/icons/`에 있는 것만 쓸 수 있습니다(없으면 `IllegalArgumentException`). 지금 있는 아이콘: `arrow-down, arrow-up, arrow-up-down, calendar, chart-column, check, chevron-down, chevron-left, chevron-right, chevron-up, circle-check, circle-x, command, crown, download, ellipsis, eye, eye-off, funnel, history, inbox, info, layout-dashboard, lock, log-out, minus, monitor, moon, package, package-search, palette, panel-left-close, panel-left-open, pause, pencil, play, plus, radio, receipt, refresh-cw, search, settings, shopping-cart, sun, tags, trash-2, trending-up, triangle-alert, truck, user, users, x, zap`. 새 아이콘이 필요하면 디자인 세션에 요청합니다.

서브셋 밖 글자(2,350자에 없는 한글 이름, €, 한자 등)는 시스템 글꼴이 대신 그립니다(FlatLaf 합성 글꼴, 윈도우·리눅스). 맥 JDK는 이 방식을 지원하지 않아 개발 기기에서는 네모로 보일 수 있습니다. 화면 고정 문구에 쓸 기호가 서브셋에 없으면 `scripts/subset-fonts.py`의 `SYMBOLS`에 더하고 다시 실행합니다.
