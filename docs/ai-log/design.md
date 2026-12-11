# AI 활용 기록: 디자인 세션

형식은 `docs/ai-log.md` 머리말과 같습니다. 새 항목은 파일 끝에 덧붙입니다.

## 2026-12-11 디자인 세션 D3 QA 차단 해소 (#9)
- 프롬프트(요지): #29 QA 차단 2건(실패할 수 없는 테스트, 문서의 Backdrop 예시를 그대로 쓰면 StackOverflowError)을 먼저 고치라는 코디네이터 요청
- AI가 작성한 부분: `GlassSurface`의 배경 캡처 중 재진입 방지(`paint`에서 캡처 중이면 자신과 자식을 건너뜀), `GlassSurfaceTest.backdropPaintingAncestorDoesNotRecurse`, `cleanRenderKeepsOldBackdropUntilInvalidated`, `reducedSkipsRefraction`·`cachedWhenClean` 수정, `docs/ui-components.md`의 Backdrop 예시와 배치 안내
- 발생한 에러와 해결:
  - `reducedSkipsRefraction`은 `REDUCED`가 원래 굴절 0이라 `refracts()`의 `!reduced` 조건을 지워도 통과했음 → 굴절 값이 있는 reduced 스타일과 블러만 하는 스타일을 비교하고, reduced만 끈 결과는 달라야 함을 함께 확인
  - `cachedWhenClean`은 같은 버퍼를 비교해 항상 참이었음 → invalidate 전에 픽셀을 복사해 비교하고, 배경을 바꿔도 캐시가 유지되다가 invalidate 뒤에 새 배경을 읽는지 따로 확인
- 직접 판단하거나 고친 부분: 두 테스트와 새 재귀 테스트가 실제로 결함을 잡는지 코드를 일부러 되돌려(`refracts()` 조건 삭제, 재진입 방지 끄기) 실패하는 것을 확인함
