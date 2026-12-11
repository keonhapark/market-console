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

## 리퀴드 글래스 (`market.ui.glass`)

상단바, 명령 팔레트, 토스트, 모달, 일괄 작업 바에만 씁니다. 본문 카드에는 쓰지 않습니다.

| API | 설명 | 예시 |
|---|---|---|
| `interface Backdrop { void paintBackdrop(Graphics2D g, Rectangle area); }` | 유리 아래 내용을 그리는 쪽입니다. `g`는 배경 좌표로 맞춰져 있고 `area`로 잘려 있습니다. 유리 층은 그리지 않습니다 | 콘텐츠 컴포넌트가 직접 구현합니다: `class Content extends JPanel implements Backdrop { public void paintBackdrop(Graphics2D g, Rectangle a) { paint(g); } }` |
| `new GlassSurface(Backdrop b, GlassStyle s, int radius)` | 자식을 올릴 수 있는 유리 `JPanel`입니다. 둘레 16px 그림자 여백이 `getInsets()`에 들어 있습니다 | `GlassSurface bar = new GlassSurface(content, GlassStyle.BAR, 16);` |
| `GlassSurface.setDirty()` | 배경이 바뀌었을 때(스크롤, 데이터 갱신) 부릅니다. 크기·위치·테마 변경은 스스로 처리합니다 | `viewport.addChangeListener(e -> bar.setDirty());` |
| `GlassSurface.setShadow(boolean)`, `setStyle(GlassStyle)` | 그림자 끄기, 스타일 변경 | |
| `GlassSurface.setReduceEffects(boolean)` | "유리 효과 줄이기"(전역). 켜면 모든 유리가 블러만 합니다 | `GlassSurface.setReduceEffects(prefs.reduceGlass());` |
| `GlassStyle(blurRadius, refraction, chroma, tint, reduced)` | 상수 `BAR`, `PANEL`, `PILL`, `REDUCED`. `tint`가 null이면 테마 기본 틴트입니다 | |
| `GlassRenderer.render(Backdrop, Rectangle area, Shape shape, double scale, GlassStyle)` | 유리 이미지 한 장(틴트 전)을 돌려줍니다. 보통은 `GlassSurface`만 쓰면 됩니다 | |

`Backdrop`이 `Component`이면 `GlassSurface`가 자기 위치를 그 컴포넌트 좌표로 바꿔 넘깁니다. 람다처럼 컴포넌트가 아니면 유리 부모의 좌표를 그대로 넘기므로, 유리 부모와 배경의 좌표가 다르면 위치가 어긋납니다. 그래서 배경은 `Backdrop`을 구현한 콘텐츠 컴포넌트로 넘기는 것을 권합니다.

배치는 유리를 콘텐츠의 자식이 아니라 형제로 둡니다. 예를 들어 `JLayeredPane`에 콘텐츠를 `DEFAULT_LAYER`, 유리를 `PALETTE_LAYER`에 올립니다(D5 셸이 이렇게 합니다). 유리가 콘텐츠 안에 있어도 배경을 캡처하는 동안에는 유리 자신(자식 포함)을 건너뛰므로 무한 재귀는 나지 않지만, 콘텐츠를 다시 그릴 때마다 유리도 다시 칠해져 불필요한 그리기가 늘어납니다.

유리 아래 내용이 제자리에서 바뀌면(지표 카운트업, 행 호버) 크기·위치 변화가 없으므로 유리는 스스로 알 수 없습니다. 이때는 바뀐 쪽에서 `glass.setDirty()`를 부르거나, 콘텐츠의 `repaint` 경로에서 유리를 dirty로 표시합니다.
