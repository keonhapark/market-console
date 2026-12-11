# AI 활용 기록: 문서 세션

형식은 `docs/ai-log.md` 머리말과 같습니다. 새 항목은 파일 끝에 덧붙입니다.

## 2026-12-11 문서 세션: ERD 생성기와 보고서·README 초안 (C6 일부, #20)
- 프롬프트(요지): 계획 Task C6 Step 3a대로 `ErdGenerator`와 자체 테스트를 완성해 `docs/erd.mmd`·`docs/report/erd.png`(7테이블·5관계·products 기존/추가 열 구분)를 생성하고, 설계 문서 12장 순서의 보고서 초안(`docs/report/report-draft.md`)과 `README.md` 초안을 선행 작성하기
- AI가 작성한 부분: `tools/market/tools/ErdGenerator.java`(기존 초안 보완: `write()` 분리, `UK` 키 표기, 빈 스키마 예외, Javadoc 수정), `test/market/tools/ErdGeneratorTest.java`, `docs/erd.mmd`, `docs/report/erd.png`, `docs/report/report-draft.md`, `README.md`, `check.sh`·`scripts/check.ps1`·`test/market/arch/LayerRulesTest.java`의 `tools/` 테스트 클래스패스 정비
- 발생한 에러와 해결:
  - `check.sh`와 `scripts/check.ps1`가 `test`를 `tools`보다 먼저 컴파일하고 `out/tools`를 테스트 클래스패스에 넣지 않아 `ErdGeneratorTest`가 `ErdGenerator`를 참조할 수 없었음 → `tools`를 `test`보다 먼저 컴파일하고 `out/tools`를 테스트 컴파일·실행 클래스패스에 추가함
  - `out/tools`가 테스트 런타임 클래스패스에 올라가면 `SeedGenerator`의 `System.out.println`이 ArchUnit `systemOutOnlyInConsole`에 걸릴 수 있음 → `LayerRulesTest.ExcludeTestClasses`에서 `/out/tools/`도 앱 검사 대상에서 제외함(Javadoc 의도대로 `out/main`만 검사)
  - Checkstyle 14.5.0이 `ErdGenerator.java` Javadoc 안의 `{@code ||--o{}`에서 중괄호 중첩 파싱 오류를 냄 → `<code>||--o&#123;</code>`로 수정해 통과
- 직접 판단하거나 고친 부분:
  - 실제 MySQL 비밀번호를 어떤 파일이나 명령에도 쓰지 않고, `test.properties`를 메모리로만 읽는 `TestDb.fresh()` 스키마에서 `docs/erd.mmd`를 생성하고 `mermaid-cli`로 `docs/report/erd.png`를 렌더링해 시각 확인함
  - W5 PR #31의 Security Engineer·QA 권고를 확인해 `README.md`에 기본 관리자 계정(`admin` / `market1234!`)이 공개된 초기값임을 명시하고 첫 로그인 이후 변경을 권고하는 안내를 넣음
  - 보고서 초안은 화면·통합·QA 수치가 필요한 절을 `(화면 완료 후)` 자리표시로 구분해 두고, 공개 문서 기준에 맞게 습니다체로 작성함
