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

## 스프링 모션 (`market.ui.motion`)

| API | 설명 | 예시 |
|---|---|---|
| `Animator.animate(from, to, SpringSpec, DoubleConsumer onFrame, Runnable onDone) -> Animation` | from에서 to까지 스프링으로 움직입니다. 콜백은 EDT에서 불립니다. 공용 타이머 하나(약 60Hz)가 움직이는 애니메이션 전체를 한 틱에 돌립니다. from·to가 NaN이나 무한대면 `IllegalArgumentException`입니다 | `Animator.animate(0, 1, SpringSpec.SNAPPY, v -> { p = v; repaint(); }, null);` |
| `SpringSpec.GENTLE`, `SNAPPY`, `BOUNCY` | 부드러움(카운트업), 빠름(토글·전환), 튕김(토스트) | |
| `Animation.retarget(double)` | 움직이는 중이면 지금 위치와 속도를 이어받아 새 목표로 방향을 틉니다(연타, 연속 갱신). 이미 멈췄으면 지금 값에서 다시 움직입니다 | `if (a.isRunning()) a.retarget(i); else a = Animator.animate(...);` |
| `Animation.value()`, `isRunning()`, `cancel()` | 지금 값, 움직이는 중인지, 멈추기. 취소하면 그 뒤 onFrame·onDone이 불리지 않습니다(마지막 프레임 안에서 취소해도 onDone 없음) | |
| `Animator.reducedMotion(boolean)` | 모션 줄이기. 켜면 움직임 없이 끝 값으로 바로 갑니다 | |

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

## 공용 컴포넌트 (`market.ui.components`)

모든 컴포넌트는 색을 그릴 때마다 `Theme.tokens()`에서 읽으므로 테마가 바뀌어도 따로 처리할 일이 없습니다. 화면에서 DB를 부를 때는 반드시 `Ui.async`를 씁니다.

![라이트](snapshots/d4-components-light.png)
![다크](snapshots/d4-components-dark.png)

### EDT와 알림

| API | 설명 | 예시 |
|---|---|---|
| `Ui.async(Supplier<T> work, Consumer<T> onSuccess)` | 백그라운드에서 실행하고 결과를 EDT로 넘깁니다. 실패하면 `AppException`은 그 메시지로, 그 밖의 예외는 "알 수 없는 오류가 발생했습니다"로 오류 토스트를 띄웁니다 | `Ui.async(() -> dao.find(q), table::setRows);` |
| `Ui.async(work, onSuccess, Consumer<Throwable> onFailure)` | 위와 같고, 실패하면 토스트를 띄운 뒤 `onFailure`도 EDT에서 부릅니다. 불러오는 중 표시를 끄는 등 정리가 필요할 때 씁니다 | `Ui.async(load, rows -> {...}, e -> table.setLoading(false));` |
| `Ui.onEdt(Runnable)` | EDT에서 실행합니다. 이미 EDT이면 바로 실행합니다 | |
| `Ui.messageFor(Throwable)` | 예외를 사용자에게 보여 줄 문구로 바꿉니다 | |
| `Toast.success/error/info(Component anchor, String msg)` | 아래 가운데에 유리 알림을 띄웁니다. 스프링으로 올라오고 3초 뒤 사라지며 여러 개면 위로 쌓입니다. anchor가 null이면 보이는 기본 호스트(`Toast.setHost`), 보이는 창 순서로 찾습니다 | `Toast.success(this, "상품을 저장했습니다");` |
| `Toast.setHost(JLayeredPane)`, `Toast.showing(JLayeredPane)` | 셸이 기본 호스트를 정합니다. `showing`은 테스트용 개수입니다 | |

### 입력과 대화상자

