#!/usr/bin/env python3
"""Pretendard 1.3.9 OTF를 앱에 필요한 글자만 남겨 res/fonts 에 씁니다.

제출 zip 10MB 예산 때문에 원본(각 약 1.5MB)을 그대로 넣지 않습니다.
남기는 글자:
  - KS X 1001 완성형 한글 2,350자와 한글 호환 자모(ㄱ~ㅣ, 초성 검색 입력 표시용)
  - 기본 라틴(U+0020~007E), 라틴-1 보충, 전각 ASCII(전각 숫자 입력 표시용)
  - 앱에서 쓰는 기호(₩ · … ← → ↑ ↓ ▲ ▼ ± × ≤ ≥ 등)

SIL OFL 1.1의 예약 글꼴 이름(Reserved Font Name) 조항에 따라 수정본(서브셋)은
"Pretendard"라는 이름을 쓰지 않고 글꼴 이름을 "MarketSans"로 바꿉니다.
숫자 전용 글꼴(MarketSansNum)은 SemiBold에서 라틴·기호만 남기고 tnum(고정폭 숫자)을
기본 글리프로 고정한 것입니다.

준비(저장소 밖의 임시 가상 환경):
  python3 -m venv /tmp/fontvenv
  /tmp/fontvenv/bin/pip install fonttools opentype-feature-freezer
사용법:
  /tmp/fontvenv/bin/python scripts/subset-fonts.py [Pretendard-1.3.9.zip 경로]
zip 경로를 주지 않으면 GitHub 릴리스에서 받습니다.
"""

import hashlib
import io
import os
import subprocess
import sys
import tempfile
import urllib.request
import zipfile

from fontTools import subset
from fontTools.ttLib import TTFont

VERSION = "1.3.9"
URL = (
    "https://github.com/orioncactus/pretendard/releases/download/"
    f"v{VERSION}/Pretendard-{VERSION}.zip"
)
ZIP_SHA256 = "04be351a74d6bf7d60c480a3087e51d185485d35a52023142af1df19eb8c428a"
WEIGHTS = ["Regular", "SemiBold", "Bold"]
FAMILY = "MarketSans"
OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "res", "fonts")

# 앱 화면에 쓰는 기호입니다. 새 기호를 쓰게 되면 여기에 더하고 다시 실행합니다.
SYMBOLS = "₩·…←→↑↓↗↘▲▼△▽●○■□◆★☆✓✕±×÷≤≥≠≈∞°%‰‘’“”′″–—•‧※〈〉《》「」『』【】〜～"


def ksx1001_hangul():
    """EUC-KR 0xB0A1~0xC8FE 영역의 완성형 한글 2,350자를 돌려줍니다."""
    chars = []
    for lead in range(0xB0, 0xC9):
        for trail in range(0xA1, 0xFF):
            chars.append(bytes([lead, trail]).decode("euc-kr"))
    assert len(chars) == 2350, len(chars)
    return chars


def text_codepoints():
    cps = set(range(0x20, 0x7F))  # 기본 라틴
    cps |= set(range(0xA0, 0x100))  # 라틴-1 보충
    cps |= set(range(0x3131, 0x3164))  # 한글 호환 자모
    cps |= set(range(0xFF01, 0xFF5F))  # 전각 ASCII
    cps |= {ord(c) for c in ksx1001_hangul()}
    cps |= {ord(c) for c in SYMBOLS}
    return cps


def numeric_codepoints():
    cps = set(range(0x20, 0x7F)) | set(range(0xA0, 0x100))
    cps |= {ord(c) for c in SYMBOLS}
    return cps


def fetch_zip(path):
    if path:
        with open(path, "rb") as f:
            data = f.read()
    else:
        with urllib.request.urlopen(URL) as r:  # noqa: S310 (고정 URL)
            data = r.read()
    digest = hashlib.sha256(data).hexdigest()
    if digest != ZIP_SHA256:
        sys.exit(f"zip 해시가 다릅니다: {digest}")
    return zipfile.ZipFile(io.BytesIO(data))


def rename(font, family, style):
    """name 테이블의 글꼴 이름을 바꿉니다. 저작권(0)과 라이선스(13, 14) 항목은 그대로 둡니다."""
    full = f"{family} {style}"
    ps = f"{family}-{style}"
    values = {
        1: family if style in ("Regular", "Bold") else f"{family} {style}",
        2: style if style in ("Regular", "Bold") else "Regular",
        3: f"{ps};subset of Pretendard {VERSION}",
        4: full,
        6: ps,
        16: family,
        17: style,
    }
    table = font["name"]
    for rec in list(table.names):
        if rec.nameID in values:
            rec.string = values[rec.nameID]
        elif rec.nameID not in (0, 5, 7, 8, 9, 11, 12, 13, 14):
            table.removeNames(nameID=rec.nameID)
    if "CFF " in font:
        cff = font["CFF "].cff
        cff.fontNames = [ps]
        top = cff.topDictIndex[0]
        top.FullName = full
        top.FamilyName = family


def subset_font(src, codepoints, features):
    opts = subset.Options()
    opts.layout_features = features
    opts.name_IDs = ["*"]
    opts.name_languages = ["*"]
    opts.notdef_outline = True
    opts.glyph_names = False
    opts.hinting = True
    font = TTFont(src)
    sub = subset.Subsetter(opts)
    sub.populate(unicodes=codepoints)
    sub.subset(font)
    return font


def main():
    zpath = sys.argv[1] if len(sys.argv) > 1 else None
    z = fetch_zip(zpath)
    os.makedirs(OUT_DIR, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        for w in WEIGHTS:
            src = os.path.join(tmp, f"Pretendard-{w}.otf")
            with open(src, "wb") as f:
                f.write(z.read(f"public/static/Pretendard-{w}.otf"))
            font = subset_font(src, text_codepoints(), ["kern", "liga", "calt", "ccmp", "locl", "tnum"])
            rename(font, FAMILY, w)
            out = os.path.join(OUT_DIR, f"{FAMILY}-{w}.otf")
            font.save(out)
            print(f"{out}: {os.path.getsize(out) // 1024}KB")
        # 숫자 전용: tnum을 기본 글리프로 고정한 뒤 라틴·기호만 남깁니다.
        src = os.path.join(tmp, "Pretendard-SemiBold.otf")
        frozen = os.path.join(tmp, "frozen.otf")
        subprocess.run(
            [sys.executable, "-m", "opentype_feature_freezer.cli", "-f", "tnum", "-S", "-U", "", src, frozen],
            check=True,
        )
        font = subset_font(frozen, numeric_codepoints(), [])
        rename(font, f"{FAMILY}Num", "SemiBold")
        out = os.path.join(OUT_DIR, f"{FAMILY}Num-SemiBold.otf")
        font.save(out)
        print(f"{out}: {os.path.getsize(out) // 1024}KB")


if __name__ == "__main__":
    main()
