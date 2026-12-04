#!/usr/bin/env python3
"""
Pure-Python stdlib OOXML (.docx) exporter for Zhihu "文档导入".
Converts docs/zhihu/知乎文章_打字机输入法_TypewriterIME.md into a self-contained
Word .docx with all 4 high-resolution JPEG images physically embedded inside
word/media/ so Zhihu imports every image offline with zero CDN fetch risk.
"""

import os
import re
import zipfile
from xml.sax.saxutils import escape
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MD_PATH = os.path.join(ROOT, "docs", "zhihu", "知乎文章_打字机输入法_TypewriterIME.md")
IMG_DIR = os.path.join(ROOT, "docs", "zhihu", "images")
DOCX_PATH = os.path.join(ROOT, "docs", "zhihu", "知乎文章_打字机输入法_TypewriterIME.docx")

CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Default Extension="jpeg" ContentType="image/jpeg"/>
  <Default Extension="png" ContentType="image/png"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:pPr><w:spacing w:after="160" w:line="320" w:lineRule="auto"/></w:pPr>
    <w:rPr>
      <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsia="Microsoft YaHei"/>
      <w:sz w:val="22"/><w:szCs w:val="22"/>
      <w:color w:val="1F2329"/>
    </w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/>
    <w:basedOn w:val="Normal"/>
    <w:pPr><w:spacing w:before="240" w:after="200"/></w:pPr>
    <w:rPr><w:b/><w:sz w:val="36"/><w:szCs w:val="36"/><w:color w:val="12161E"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading2">
    <w:name w:val="heading 2"/>
    <w:basedOn w:val="Normal"/>
    <w:pPr><w:spacing w:before="300" w:after="140"/></w:pPr>
    <w:rPr><w:b/><w:sz w:val="28"/><w:szCs w:val="28"/><w:color w:val="12161E"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading3">
    <w:name w:val="heading 3"/>
    <w:basedOn w:val="Normal"/>
    <w:pPr><w:spacing w:before="220" w:after="100"/></w:pPr>
    <w:rPr><w:b/><w:sz w:val="24"/><w:szCs w:val="24"/><w:color w:val="1F2633"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Quote">
    <w:name w:val="Quote"/>
    <w:basedOn w:val="Normal"/>
    <w:pPr>
      <w:ind w:left="360"/>
      <w:pBdr><w:left w:val="single" w:sz="18" w:space="12" w:color="C8D0DC"/></w:pBdr>
      <w:spacing w:before="120" w:after="140"/>
    </w:pPr>
    <w:rPr><w:color w:val="4B5565"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Caption">
    <w:name w:val="Caption"/>
    <w:basedOn w:val="Normal"/>
    <w:pPr><w:jc w:val="center"/><w:spacing w:before="40" w:after="200"/></w:pPr>
    <w:rPr><w:sz w:val="18"/><w:szCs w:val="18"/><w:color w:val="7A8494"/></w:rPr>
  </w:style>
