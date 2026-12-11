# AI 활용 기록: 디자인 세션

형식은 `docs/ai-log.md` 머리말과 같습니다. 새 항목은 파일 끝에 덧붙입니다.

## 2026-12-11 디자인 세션 D3 QA 차단 해소 (#9)
- 프롬프트(요지): #29 QA 차단 2건(실패할 수 없는 테스트, 문서의 Backdrop 예시를 그대로 쓰면 StackOverflowError)을 먼저 고치라는 코디네이터 요청
- AI가 작성한 부분: `GlassSurface`의 배경 캡처 중 재진입 방지(`paint`에서 캡처 중이면 자신과 자식을 건너뜀), `GlassSurfaceTest.backdropPaintingAncestorDoesNotRecurse`, `cleanRenderKeepsOldBackdropUntilInvalidated`, `reducedSkipsRefraction`·`cachedWhenClean` 수정, `docs/ui-components.md`의 Backdrop 예시와 배치 안내
- 발생한 에러와 해결:
  - `reducedSkipsRefraction`은 `REDUCED`가 원래 굴절 0이라 `refracts()`의 `!reduced` 조건을 지워도 통과했음 → 굴절 값이 있는 reduced 스타일과 블러만 하는 스타일을 비교하고, reduced만 끈 결과는 달라야 함을 함께 확인
  - `cachedWhenClean`은 같은 버퍼를 비교해 항상 참이었음 → invalidate 전에 픽셀을 복사해 비교하고, 배경을 바꿔도 캐시가 유지되다가 invalidate 뒤에 새 배경을 읽는지 따로 확인
- 직접 판단하거나 고친 부분: 두 테스트와 새 재귀 테스트가 실제로 결함을 잡는지 코드를 일부러 되돌려(`refracts()` 조건 삭제, 재진입 방지 끄기) 실패하는 것을 확인함

## 2026-12-11 디자인 세션 D4 QA 차단 해소 (#10)
- 프롬프트(요지): #35 QA 차단 4건(새로 고침마다 표 선택이 지워짐, 넓은 표가 가로로 스크롤되지 않음, 표 금액 정수 반올림, 라이트 ACCENT 배지 대비 4.34:1)을 고치라는 코디네이터 요청
- AI가 작성한 부분: `DataTable.setRowKey`와 키 기준 선택 유지, 열 최소 폭과 뷰포트가 좁을 때의 가로 스크롤, 반올림 없는 금액 표기, `Tone.fg`의 대비 보정, `DataTableTest` 3개(`moneyShownAsStoredWithoutRounding`, `refreshKeepsSelectionByKey`, `narrowViewportScrollsHorizontally`), `ToneContrastTest`
- 발생한 에러와 해결:
  - 선택 복원을 `setValueIsAdjusting(true)`로 묶었는데도 일괄 작업 바에 0개 알림이 감. `JTable.tableChanged`가 선택을 지우면서 adjusting을 스스로 끝내기 때문 → 복원하는 동안 표의 선택 리스너를 쉬게 하고 끝에 한 번만 알림
  - `emptyShowsEmptyState`의 `assertTrue(empty.isVisible())`가 항상 참이라는 QA 지적 → 그 줄을 지우고 보이는 카드 이름으로만 확인
- 직접 판단하거나 고친 부분: 대비는 `DynamicPalette`의 옅은 톤을 바꾸는 대신 `Tone.fg`가 배지 바탕과의 대비를 보고 모자랄 때만 글자색을 조금 옮기게 함. seed 색이 바뀌어도(사용자 설정) 배지 다섯 종이 모두 AA를 넘고, 이미 통과하는 색은 그대로 둠

## 2026-12-11 디자인 세션 D5 QA 차단 해소 (#11)
- 프롬프트(요지): #36에서 화면의 `view()`나 `onShow`가 예외를 던지면 빈 화면에 갇히는 문제를 고치라는 코디네이터 요청(finally로 전환 완료, 같은 id 재시도, 회귀 테스트). 1100px 미만 펼치기 문제는 앞선 반영(경계를 넘을 때만 자동 접기)을 QA가 확인함
- AI가 작성한 부분: `Router.navigate`의 view 예외 처리와 실패 안내 화면(다시 시도 단추), `Router.currentFailed()`, 같은 id 재시도, `RouterTest.viewOrOnShowFailureCanBeRetriedWithSameId`
- 발생한 에러와 해결: 앞선 수정은 `onShow`·`onHide`만 감싸고 `next.view()`는 감싸지 않아, view가 던지면 `current`만 바뀐 채 리스너·애니메이션이 건너뛰어지고 같은 메뉴를 다시 눌러도 `next == current`로 무시됨 → view를 감싸 안내 화면으로 대신하고, 리스너 통지와 전환 애니메이션은 finally에서 실행하며, 실패한 화면은 같은 id로 다시 열 수 있게 함
- 직접 판단하거나 고친 부분: 재시도할 때는 이미 내려간 이전 화면이 없으므로 `onHide`를 부르지 않음. 성공한 화면을 같은 id로 다시 부르면 지금처럼 아무것도 하지 않음

## 2026-12-11 디자인 세션 D5 추가 요청: 화면 간 이동과 공용 금액 표기 (#11)
- 프롬프트(요지): W1이 쓸 화면 간 이동 API(`Navigator.navigate(id)`, `navigate(id, arg)`, `Page.onArgument`)와, 금액 표기를 공용 포맷터 하나(`market.ui.Formats.won`, 반올림 없음·소수는 있을 때만)로 모아 차트도 같은 규칙을 쓰게 해 달라는 코디네이터 요청. 이어서 소수가 있으면 둘째 자리까지(12000.5 → ₩12,000.50, 정수면 ₩12,000) 쓰라는 추가 요청
- AI가 작성한 부분: `market.ui.Formats`(won(BigDecimal), won(double), amount), `market.ui.shell.Navigator`, `Page.onArgument`, `Router`·`AppShell`의 `navigate(id, arg)`, `DataTable`·`MoneyField`·`ChartSupport.money`를 `Formats`로 바꿈, `FormatsTest` 3개, `NavigatorTest` 2개, `docs/ui-components.md`의 금액 표기·화면 간 이동 절
- 발생한 에러와 해결: 테스트의 `CountDownLatch shown`이 `FakePage`의 `shown` 필드에 가려 컴파일 오류 → 이름을 바꿈
- 직접 판단하거나 고친 부분:
  - 인자는 `onShow`보다 먼저 전달해 받는 화면이 `onShow`의 불러오기에서 바로 쓸 수 있게 함. 이미 보이는 화면이면 `onArgument`만 부르고, 다시 불러올지는 받는 화면이 정함
  - 차트 값은 double이라 `0.1 + 0.2`처럼 부동소수 오차가 생기므로, `won(double)`은 DB 정밀도인 원 아래 둘째 자리까지만 보고 나머지는 BigDecimal과 같은 규칙을 따름
  - 차트 축의 짧은 표기(`1.2만`)는 칸이 좁아 공용 규칙에서 뺌