| API | 설명 | 예시 |
|---|---|---|
| `FormField(String name, String label, JComponent input)` | 이름표·입력·오류 문구 한 줄입니다. `name`은 `ValidationException.field()`와 같게 씁니다. `setError(String)`, `clearError()`, `error()` | `new FormField("price", "가격", priceField)` |
| `MoneyField(String field)` | 금액 칸입니다. `value() -> BigDecimal`은 `Inputs.parseMoney`로 검증하고, `setValue(BigDecimal)`은 쉼표 형식으로 넣습니다(소수는 있을 때만 `12,000.5`) | |
| `QuantityField(String field)` | 수량 칸입니다. `value() -> int`는 `Inputs.parseQuantity`로 검증합니다 | |
| `SearchField(String placeholder)` | 돋보기·지우기 버튼이 있는 검색칸입니다. `onSearch(Consumer<String>)`는 입력이 200ms 멈춘 뒤 앞뒤 공백을 뺀 검색어로 한 번 불립니다 | `search.onSearch(q -> reload());` |
| `FormDialog<R>(String title, String saveLabel, Function<FormDialog<R>, R> onSubmit)` | `add(FormField)`로 줄을 넣고 `showDialog(parent) -> Optional<R>`로 띄웁니다. 저장을 누르면 `onSubmit`을 백그라운드에서 실행합니다. `ValidationException`이면 같은 이름의 줄 아래에, 그 밖의 예외는 폼 위쪽에 문구를 표시하고 열어 둡니다 | 아래 예시 |
| `ConfirmDialog.confirm(parent, title, message, confirmLabel, danger) -> boolean` | 예/아니오를 묻습니다. `danger`면 확인 버튼이 위험색이고 처음 초점이 취소에 있습니다. Esc는 취소입니다 | `if (ConfirmDialog.confirm(this, "상품 삭제", "되돌릴 수 없습니다", "삭제", true))` |

```java
MoneyField price = new MoneyField("price");
FormDialog<Product> d = new FormDialog<>("상품 추가", "저장",
    f -> service.create(new ProductDraft(name.getText(), price.value(), ...)));
d.add(new FormField("name", "이름", name));
d.add(new FormField("price", "가격", price));
d.showDialog(this).ifPresent(p -> { Toast.success(this, "상품을 추가했습니다"); reload(); });
```

- `onSubmit`은 백그라운드 스레드에서 불리므로 텍스트 칸(`getText()`, `MoneyField.value()` 등)만 읽습니다. 콤보 상자나 체크 상자 값이 필요하면 띄우기 전에 담아 둡니다. 저장하는 동안 입력 칸과 버튼이 잠기고, Esc·창 닫기도 무시합니다.
- 결과가 없는 폼(`FormDialog<Void>`)은 `showDialog`가 언제나 빈 값이므로 `wasSaved()`로 저장 여부를 봅니다.
- `FormDialog`와 `ConfirmDialog`는 화면이 없는 환경(CI)에서는 띄우지 않고 빈 값/false를 돌려줍니다. 검증 흐름은 `FormDialog.submit()`으로 시험할 수 있습니다.

### 표

| API | 설명 |
|---|---|
| `record Column<T>(header, value, widthPct, Align align, ProductSort sortKeyOrNull, Function<T, JComponent> rendererOrNull)` | 열 정의입니다. 줄임 생성: `Column.text(...)`, `Column.number(...)`, `.sortable(key)`, `.rendered(fn)` |
| `DataTable<T>(List<Column<T>> cols)` | `setRows`, `rows()`, `selected()`, `setEmptyState(EmptyState)`, `setLoading(boolean)`, `table()`. 창이 좁아 열 최소 폭(머리글이 잘리지 않는 폭)의 합보다 작아지면 가로로 스크롤됩니다 |
| `setRowKey(Function<T, ?> key)` | 새로 고칠 때 같은 행을 알아보는 키입니다(보통 `Product::id`). `setRows`는 새 목록에도 있는 행의 선택을 유지하므로, 이벤트로 새로 고쳐도 선택과 일괄 작업 바가 남습니다. 정하지 않으면 행 객체의 `equals`를 쓰므로, 레코드 행은 재고처럼 값 하나만 바뀌어도 선택이 풀립니다. 표를 쓰는 화면은 모두 `setRowKey(X::id)`를 정합니다 |
| `onSortRequested(BiConsumer<Object, Boolean>)` | 정렬 키가 있는 머리글을 누르면 (키, 오름차순 여부)로 불립니다. 같은 머리글을 다시 누르면 방향이 바뀝니다. 정렬은 서버가 하고 화면이 `setRows`를 다시 부릅니다 |
| `onRowActivated(Consumer<T>)` | 행을 두 번 누르거나 Enter를 누르면 불립니다 |
| 렌더러 칸의 툴팁 | 렌더러가 만든 컴포넌트(배지, `RunwayBar`)의 툴팁이 표 칸에서도 그대로 보입니다 |
| `addBulkAction(String label, Consumer<List<T>>)` | 행을 고르면 아래쪽에 유리 일괄 작업 바가 올라오고 이 버튼이 들어갑니다 |