</w:styles>"""


def inline_runs_xml(text: str, rels: list) -> str:
    """Converts **bold**, `code`, *italic*, and [label](url) or bare URLs to OOXML runs."""
    token_re = re.compile(
        r"(\*\*[^*]+\*\*|`[^`]+`|\*[^*]+\*|\[[^\]]+\]\(https?://[^)]+\)|https?://[^\s）)]+)"
    )
    parts = token_re.split(text)
    out = []
    for part in parts:
        if not part:
            continue
        if part.startswith("**") and part.endswith("**"):
            inner = escape(part[2:-2])
            out.append(f'<w:r><w:rPr><w:b/></w:rPr><w:t xml:space="preserve">{inner}</w:t></w:r>')
        elif part.startswith("`") and part.endswith("`"):
            inner = escape(part[1:-1])
            out.append(
                f'<w:r><w:rPr><w:rFonts w:ascii="Consolas" w:hAnsi="Consolas"/>'
                f'<w:color w:val="B82E2E"/></w:rPr><w:t xml:space="preserve">{inner}</w:t></w:r>'
            )
        elif part.startswith("*") and part.endswith("*"):
            inner = escape(part[1:-1])
            out.append(f'<w:r><w:rPr><w:i/></w:rPr><w:t xml:space="preserve">{inner}</w:t></w:r>')
        elif part.startswith("[") and "](" in part and part.endswith(")"):
            m = re.match(r"^\[([^\]]+)\]\((https?://[^)]+)\)$", part)
            if m:
                label, url = m.group(1), m.group(2)
                rid = f"rId{len(rels) + 10}"
                rels.append((rid, "http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink", url, "External"))
                out.append(
                    f'<w:hyperlink r:id="{rid}"><w:r><w:rPr><w:color w:val="175199"/>'
                    f'<w:u w:val="single"/></w:rPr><w:t xml:space="preserve">{escape(label)}</w:t></w:r></w:hyperlink>'
                )
            else:
                out.append(f'<w:r><w:t xml:space="preserve">{escape(part)}</w:t></w:r>')
        elif part.startswith("http://") or part.startswith("https://"):
            url = part
            rid = f"rId{len(rels) + 10}"
            rels.append((rid, "http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink", url, "External"))
            out.append(
                f'<w:hyperlink r:id="{rid}"><w:r><w:rPr><w:color w:val="175199"/>'
                f'<w:u w:val="single"/></w:rPr><w:t xml:space="preserve">{escape(url)}</w:t></w:r></w:hyperlink>'
            )
        else:
            out.append(f'<w:r><w:t xml:space="preserve">{escape(part)}</w:t></w:r>')
    return "".join(out)


def image_paragraph_xml(rid: str, doc_pr_id: int, fname: str, cx: int, cy: int) -> str:
    return f"""<w:p>
  <w:pPr><w:jc w:val="center"/><w:spacing w:before="160" w:after="60"/></w:pPr>
  <w:r>
    <w:drawing>
      <wp:inline distT="0" distB="0" distL="0" distR="0"
        xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing">
        <wp:extent cx="{cx}" cy="{cy}"/>
        <wp:docPr id="{doc_pr_id}" name="{escape(fname)}"/>
        <a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
          <a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
            <pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
              <pic:nvPicPr>
                <pic:cNvPr id="{doc_pr_id}" name="{escape(fname)}"/>
                <pic:cNvPicPr/>
              </pic:nvPicPr>
              <pic:blipFill>
                <a:blip r:embed="{rid}"/>
                <a:stretch><a:fillRect/></a:stretch>
              </pic:blipFill>
              <pic:spPr>
                <a:xfrm><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm>
                <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
              </pic:spPr>
            </pic:pic>
          </a:graphicData>
        </a:graphic>
      </wp:inline>
    </w:drawing>
  </w:r>
