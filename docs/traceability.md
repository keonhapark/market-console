# 요구사항 추적표 및 테스트 결과표

이 문서는 마켓 콘솔의 기존 기능, 과제 추가 기능(A01~A15), 창의 기능(C1~C4)이 실제 구현 클래스, 자동화 테스트, 실행 화면 캡처와 어떻게 연결되는지 정리한 추적표입니다.

## 1. 요구사항 추적표

### 1.1 기존 기능 유지

| 항목 | 요구 내용 | 구현 클래스 | 검증 테스트 (실제 `test/` 기준) | 화면 캡처 |
|---|---|---|---|---|
| 기존 초기화 | `shop_db` 및 `products` 생성·마이그레이션 | `Main`, `GuiLauncher`, `SchemaInitializer`, `sql/schema.sql` | `SchemaInitializerTest` (12), `MainFlowTest` (`bootstrapsFreshDb`, `bootstrapTwiceKeepsData`) | 해당 없음 (앱 시작 자동 실행) |
| 기존 콘솔 메뉴 | 상품 등록·수정·삭제·이름 검색·종료 | `ConsoleApp`, `ConsoleLauncher`, `ProductServiceImpl` | `ConsoleAppTest` (11: `legacyFlow`, `invalidNumberReprompts`, `updateMissingIdSaysNotFound`, `updateChangesPriceAndStock`, `deleteFlowAndMissingDelete`, `deleteReferencedShowsReason`, `databaseDownShowsMessageAndContinues`) | 캡처 없음 |

### 1.2 과제 추가 기능 (A01~A15)

| 코드 | 기능명 | 구현 클래스 | 검증 테스트 (실제 `test/` 기준) | 화면 캡처 |
|---|---|---|---|---|
| A01 | 전체 상품 조회 | `JdbcProductDao`, `ProductServiceImpl`, `ProductsPage` | `ProductServiceTest` (35), `ProductsPageTest` (8) | `A01_상품관리_light.png`, `A01_상품관리_dark.png` |
| A02 | 가격순 정렬 | `JdbcProductDao`, `ProductSort`, `ProductServiceImpl`, `ProductsPage` | `ProductServiceTest` (`sortByPriceDesc`, `sortByNameStockAndPriceAsc`, `sortTiesBreakById`), `DataTableTest` (`sortHeaderCallsBack`) | `A01_상품관리_light.png` |
| A03 | 가격 범위 검색 | `JdbcProductDao`, `ProductServiceImpl`, `ProductsPage` | `ProductServiceTest` (`priceRange`, `priceRangeInverted`, `searchWithOnlyMinOrMaxPrice`, `searchRejectsNegativeFilters`), `ProductsPageTest` | `A01_상품관리_light.png` |
| A04 | 재고 부족 조회 | `JdbcProductDao`, `ProductServiceImpl`, `ProductsPage` | `ProductServiceTest` (`lowStockByThreshold`, `belowSafetyStock`, `combinedFiltersBindInOrder`), `ProductsPageTest` | `A01_상품관리_light.png` |
| A05 | 상품 통계 | `JdbcProductDao`, `StatsServiceImpl`, `StatsPage` | `StatsServiceTest` (5) | `A05_상품통계_light.png`, `A05_상품통계_dark.png` |
| A06 | 상품 상세정보 수정 | `JdbcProductDao`, `ProductServiceImpl`, `ProductForm`, `ProductsPage` | `ProductServiceTest` (`updateDetailsChangesNameAndDescription`, `updateDetailsRejectsBlankName`, `updateMissingId`), `ProductsPageTest` | `A01_상품관리_light.png` |
| A07 | 상품 분류 관리 | `JdbcCategoryDao`, `CategoryServiceImpl`, `CategoriesPage` | `CategoryServiceTest` (9) | `A07_상품분류_light.png`, `A07_상품분류_dark.png` |
| A08 | 상품 판매 관리 | `JdbcOrderDao`, `JdbcProductDao`, `OrderServiceImpl`, `NewOrderDialog`, `OrdersPage` | `OrderServiceTest` (23), `LedgerCheckerTest` (11), `W2PagesTest` (1) | `A12_주문관리_light.png` |
| A09 | 상품 입고 관리 | `JdbcStockInDao`, `StockInServiceImpl`, `StockInsPage` | `StockInServiceTest` (14), `W2PagesTest` | `A09_입고관리_light.png` |
| A10 | 판매 이력 관리 | `JdbcSalesDao`, `SalesServiceImpl`, `SalesHistoryPage` | `SalesServiceTest` (7), `W2PagesTest` | `A10_판매이력_light.png` |
| A11 | 고객 관리 | `JdbcCustomerDao`, `CustomerServiceImpl`, `CustomersPage` | `CustomerServiceTest` (24), `CustomersPageTest` (6) | `A11_고객관리_light.png`, `A11_고객관리_dark.png` |
| A12 | 주문 관리 | `JdbcOrderDao`, `OrderServiceImpl`, `OrdersPage`, `OrderDetailPanel`, `NewOrderDialog` | `OrderServiceTest` (23), `AppContextOrdersTest` (1), `W2PagesTest` (1) | `A12_주문관리_light.png`, `A12_주문관리_dark.png` |
| A13 | CSV 파일 저장 | `CsvExporter`, `CsvColumn`, `ProductCsv` | `CsvExporterTest` (3) | `A01_상품관리_light.png` |
| A14 | 관리자 로그인 | `JdbcAdminDao`, `AuthServiceImpl`, `PasswordHasher`, `LoginDialog`, `LoginPanel`, `SettingsPage` | `AuthServiceTest` (33), `PasswordHasherTest` (8), `JdbcAdminDaoTest` (4), `LoginPanelTest` (6), `AppContextAuthTest` (1) | `A14_관리자로그인_light.png`, `A14_관리자로그인_dark.png` |
| A15 | Swing GUI 전환 | `GuiLauncher`, `ui/{theme,motion,glass,components,shell,pages}/*` | `ThemeTest` (7), `ContrastTest` (1), `SpringTest` (4), `AnimatorTest` (5), `GlassRendererTest` (6), `GlassSurfaceTest` (1), `ChartsTest` (6), `DataTableTest` (6), `FormDialogTest` (3), `RouterTest` (4), `SettingsPageTest` (6), `UiSettingsTest` (3) 등 | `A15_대시보드_light.png`, `A15_대시보드_dark.png`, `A15_앱셸_light.png`, `A15_앱셸_dark.png`, `A15_사이드바접힘_light.png`, `A15_공용컴포넌트_light.png`, `A15_리퀴드글래스_light.png`, `A15_설정_light.png`, `A15_설정_dark.png` |

