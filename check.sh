#!/usr/bin/env bash
# 빌드·검사 스크립트. 사용법: ./check.sh {build|test [클래스…]|lint|fmt|all|snapshots|perf}
set -euo pipefail
cd "$(dirname "$0")"

# -Xlint:path는 일부 jar의 manifest Class-Path 항목 때문에 거짓 경고가 나서 제외합니다.
JAVAC_OPTS=(--release 17 -encoding UTF-8 -Xlint:all,-path -Werror -proc:none)
CP_LIB="lib/*"
CP_DEV="lib/dev/*"
GJF_EXPORTS=(
  --add-exports=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED
  --add-exports=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED
  --add-exports=jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED
  --add-exports=jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED
  --add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED
  --add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED
)

# 없는 디렉터리는 건너뜁니다(빈 디렉터리는 git에 올라가지 않아 새 클론에는 없을 수 있습니다).
java_files() {
  local d
  for d in "$@"; do
    if [ -d "$d" ]; then find "$d" -name '*.java'; fi
  done | sort
}

compile_dir() { # $1=소스 디렉터리 $2=출력 $3=클래스패스
  local files
  files=$(java_files "$1")
  [ -z "$files" ] && return 0
  mkdir -p "$2"
  # shellcheck disable=SC2086
  javac "${JAVAC_OPTS[@]}" -d "$2" -cp "$3" $files
}

build() {
  rm -rf out
  compile_dir src out/main "$CP_LIB"
  compile_dir tools out/tools "out/main:res:$CP_LIB"
  compile_dir test out/test "out/main:out/tools:res:$CP_LIB:$CP_DEV"
  echo "build OK"
}

run_tests() {
  local args=(--disable-banner --details=tree --reports-dir=build/test-reports)
  if [ "$#" -gt 0 ]; then
    for c in "$@"; do args+=(--select-class="$c"); done
  else
    args+=(--scan-class-path=out/test)
  fi
  if [ "${MARKET_SKIP_DB_TESTS:-}" = "1" ]; then args+=(--exclude-tag=db); fi
  if [ ! -d out/test ]; then echo "테스트가 아직 없습니다"; return 0; fi
  java -cp "out/test:out/main:out/tools:res:$CP_LIB:$CP_DEV" org.junit.platform.console.ConsoleLauncher execute "${args[@]}"
}

lint() {
  ./scripts/scan-secrets.sh
  local files
  files=$(java_files src test tools)
  if [ -n "$files" ]; then
    # shellcheck disable=SC2086
    java "${GJF_EXPORTS[@]}" -jar lib/dev/google-java-format-2.0.0-all-deps.jar --dry-run --set-exit-if-changed $files \
      || { echo "포맷이 맞지 않는 파일이 있습니다. ./check.sh fmt 로 고칠 수 있습니다"; exit 1; }
  fi
  # Checkstyle·PMD는 src와 tools만 검사합니다(테스트 코드는 제외). 없는 디렉터리를 넘기면 PMD가 실패하므로 걸러 냅니다.
  local d dirs=()
  for d in src tools; do if [ -d "$d" ]; then dirs+=("$d"); fi; done
  if [ -f config/checkstyle.xml ] && [ ${#dirs[@]} -gt 0 ]; then
    java -jar lib/dev/checkstyle-14.5.0-all.jar -c config/checkstyle.xml "${dirs[@]}"
  fi
  if [ -f config/pmd.xml ] && [ ${#dirs[@]} -gt 0 ]; then
    lib/dev/pmd/bin/pmd check --no-progress --no-cache -d "$(IFS=,; echo "${dirs[*]}")" -R config/pmd.xml -f text
  fi
  echo "lint OK"
}

fmt() {
  local files
  files=$(java_files src test tools)
  # shellcheck disable=SC2086
  [ -n "$files" ] && java "${GJF_EXPORTS[@]}" -jar lib/dev/google-java-format-2.0.0-all-deps.jar --replace $files
  echo "fmt OK"
}

cmd="${1:-all}"; shift || true
case "$cmd" in
  build) build ;;
  test) [ -d out/main ] || build; run_tests "$@" ;;
  lint) lint ;;
  fmt) fmt ;;
  all) build; lint; run_tests ;;
  snapshots) build; java -Djava.awt.headless=true -cp "out/tools:out/main:res:$CP_LIB" market.tools.SnapshotRunner build/snapshots ;;
  perf) build; java -cp "out/tools:out/main:res:$CP_LIB" market.tools.GlassPerf ;;
  *) echo "사용법: ./check.sh {build|test [클래스…]|lint|fmt|all|snapshots|perf}"; exit 2 ;;
esac