렌더러가 없는 칸은 값 타입대로 표시합니다. `BigDecimal`은 반올림하지 않고 DB 값 그대로 `₩12,000`, `₩12,000.5`(음수는 `-₩1,500`), 정수는 `1,234`, 실수는 `1,234.5`, `LocalDateTime`은 `2026-12-11 14:05`, null은 `—`입니다. 숫자 열(`Align.RIGHT`)은 고정폭 숫자 글꼴을 씁니다.

```java
DataTable<Product> table = new DataTable<>(List.of(
    Column.<Product>number("ID", Product::id, 8),
    Column.<Product>text("이름", Product::name, 34).sortable(ProductSort.NAME),
    Column.<Product>number("가격", Product::price, 16).sortable(ProductSort.PRICE),
    new Column<Product>("상태", p -> null, 14, Align.CENTER, null, p -> stockBadge(p))));
table.onSortRequested((key, asc) -> reload((ProductSort) key, asc));
table.setEmptyState(new EmptyState("package", "상품이 없습니다", "새 상품을 추가해 보세요"));
```

### 표시

| API | 설명 |
|---|---|
| `Card()`, `Card(String title)` | 흰 바탕(다크는 표면색), 1px 테두리, 큰 반경의 본문 카드입니다. `BorderLayout`이고 제목은 NORTH에 들어갑니다. 유리를 쓰지 않습니다 |
| `KpiCard(String label)` | `setValue(String formatted, String delta, Tone tone)`. 형식 문자열에서 숫자 부분을 찾아 이전 값에서 스프링으로 올라가거나 내려가며, 숫자는 고정폭 숫자 글꼴로 그립니다. 쉼표는 원래 글자에 있을 때만 넣고(`2026년`은 그대로), 숫자가 없으면(`—`) 그대로 보여 줍니다 |
| `Button(String text, ButtonKind kind)`, `Button(text, iconName, kind)` | `PRIMARY`(화면당 하나), `SECONDARY`, `GHOST`, `DANGER` |
| `Badge(String text, Tone tone)` | `set(text, tone)`. `enum Tone { NEUTRAL, ACCENT, SUCCESS, WARNING, DANGER }`, `tone.fg(tokens)`, `tone.bg(tokens)`. `fg`는 어떤 seed 색에서도 `bg` 위에서 4.5:1 이상이 되도록 필요하면 조금 어둡게(다크는 밝게) 맞춥니다 |
| `EmptyState(String iconName, String title, String description)` | `withAction(label, Runnable)`으로 버튼을 더합니다 |
| `SegmentedControl(String... options)` | `selectedIndex()`, `setSelectedIndex(int)`, `onChange(IntConsumer)`. 선택 표시가 스프링으로 미끄러지고 좌우 화살표로도 고릅니다 |

### 차트 (`market.ui.components.charts`)

외부 라이브러리 없이 `Graphics2D`로 그립니다. 모두 마우스를 올리면 툴팁을 보여 주고, 빈 데이터·0·NaN에서도 예외 없이 그립니다. 목록 길이가 다르면 `IllegalArgumentException`입니다.

| API | 설명 |
|---|---|
| `LineChart.setSeries(List<LocalDate> x, List<Double> y, List<Double> compareOrNull)` | 영역을 채운 선 그래프입니다. 비교 계열은 점선입니다. 세로축은 `1.2만`, `340만`, `1.2억` 식으로 줄여 씁니다 |
| `BarChart.setBars(List<String> labels, List<Double> values, int highlightIndex)` | 강조한 막대만 포인트 색이고 나머지는 옅게 그립니다. -1이면 강조 없음입니다 |
| `DonutChart.setSlices(List<String> labels, List<Double> values)` | 가운데에 합계를 씁니다. 범례 색은 `DonutChart.colorAt(i)`로 맞춥니다 |
| `RunwayBar.set(double daysLeft, double maxDays, Risk risk)` | 남은 재고 일수 막대입니다. 위험도에 따라 위험·주의·포인트 색, 판매 없음은 빗금입니다. 표 칸 렌더러로 쓰므로 애니메이션이 없습니다 |
