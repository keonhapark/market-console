# 마켓 콘솔

자바프로그래밍 기말고사 대체과제입니다. 기존 콘솔 쇼핑몰 상품 관리 프로그램(`legacy/LAB02_ShoppingMallManagement.java`)의 기능을 유지하면서, Java Swing과 MySQL로 대형 온라인 쇼핑몰 관리자 앱으로 확장합니다.

> 개발 중입니다. 설치와 실행 방법은 완성 단계(Task C6)에서 채웁니다.

## 문서

- 설계 문서: [docs/superpowers/specs/2026-12-11-market-console-design.md](docs/superpowers/specs/2026-12-11-market-console-design.md)
- 구현 계획: [docs/superpowers/plans/2026-12-11-market-console.md](docs/superpowers/plans/2026-12-11-market-console.md)
- 외부 라이브러리: [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)

## 개발 명령

```bash
./scripts/fetch-dev-deps.sh   # 테스트·린트 도구 받기 (처음 한 번)
./check.sh all                # 빌드, 린트, 테스트
./run.sh                      # GUI 실행
./run.sh console              # 기존 콘솔 메뉴 실행
```

윈도우에서는 `check.bat`, `run.bat`을 씁니다.
