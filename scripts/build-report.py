#!/usr/bin/env python3
"""Converts docs/report/report-draft.md to A4 report.docx and report.pdf via LibreOffice."""

import base64
import html
import os
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DRAFT = ROOT / "docs" / "report" / "report-draft.md"
OUT_DIR = ROOT / "docs" / "report"


def inline_md(text: str) -> str:
    text = text.replace("<br>", "\x00BR\x00")
    text = html.escape(text)
    text = text.replace("\x00BR\x00", "<br/>")
    text = re.sub(r"`([^`]+)`", r"<code>\1</code>", text)
    text = re.sub(r"\*\*([^*]+)\*\*", r"<strong>\1</strong>", text)
    text = re.sub(r"\*([^*]+)\*", r"<em>\1</em>", text)
    return text


def prepare_image(img_path: Path, tmp_dir: Path, is_erd: bool) -> tuple[str, int]:
    """Converts screenshots to compact JPEG (quality 80) and returns (data_uri, display_width_px)."""
    if is_erd:
        data = img_path.read_bytes()
        b64 = base64.b64encode(data).decode("ascii")
        return f"data:image/png;base64,{b64}", 350
    dst = tmp_dir / (img_path.stem + ".jpg")
    # Use macOS sips to resize and compress to JPEG quality 80 for small PDF/DOCX size.
    subprocess.run(
        [
            "sips",
            "-s",
            "format",
            "jpeg",
            "-s",
            "formatOptions",
            "80",
            "-Z",
            "900",
            str(img_path),
            "--out",
            str(dst),
        ],
        check=True,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    b64 = base64.b64encode(dst.read_bytes()).decode("ascii")
    return f"data:image/jpeg;base64,{b64}", 245


def md_to_html(md_text: str, base_dir: Path, tmp_dir: Path) -> str:
    lines = md_text.splitlines()
    out = []
    i = 0
    in_ul = False
    in_ol = False

    def close_lists():
        nonlocal in_ul, in_ol
        if in_ul:
            out.append("</ul>")
            in_ul = False
        if in_ol:
            out.append("</ol>")
            in_ol = False

    while i < len(lines):
        stripped = lines[i].strip()

        if not stripped:
            close_lists()
            i += 1
            continue

        if stripped == "---":
            close_lists()
            i += 1
            continue

        if stripped.startswith("```"):
            close_lists()
            code_lines = []
            i += 1
            while i < len(lines) and not lines[i].strip().startswith("```"):
                code_lines.append(lines[i])
                i += 1
            i += 1
            out.append("<pre><code>" + html.escape("\n".join(code_lines)) + "</code></pre>")
            continue

        m = re.match(r"^(#{1,3})\s+(.*)$", stripped)
        if m:
            close_lists()
            lvl = len(m.group(1))
            out.append(f"<h{lvl}>{inline_md(m.group(2))}</h{lvl}>")
            i += 1
            continue

        if stripped.startswith(">"):
            close_lists()
            q_lines = []
            while i < len(lines) and lines[i].strip().startswith(">"):
                q_lines.append(lines[i].strip()[1:].strip())
                i += 1
            out.append(
                '<div class="memo">' + " ".join(inline_md(q) for q in q_lines) + "</div>"
            )
            continue

        # Consecutive images: pair two screenshots side by side in a borderless table.
        m = re.match(r"^!\[([^\]]*)\]\(([^)]+)\)$", stripped)
        if m:
            close_lists()
            imgs = []
            while i < len(lines):
                s = lines[i].strip()
                if not s:
                    i += 1
                    continue
                im = re.match(r"^!\[([^\]]*)\]\(([^)]+)\)$", s)
                if not im:
                    break
                imgs.append((im.group(1), im.group(2)))
                i += 1
            if len(imgs) == 2 and all("erd" not in rel.lower() for _, rel in imgs):
                cells = []
                for alt, rel in imgs:
                    p = (base_dir / rel).resolve()
                    if p.exists():
                        fn, w = prepare_image(p, tmp_dir, False)
                        cells.append(
                            f'<td class="imgcell"><img src="{fn}" width="{w}"/><br/>'
                            f'<span class="cap">{html.escape(alt)}</span></td>'
                        )
                out.append('<table class="imgrow"><tr>' + "".join(cells) + "</tr></table>")
            else:
                for alt, rel in imgs:
                    p = (base_dir / rel).resolve()
                    if p.exists():
                        is_erd = "erd" in p.name.lower()
                        fn, w = prepare_image(p, tmp_dir, is_erd)
                        out.append(
                            f'<p class="imgbox"><img src="{fn}" width="{w}"/><br/>'
                            f'<span class="cap">{html.escape(alt)}</span></p>'
                        )
            continue

        if (
            stripped.startswith("|")
            and i + 1 < len(lines)
            and re.match(r"^\|[\s:|-]+\|$", lines[i + 1].strip())
        ):
            close_lists()
            headers = [c.strip() for c in stripped.strip("|").split("|")]
            i += 2
            rows = []
            while i < len(lines) and lines[i].strip().startswith("|"):
                rows.append([c.strip() for c in lines[i].strip().strip("|").split("|")])
                i += 1
            out.append(
                '<table class="data"><thead><tr>'
                + "".join(f"<th>{inline_md(h)}</th>" for h in headers)
                + "</tr></thead><tbody>"
            )
            for row in rows:
                out.append(
                    "<tr>" + "".join(f"<td>{inline_md(c)}</td>" for c in row) + "</tr>"
                )
            out.append("</tbody></table>")
            continue

        if stripped.startswith("- "):
            if in_ol:
                out.append("</ol>")
                in_ol = False
            if not in_ul:
                out.append("<ul>")
                in_ul = True
            out.append(f"<li>{inline_md(stripped[2:])}</li>")
            i += 1
            continue

        m = re.match(r"^\d+\.\s+(.*)$", stripped)
        if m:
            if in_ul:
                out.append("</ul>")
                in_ul = False
            if not in_ol:
                out.append("<ol>")
                in_ol = True
            out.append(f"<li>{inline_md(m.group(1))}</li>")
            i += 1
            continue

        close_lists()
        out.append(f"<p>{inline_md(stripped)}</p>")
        i += 1

    close_lists()
    return "\n".join(out)


HTML_TEMPLATE = """<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="UTF-8"/>
<title>마켓 콘솔 결과보고서</title>
<style>
  @page { size: A4; margin: 9mm 11mm 9mm 11mm; }
  body {
    font-family: "Apple SD Gothic Neo", "Malgun Gothic", "NanumGothic", sans-serif;
    font-size: 7.1pt;
    line-height: 1.24;
    color: #1f2937;
  }
  h1 { font-size: 12.5pt; margin: 0 0 2.5pt 0; color: #111827; border-bottom: 1.5pt solid #3d6fc4; padding-bottom: 2pt; }
  h2 { font-size: 8.8pt; margin: 5pt 0 1.5pt 0; color: #1e3a8a; border-left: 3pt solid #3d6fc4; padding-left: 5pt; page-break-after: avoid; }
  h3 { font-size: 7.7pt; margin: 3.5pt 0 1pt 0; color: #111827; page-break-after: avoid; }
  p { margin: 1pt 0 1.5pt 0; }
  ul, ol { margin: 1pt 0 1.5pt 12pt; padding: 0; }
  li { margin: 0.5pt 0; }
  code { font-family: "Menlo", "Consolas", monospace; font-size: 6.4pt; background: #f3f4f6; }
  pre { background: #f8fafc; border: 0.5pt solid #cbd5e1; padding: 2.5pt 5pt; font-size: 6.2pt; line-height: 1.18; margin: 1.5pt 0; }
  pre code { background: none; }
  table.data { width: 100%; border-collapse: collapse; margin: 1.5pt 0 2.5pt 0; font-size: 6.4pt; line-height: 1.18; }
  table.data th, table.data td { border: 0.5pt solid #cbd5e1; padding: 1.2pt 3pt; text-align: left; vertical-align: top; }
  table.data th { background: #eef2ff; color: #1e3a8a; font-weight: bold; }
  table.imgrow { width: 100%; border: none; border-collapse: collapse; margin: 2pt 0; }
  td.imgcell { border: none; text-align: center; vertical-align: top; padding: 2pt; }
  p.imgbox { text-align: center; margin: 2pt 0 3pt 0; }
  span.cap { font-size: 6.5pt; color: #4b5563; }
  div.memo {
    margin: 2pt 0; padding: 3.5pt 6pt;
    background: #f3f4f6; border-left: 2.5pt solid #9ca3af;
    color: #6b7280; font-size: 7pt;
  }
</style>
</head>
<body>
__BODY__
</body>
</html>
"""


def main():
    soffice = "/opt/homebrew/bin/soffice"
    if not os.path.exists(soffice):
        soffice = "soffice"

    with tempfile.TemporaryDirectory() as tmp:
        tmp_dir = Path(tmp)
        body = md_to_html(DRAFT.read_text(encoding="utf-8"), DRAFT.parent, tmp_dir)
        html_file = tmp_dir / "report.html"
        html_file.write_text(HTML_TEMPLATE.replace("__BODY__", body), encoding="utf-8")

        subprocess.run(
            [
                soffice,
                "--headless",
                "--infilter=HTML (StarWriter)",
                "--convert-to",
                "docx",
                "--outdir",
                str(OUT_DIR),
                str(html_file),
            ],
            check=True,
        )
        docx_path = OUT_DIR / "report.docx"
        subprocess.run(
            [
                soffice,
                "--headless",
                "--convert-to",
                "pdf",
                "--outdir",
                str(OUT_DIR),
                str(docx_path),
            ],
            check=True,
        )

    pdf_path = OUT_DIR / "report.pdf"
    print(f"Generated: {docx_path} ({docx_path.stat().st_size:,} bytes)")
    print(f"Generated: {pdf_path} ({pdf_path.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()
