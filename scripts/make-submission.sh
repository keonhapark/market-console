#!/usr/bin/env bash
# 최종 제출 zip(2021203033_박건하_기말과제.zip)을 만들고 용량·비밀번호·BOM·불필요 파일을 검사합니다.
set -euo pipefail
cd "$(dirname "$0")/.."

ZIP_NAME="2021203033_박건하_기말과제.zip"
OUT_DIR="build"
OUT_ZIP="${OUT_DIR}/${ZIP_NAME}"
MAX_BYTES=$((10 * 1024 * 1024))

mkdir -p "$OUT_DIR"
STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT

PKG_DIR="${STAGE}/2021203033_박건하_기말과제"
mkdir -p "$PKG_DIR"

# 1) 필수 디렉터리·파일 복사 (lib/dev, db.properties, test.properties는 제외)
for d in src res sql test tools config legacy screenshots scripts; do
  if [ -d "$d" ]; then
    cp -R "$d" "$PKG_DIR/$d"
  fi
done

mkdir -p "$PKG_DIR/lib"
find lib -maxdepth 1 -type f -name '*.jar' -exec cp {} "$PKG_DIR/lib/" \;

mkdir -p "$PKG_DIR/report"
for f in docs/report/report.docx docs/report/report.pdf; do
  if [ ! -f "$f" ]; then
    echo "보고서 파일이 없습니다: $f" >&2
    exit 1
  fi
  cp "$f" "$PKG_DIR/report/"
done

# 설계 문서와 구현 계획을 개발 과정 자료로 함께 넣습니다.
mkdir -p "$PKG_DIR/docs"
cp docs/superpowers/specs/2026-12-11-market-console-design.md "$PKG_DIR/docs/설계문서.md"
cp docs/superpowers/plans/2026-12-11-market-console.md "$PKG_DIR/docs/구현계획.md"

for f in run.sh run.bat check.sh check.bat db.properties.example README.txt; do
  if [ ! -f "$f" ]; then
    echo "필수 파일이 없습니다: $f" >&2
    exit 1
  fi
  cp "$f" "$PKG_DIR/$f"
done

# 2) 불필요 파일 및 민감 파일 정리
find "$PKG_DIR" -name '.DS_Store' -delete
find "$PKG_DIR" -name '*.class' -delete
find "$PKG_DIR" -name '__MACOSX' -prune -exec rm -rf {} +
rm -f "$PKG_DIR/db.properties" "$PKG_DIR/test.properties"

# 3) 스테이징 디렉터리 BOM·비밀번호 검사
./scripts/scan-secrets.sh "$PKG_DIR"

# 4) zip 생성 (-X로 macOS 확장 속성 제거)
rm -f "$OUT_ZIP"
# 윈도우 탐색기에서 한글 이름이 깨지지 않도록 UTF-8 플래그를 넣는 파이썬 zipfile로 묶습니다.
python3 -I - "$STAGE" "$PWD/${OUT_ZIP}" <<'PYZIP'
import os, sys, unicodedata, zipfile
stage, out = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for root, dirs, files in os.walk(stage):
        dirs.sort()
        for name in sorted(files):
            full = os.path.join(root, name)
            arc = unicodedata.normalize("NFC", os.path.relpath(full, stage))
            z.write(full, arc)
PYZIP

# 5) 결과 검증: 금지 항목, 용량(10MB 이하)
LIST="$(unzip -Z1 "$OUT_ZIP")"
for bad in '\.class$' '__MACOSX' '\.DS_Store' '(^|/)db\.properties$' '(^|/)test\.properties$' '(^|/)lib/dev/'; do
  if printf '%s\n' "$LIST" | grep -Eq "$bad"; then
    echo "제출 zip에 금지 항목이 들어 있습니다: $bad" >&2
    exit 1
  fi
done

BYTES="$(stat -f%z "$OUT_ZIP" 2>/dev/null || stat -c%s "$OUT_ZIP")"
MB="$(awk "BEGIN { printf \"%.2f\", ${BYTES}/1048576 }")"
echo "제출 zip: ${OUT_ZIP} (${BYTES} bytes / ${MB} MB)"
if [ "$BYTES" -gt "$MAX_BYTES" ]; then
  echo "용량 초과: 10MB(10,485,760 bytes)를 넘었습니다" >&2
  exit 1
fi
echo "submission OK"