### 1.3 창의 기능 (C1~C4)

| 코드 | 기능명 | 구현 클래스 | 검증 테스트 (실제 `test/` 기준) | 화면 캡처 |
|---|---|---|---|---|
| C1 | 재고 소진 예측과 발주 제안 | `JdbcAnalyticsDao`, `ForecastServiceImpl`, `SalesWindow`, `ForecastPage`, `ForecastRows`, `StockInRegistration` | `ForecastServiceTest` (16), `ForecastBoundaryTest` (7), `ForecastSeedTest` (1), `ForecastRowsTest` (6) | `C1_재고예측_light.png`, `C1_재고예측_dark.png` |
| C2 | 실시간 주문 시뮬레이터 | `SimulatorServiceImpl`, `OrderServiceImpl`, `SimulatorPage`, `ShellHooks` | `SimulatorServiceTest` (13), `W2PagesTest` | `C2_시뮬레이터_light.png` |
| C3 | Ctrl+K 명령 팔레트 | `Command`, `CommandRegistry`, `PaletteItem`, `PaletteSearch`, `PaletteCommands`, `CommandPalette`, `CommandHook` | `PaletteSearchTest` (15), `CommandPaletteTest` (5), `CommandRegistryTest` (4), `PaletteCommandsTest` (1), `CommandHookTest` (1) | `C3_명령팔레트_light.png`, `C3_명령팔레트_dark.png` |
| C4 | 고객 등급 분석 (RFM) | `JdbcAnalyticsDao`, `SegmentRules`, `SegmentServiceImpl`, `SegmentsPage` | `AnalyticsServiceTest` (15), `SegmentRulesTest` (14), `SegmentServiceTest` (6), `SegmentSeedIntegrationTest` (1), `SegmentsPageTest` (7) | `C4_고객등급_light.png`, `C4_고객등급_dark.png` |

---

## 2. 테스트 결과표 (`./check.sh test`)