</w:p>"""


def build_docx():
    with open(MD_PATH, "r", encoding="utf-8") as f:
        lines = f.read().splitlines()

    rels = [
        ("rId1", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles", "styles.xml", None)
    ]
    media_files = []
    body_blocks = []
    in_code = False
    code_lines = []
    img_counter = 0

    for raw in lines:
        line = raw.rstrip()

        if line.startswith("```"):
            if not in_code:
                in_code = True
                code_lines = []
            else:
                in_code = False
                for cl in code_lines:
                    body_blocks.append(
                        f'<w:p><w:pPr><w:shd w:val="clear" w:color="auto" w:fill="F4F6F9"/>'
                        f'<w:ind w:left="240" w:right="240"/><w:spacing w:before="20" w:after="20"/></w:pPr>'
                        f'<w:r><w:rPr><w:rFonts w:ascii="Consolas" w:hAnsi="Consolas"/>'
                        f'<w:sz w:val="19"/><w:color w:val="222730"/></w:rPr>'
                        f'<w:t xml:space="preserve">{escape(cl)}</w:t></w:r></w:p>'
                    )
            continue

        if in_code:
            code_lines.append(line)
            continue

        stripped = line.strip()
        if not stripped or stripped == "---":
            continue

        # Image line: ![caption](url)
        img_m = re.match(r"^!\[([^\]]*)\]\(([^)]+)\)$", stripped)
        if img_m:
            caption = img_m.group(1)
            url = img_m.group(2)
            fname = os.path.basename(url.split("?")[0])
            local_img = os.path.join(IMG_DIR, fname)
            if os.path.exists(local_img):
                img_counter += 1
                rid = f"rId{len(rels) + 10}"
                target = f"media/{fname}"
                rels.append((rid, "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image", target, None))
                media_files.append((target, local_img))
                with Image.open(local_img) as im:
                    iw, ih = im.size
                # Target width ~ 6.1 inches (5,577,840 EMU) for crisp full-column display in Word & Zhihu
                max_cx = 5577840
                cy = int(max_cx * ih / iw)
                body_blocks.append(image_paragraph_xml(rid, img_counter, fname, max_cx, cy))
                if caption:
                    body_blocks.append(
                        f'<w:p><w:pPr><w:pStyle w:val="Caption"/></w:pPr>'
                        f'<w:r><w:t xml:space="preserve">{escape(caption)}</w:t></w:r></w:p>'
                    )
            continue

        if stripped.startswith("# "):
            body_blocks.append(f'<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr>{inline_runs_xml(stripped[2:], rels)}</w:p>')
        elif stripped.startswith("## "):
            body_blocks.append(f'<w:p><w:pPr><w:pStyle w:val="Heading2"/></w:pPr>{inline_runs_xml(stripped[3:], rels)}</w:p>')
        elif stripped.startswith("### "):
            body_blocks.append(f'<w:p><w:pPr><w:pStyle w:val="Heading3"/></w:pPr>{inline_runs_xml(stripped[4:], rels)}</w:p>')
        elif stripped.startswith("> "):
            body_blocks.append(f'<w:p><w:pPr><w:pStyle w:val="Quote"/></w:pPr>{inline_runs_xml(stripped[2:], rels)}</w:p>')
        elif stripped.startswith("- ") or stripped.startswith("* "):
            body_blocks.append(
                f'<w:p><w:pPr><w:ind w:left="360" w:hanging="180"/><w:spacing w:after="100"/></w:pPr>'
                f'<w:r><w:t xml:space="preserve">• </w:t></w:r>{inline_runs_xml(stripped[2:], rels)}</w:p>'
            )
        elif re.match(r"^\d+\.\s+", stripped):
            m = re.match(r"^(\d+\.\s+)(.*)$", stripped)
            body_blocks.append(
                f'<w:p><w:pPr><w:ind w:left="360" w:hanging="220"/><w:spacing w:after="100"/></w:pPr>'
                f'<w:r><w:rPr><w:b/></w:rPr><w:t xml:space="preserve">{escape(m.group(1))}</w:t></w:r>'
                f'{inline_runs_xml(m.group(2), rels)}</w:p>'
            )
        else:
            body_blocks.append(f'<w:p>{inline_runs_xml(stripped, rels)}</w:p>')

    doc_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
        '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" '
        'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">\n'
        '  <w:body>\n'
        + "\n".join(body_blocks)
        + '\n    <w:sectPr><w:pgSz w:w="11906" w:h="16838"/>'
          '<w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>\n'
        '  </w:body>\n</w:document>'
    )

    rel_lines = []
    for rid, rtype, target, mode in rels:
        mode_attr = f' TargetMode="{mode}"' if mode else ""
        rel_lines.append(f'  <Relationship Id="{rid}" Type="{rtype}" Target="{escape(target)}"{mode_attr}/>')
    word_rels_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">\n'
        + "\n".join(rel_lines)
        + "\n</Relationships>"
    )

    os.makedirs(os.path.dirname(DOCX_PATH), exist_ok=True)
    with zipfile.ZipFile(DOCX_PATH, "w", zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("[Content_Types].xml", CONTENT_TYPES_XML)
        zf.writestr("_rels/.rels", ROOT_RELS_XML)
        zf.writestr("word/styles.xml", STYLES_XML)
        zf.writestr("word/_rels/document.xml.rels", word_rels_xml)
        zf.writestr("word/document.xml", doc_xml)
        for target, local_path in media_files:
            zf.write(local_path, f"word/{target}")

    print(f"Exported DOCX: {DOCX_PATH} ({os.path.getsize(DOCX_PATH) / 1024:.1f} KB, {len(media_files)} embedded images)")


if __name__ == "__main__":
    build_docx()
