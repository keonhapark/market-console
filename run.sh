#!/usr/bin/env bash
# 마켓 콘솔 실행. 인자 없이 실행하면 GUI, "console"을 주면 기존 콘솔 메뉴로 실행됩니다.
set -euo pipefail
cd "$(dirname "$0")"
rm -rf out/main && mkdir -p out/main
# shellcheck disable=SC2046
javac --release 17 -encoding UTF-8 -proc:none -d out/main -cp "lib/*" $(find src -name '*.java')
exec java -cp "out/main:res:lib/*" market.Main "$@"