- 실행 일시: 2026-12-11
- 실행 명령: `MARKET_TEST_DB_NAME=shop_db_test_docs ./check.sh test`
- 전체 결과: **총 67개 테스트 클래스, 499개 테스트 중 498개 통과, 0개 실패, 1개 건너뜀(aborted)**
  - 건너뛴 1건(`ThemeTest.fallbackCoversCharsOutsideSubset`)은 macOS JDK에서 시스템 합성 글꼴 동작 차이로 의도적으로 건너뛰도록 작성된 테스트이며, Windows CI(`build-windows`)에서 실행해 확인합니다.

| 테스트 클래스 | 전체 | 통과 | 실패 | 비고 |
|---|---:|---:|---:|---|
| `market.MainFlowTest` | 2 | 2 | 0 | C5 시작 부트스트랩 |
| `market.app.AppContextAuthTest` | 1 | 1 | 0 | |
| `market.app.AppContextOrdersTest` | 1 | 1 | 0 | |
| `market.app.AppContextReseedTest` | 2 | 2 | 0 | 시뮬레이터 중 재생성 차단 |
| `market.app.PreferencesTest` | 4 | 4 | 0 | |
| `market.arch.LayerRulesTest` | 6 | 6 | 0 | ArchUnit 계층 규칙 6개 |
| `market.config.DbConfigTest` | 6 | 6 | 0 | |
| `market.console.ConsoleAppTest` | 11 | 11 | 0 | 기존 콘솔 메뉴 유지 |
| `market.dao.jdbc.JdbcAdminDaoTest` | 4 | 4 | 0 | |
| `market.db.SchemaInitializerTest` | 12 | 12 | 0 | 스키마·마이그레이션 |
| `market.db.SeedLoaderTest` | 13 | 13 | 0 | 가상 데이터 적재·재생성 |
| `market.db.TxTest` | 6 | 6 | 0 | 트랜잭션·중첩 차단 |
| `market.error.DataAccessExceptionTest` | 4 | 4 | 0 | |
| `market.event.EventBusTest` | 4 | 4 | 0 | |
| `market.gate.LedgerCheckerTest` | 11 | 11 | 0 | 장부 불변식 검사기 |
| `market.service.AnalyticsServiceTest` | 15 | 15 | 0 | KPI·일별·RFM NTILE(5) |
| `market.service.AuthServiceTest` | 33 | 33 | 0 | A14 인증·잠금·비밀번호 변경 |
| `market.service.CategoryServiceTest` | 9 | 9 | 0 | A07 분류 |
| `market.service.CustomerServiceTest` | 24 | 24 | 0 | A11 고객 |
| `market.service.ForecastSeedTest` | 1 | 1 | 0 | 시드 DB 위험 상품 검증 |
| `market.service.ForecastServiceTest` | 16 | 16 | 0 | C1 재고 소진 예측 |
| `market.service.OrderServiceTest` | 23 | 23 | 0 | A08·A12 주문·행 잠금 |
| `market.service.PasswordHasherTest` | 8 | 8 | 0 | PBKDF2 600,000회 |
| `market.service.ProductServiceTest` | 35 | 35 | 0 | A01~A06 상품 |
| `market.service.SalesServiceTest` | 7 | 7 | 0 | A10 판매 이력 |
| `market.service.SegmentRulesTest` | 14 | 14 | 0 | C4 등급 규칙 |
| `market.service.SegmentSeedIntegrationTest` | 1 | 1 | 0 | C4 시드 DB 통합 검증 |
| `market.service.SegmentServiceTest` | 6 | 6 | 0 | C4 등급 집계 |
| `market.service.SimulatorServiceTest` | 13 | 13 | 0 | C2 실시간 시뮬레이터 |
| `market.service.StatsServiceTest` | 5 | 5 | 0 | A05 상품 통계 |
| `market.service.StockInServiceTest` | 14 | 14 | 0 | A09 입고 |
| `market.service.impl.ForecastBoundaryTest` | 7 | 7 | 0 | C1 정수 경계 검증 |
| `market.tools.ErdGeneratorTest` | 3 | 3 | 0 | ERD 자동 생성 검증 |
| `market.ui.FormatsTest` | 3 | 3 | 0 | 금액 표기 |
| `market.ui.components.ChartsTest` | 6 | 6 | 0 | 선·막대·도넛·런웨이 차트 |
| `market.ui.components.DataTableTest` | 6 | 6 | 0 | 정렬·선택 유지·스크롤 |
| `market.ui.components.FormDialogTest` | 3 | 3 | 0 | |
| `market.ui.components.KpiCardTest` | 1 | 1 | 0 | |
| `market.ui.components.MoneyFieldTest` | 2 | 2 | 0 | |
| `market.ui.components.ToneContrastTest` | 2 | 2 | 0 | 배지 AA 대비 |
| `market.ui.glass.GlassRendererTest` | 6 | 6 | 0 | 굴절·블러·캐시·4ms |
| `market.ui.glass.GlassSurfaceTest` | 1 | 1 | 0 | 재진입 방지 |
| `market.ui.login.LoginPanelTest` | 6 | 6 | 0 | A14 로그인 화면 |
| `market.ui.motion.AnimatorTest` | 5 | 5 | 0 | 공유 타이머·리타겟 |
| `market.ui.motion.SpringTest` | 4 | 4 | 0 | 스프링 물리 |
| `market.ui.pages.W2PagesTest` | 1 | 1 | 0 | 주문·입고·판매·시뮬레이터 등록 |
| `market.ui.pages.customers.CustomersPageTest` | 6 | 6 | 0 | A11 고객 화면 |
| `market.ui.pages.dashboard.CardPriorityTest` | 5 | 5 | 0 | 데이터 반응형 대시보드 |
| `market.ui.pages.dashboard.DashboardMetricsTest` | 7 | 7 | 0 | 대시보드 지표·증감 |
| `market.ui.pages.forecast.ForecastRowsTest` | 6 | 6 | 0 | C1 재고 예측 화면 |
| `market.ui.pages.products.ProductsPageTest` | 8 | 8 | 0 | A01~A06 상품 화면 |
| `market.ui.pages.segments.SegmentsPageTest` | 7 | 7 | 0 | C4 고객 등급 화면 |
| `market.ui.pages.settings.SettingsPageTest` | 6 | 6 | 0 | 설정·비밀번호 변경·재생성 |
| `market.ui.pages.settings.UiSettingsTest` | 3 | 3 | 0 | 테마·효과 설정 |
| `market.ui.palette.CommandPaletteTest` | 5 | 5 | 0 | C3 팔레트 키보드·장애 대응 |
| `market.ui.palette.CommandRegistryTest` | 4 | 4 | 0 | C3 명령 등록 |
| `market.ui.palette.PaletteCommandsTest` | 1 | 1 | 0 | C3 기본 명령 |
| `market.ui.palette.PaletteSearchTest` | 15 | 15 | 0 | C3 초성·퍼지·DB 검색 |
| `market.ui.shell.CommandHookTest` | 1 | 1 | 0 | |
| `market.ui.shell.GlobalErrorHandlerTest` | 1 | 1 | 0 | |
| `market.ui.shell.NavigatorTest` | 2 | 2 | 0 | |
| `market.ui.shell.ResponsiveTest` | 2 | 2 | 0 | 반응형 사이드바 |
| `market.ui.shell.RouterTest` | 4 | 4 | 0 | |
| `market.ui.theme.ContrastTest` | 1 | 1 | 0 | WCAG AA 대비 |
| `market.ui.theme.ThemeTest` | 7 | 6 | 0 | macOS 1건 건너뜀 |
| `market.util.CsvExporterTest` | 3 | 3 | 0 | A13 CSV·수식 방어 |
| `market.util.InputsTest` | 38 | 38 | 0 | 금액·수량·텍스트 검증 |
| **합계** | **499** | **498** | **0** | **건너뜀 1건(macOS)** |

---

## 3. 측정된 성능 수치 (D3 리퀴드 글래스)

`GlassPerf` 측정 결과(D3 단계 기준)는 다음과 같습니다.

| 유리 표면 유형 | 측정 수치 (p95) | 비고 |
|---|---|---|
| 상단바 (`BAR`) | 6.9 ms | 16 ms 프레임 예산 이내 |
| 오버레이 패널 (`PANEL`) | 17.2 ms (캐시 적중 시 4.0 ms) | 배경 불변 시 캐시 재사용으로 4.0 ms 유지 |
| 토스트·일괄 작업 바 (`PILL`) | 2.9 ms | 16 ms 프레임 예산 이내 |
