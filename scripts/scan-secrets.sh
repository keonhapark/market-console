#!/usr/bin/env bash
# 소스의 UTF-8 BOM과 실제 MySQL 비밀번호 문자열을 검사합니다. 인자로 검사할 경로를 줄 수 있습니다(기본: 저장소 전체).
set -euo pipefail
cd "$(dirname "$0")/.."
targets=("$@")
[ ${#targets[@]} -eq 0 ] && targets=(src test tools res sql legacy config scripts docs README.md run.sh run.bat check.sh check.bat db.properties.example test.properties.example)
# 없는 경로는 뺍니다. 그대로 두면 grep이 일치를 찾고도 종료 코드 2를 내서 검사가 통과해 버립니다.
existing=()
for t in "${targets[@]}"; do if [ -e "$t" ]; then existing+=("$t"); fi; done
targets=("${existing[@]}")

fail=0
# 1) BOM 검사 (텍스트 파일만)
while IFS= read -r -d '' f; do
  if [ "$(head -c 3 "$f" | od -An -tx1 | tr -d ' \n')" = "efbbbf" ]; then
    echo "BOM 발견: $f"; fail=1
  fi
done < <(find "${targets[@]}" -type f \( -name '*.java' -o -name '*.sql' -o -name '*.properties' -o -name '*.md' -o -name '*.xml' -o -name '*.sh' -o -name '*.bat' -o -name '*.txt' -o -name '*.example' \) -print0 2>/dev/null)

# 2) 실제 비밀번호 검사. 검사 문자열 자체를 소스에 쓰지 않으려고 조립합니다.
secret="1234""56789"
# grep 종료 코드: 0=일치 있음, 1=일치 없음, 그 밖=오류. 오류도 실패로 처리합니다.
rc=0
grep -rIl --exclude-dir=.git --exclude=scan-secrets.sh --exclude=scan-secrets.ps1 -e "$secret" "${targets[@]}" || rc=$?
if [ $rc -eq 0 ]; then
  echo "위 파일에 실제 MySQL 비밀번호가 들어 있습니다"; fail=1
elif [ $rc -ne 1 ]; then
  echo "비밀번호 검사 중 grep 오류가 났습니다(종료 코드 $rc)"; fail=1
fi

[ $fail -eq 0 ] && echo "secret/BOM scan OK"
exit $fail
