#!/usr/bin/env bash
# material-color-utilities(Apache 2.0)의 Java 구현을 고정 커밋에서 받아 lib/ 에 jar로 만듭니다.
# 공식 Maven 배포본이 없어서 직접 빌드합니다. 바꾸는 것은 androidx·errorprone 어노테이션 제거뿐입니다
# (동작에 영향이 없는 표시용 어노테이션이고, 그 jar들을 따로 넣지 않으려고 지웁니다).
# 사용법: ./scripts/build-mcu-jar.sh
set -euo pipefail
cd "$(dirname "$0")/.."

COMMIT=e7dd2e6b54aa20d9a820aa11598a020e04ff9aa1
SHORT=${COMMIT:0:7}
OUT="lib/material-color-utilities-$SHORT.jar"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

curl -sSfL "https://github.com/material-foundation/material-color-utilities/archive/$COMMIT.tar.gz" | tar xz -C "$work"
src="$work/material-color-utilities-$COMMIT/java"

# 색 계산에 필요 없는 양자화·점수 패키지는 뺍니다.
rm -rf "$src/quantize" "$src/score"
find "$src" -name '*.java' -print0 | xargs -0 sed -i.bak -E \
  -e '/^import (androidx\.annotation|com\.google\.errorprone\.annotations)\./d' \
  -e 's/@(NonNull|Nullable|CanIgnoreReturnValue|CheckReturnValue|Var)([[:space:]]|$)/\2/g'
find "$src" -name '*.bak' -delete

mkdir -p "$work/classes/META-INF"
# shellcheck disable=SC2046
javac --release 17 -encoding UTF-8 -nowarn -proc:none -d "$work/classes" $(find "$src" -name '*.java')
cp "$work/material-color-utilities-$COMMIT/LICENSE" "$work/classes/META-INF/LICENSE"
printf 'material-color-utilities %s (https://github.com/material-foundation/material-color-utilities)\nAnnotations from androidx/errorprone removed; no other changes.\n' "$COMMIT" > "$work/classes/META-INF/NOTICE"
rm -f lib/material-color-utilities-*.jar
jar --create --date=2026-12-11T00:00:00Z --file "$OUT" -C "$work/classes" .
echo "$OUT ($(du -k "$OUT" | cut -f1)KB)"
