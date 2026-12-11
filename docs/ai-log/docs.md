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

## 2026-12-11 문서 세션 마무리: 추적표·결과보고서 docx/PDF·1차 제출 zip (C6 + Q3 축소판, #19 #20)
- 프롬프트(요지): 마감 2시간 전 마무리 모드로 요구사항 추적표·테스트 결과표(`docs/traceability.md`), 결과보고서 완성본(`report.docx`, `report.pdf` A4 5쪽), `screenshots/`, `README.txt`, `scripts/make-submission.sh`와 1차 제출 zip(`2021203033_박건하_기말과제.zip`) 생성
- AI가 작성한 부분: `docs/traceability.md`, `docs/report/report-draft.md`(완성본 갱신), `scripts/build-report.py`, `docs/report/report.docx`, `docs/report/report.pdf`, `screenshots/A15_*.png`(7장), `README.md`(CI 단일 잡 반영), `README.txt`, `scripts/make-submission.sh`
- 발생한 에러와 해결:
  - LibreOffice `--convert-to docx`에 HTML을 그대로 넘기면 docx가 생성되지 않음 → `--infilter="HTML (StarWriter)"`로 docx를 먼저 만들고 docx에서 PDF를 변환함
  - 상대 경로 이미지는 docx에 링크만 되어 26KB가 됨 → `sips`로 JPEG 품질 80 리사이즈 후 base64 data URI로 임베드해 docx(215KB)와 PDF(798KB) 양쪽에 포함함
  - PDF 1차 렌더링이 6쪽(마지막 줄 넘침)이었고 표 셀 안의 `||`가 열 구분자로 파싱됨 → `||` 문구 수정 및 이미지 폭 조정으로 A4 5쪽에 정확히 맞추고 `pdftoppm`으로 모든 쪽의 한글 렌더링을 육안 확인함
- 직접 판단하거나 고친 부분:
  - `build/test-reports/TEST-*.xml`에서 실제 실행 결과(53클래스, 426테스트, 425통과, 0실패, macOS 글꼴 1건 건너뜀)를 집계해 추적표와 보고서에 반영함
  - 개발 소감은 `(사용자 작성)` 자리표시와 회색 초안 메모 3문장으로 구성하고, 미병합 화면 캡처는 추적표에 `캡처 없음`으로 명시함
  - `make-submission.sh`에서 10MB 상한, `scan-secrets.sh`, `.class`/`__MACOSX`/`.DS_Store`/`db.properties`/`test.properties`/`lib/dev/` 제외를 자동 검증해 1차 zip(7.12MB)을 생성함

## 2026-12-11 문서 세션 최종 갱신: 전체 화면·W2/W4 캡처·499테스트 반영 및 최종 zip (#19 #20)
- 프롬프트(요지): 모든 화면 PR·C5 통합(`f21e041`)과 W2/W4 스냅샷 PR(#48·#49)을 `docs/final`에 병합하고, 기능별 캡처(30장)·추적표·테스트 결과표(67클래스 499테스트)·보고서(docx/PDF A4 5쪽)·최종 제출 zip을 갱신해 PR #47에 푸시
- AI가 작성한 부분: `screenshots/` 30장 기능별 이름 정리(A01~A15, C1~C4 전체 커버), `docs/traceability.md`(67클래스 499테스트 중 498통과·0실패·1건너뜀), `docs/report/report-draft.md`(7.1 C2·C1·A12·A10 대표 기능 캡처 및 7.2 대시보드 라이트/다크 캡처 포함), `docs/report/report.docx`(449KB), `docs/report/report.pdf`(954KB, A4 5쪽), `build/2021203033_박건하_기말과제.zip`(9.39MB)
- 발생한 에러와 해결: 병합 충돌 없음. 6장 캡처를 2열 3행으로 배치해 5쪽 분량을 유지했고 30장 전체 PNG를 포함하고도 zip 용량 9.39MB로 10MB 상한을 지킴
- 직접 판단하거나 고친 부분: 추적표에서 기존 콘솔 메뉴 1건만 `캡처 없음`(콘솔 텍스트 실행)으로 남기고 GUI 추가 기능 A01~A15·창의 기능 C1~C4 전부를 실제 스냅샷 파일과 연결함
