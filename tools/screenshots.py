#!/usr/bin/env python3
"""Builds and installs the Papyrus debug app, then captures the 12 store screenshots.

    python3 tools/screenshots.py              # build, install, capture
    python3 tools/screenshots.py --no-build   # reuse the APK already built
    python3 tools/screenshots.py --samples DIR  # only write the sample documents to DIR

Needs Python 3.9+, adb, and (to build) what ./gradlew needs. Every document shown is
defined in this file. With several devices attached, set ANDROID_SERIAL.

WARNING: the *debug* app's data (io.github.pixelrick420.papyrus.debug) is erased. The
release app is not touched. Screen size, density, theme and animation settings are
changed for the run and put back afterwards.

The device language must be English. Read aloud needs a text-to-speech engine.
Dates, the keyboard, the navigation bar, fonts and the spoken word follow the device,
so use the same emulator image to get matching pictures.
"""

import argparse
import io
import os
import re
import shlex
import subprocess
import sys
import tempfile
import time
import urllib.parse
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parent.parent
APK = ROOT / "app/build/outputs/apk/debug/app-universal-debug.apk"
OUT = ROOT / "fastlane/metadata/android/en-US/images/phoneScreenshots"
PKG = "io.github.pixelrick420.papyrus.debug"
ACTIVITY = PKG + "/io.github.pixelrick420.papyrus.MainActivity"
SIZE, DENSITY = "1080x2412", "440"
REMOTE = "/data/local/tmp/papyrus-shots"
NAMES = [
    "home",
    "filter",
    "search",
    "pdf",
    "md",
    "find",
    "tts",
    "info",
    "slides",
    "diagram",
    "table",
    "settings",
]


CHEESE = [
    (
        "Aged cheese",
        [
            "Cheddar is a firm cheese made from cow's milk. It is aged for weeks or even years.",
            "The rind is not usually eaten.",
        ],
    ),
    (
        "Tasting notes",
        [
            "Nutty and sharp. A long finish with a hint of butter.",
        ],
    ),
]

TIDES = [
    (
        "Tides",
        [
            "The moon's pull raises two tides a day. Low water is not the same everywhere.",
        ],
    ),
]

GARDEN_PLAN = """# Garden plan

Planted in spring, on a sunny weekend.

| Crop | Beds | Status |
| ---- | ---- | ------ |
| Tomato | 6 | ready |
| Basil | 4 | growing |
| Beans | 3 | sown |

- [x] Water the beds
- [ ] Order more seeds

> The birds were also watching me.

```python
plants += 1  # Basil grew
```
"""

WORKFLOW = r"""# Draft flow

Use before publishing.

```mermaid
flowchart LR
  A{Ready?} -->|yes| B[Approve]
  A -->|no| C[Send back]
```

Chance of approval after n drafts:

$$
P(n) = 1 - 0.999^{n}
$$
"""

EXPENSES = """Product,Qty,Unit price,Category
Notebook,2,4.50,Office
Pencils,10,0.80,Office
Paper,5,6.00,Office
Coffee,3,9.80,Pantry
Folders,4,7.20,Office
Staples,2,3.40,Office
"""

BOOK_TITLE = "The Orchard"
BOOK = [
    (
        "The Tree",
        [
            "Mara kept every apple she picked in a wooden crate beside the gate.",
            "On Sundays she sorted them by size and set aside each apple that had a bruise "
            "or a mark.",
        ],
    ),
    (
        "The Harvest",
        [
            "One cold morning the crate was full, so she carried the last apple down to the "
            "market in a basket.",
            "The stall was busy all afternoon. By evening she had sold every apple, and the "
            "empty basket went back to the shed.",
        ],
    ),
]

MEETING = [
    ("h", "Project kickoff"),
    (
        "p",
        "The team met on a rainy morning to agree on the launch date. "
        "Nobody had read the brief, which several people felt was a scheduling problem for the whole team.",
    ),
    ("h", "Decisions"),
    ("li", "The beta release is set for the end of March."),
    ("li", "Design will share mockups on Friday."),
    ("li", "The budget will be reviewed at the next call."),
    ("h", "Next steps"),
    ("p", "Who owns the launch checklist? Owners must confirm."),
]

SOCKS = [
    ("Heading1", "Background"),
    (None, "Every project starts with one idea. Nobody knows what it will become."),
    ("Heading1", "Method"),
    (None, "It aims to ship a small, focused release."),
]

INVENTORY_KT = """/** A simple inventory. */
enum class Item { BOOK, PEN, LAMP }

class Inventory(private var capacity: Int = 3) {

    fun add(item: Item): String = when {
        capacity <= 0 -> "inventory full"
        item == Item.LAMP -> "too fragile"
        else -> {
            capacity--
            "added ${item.name.lowercase()}"
        }
    }
}

fun main() {
    val inventory = Inventory()
    Item.entries.forEach { println(inventory.add(it)) }
}
"""

LOOPS_C = """#include <stdio.h>

int main(void) {
    for (int i = 0; i < 3; i++) {
        puts("tick");
    }
    puts("all done");
    return 0;
}
"""

REPEAT_PY = """def repeat(text, times):
    return " ".join([text] * times)


print(repeat("ok", 3))
"""

SLIDES = [
    ("Roadmap", "A brief overview of the year", []),
    ("Three pillars", "Planned for the next quarter", ["Speed", "Quality", "Reach"]),
    ("Next steps", "Work begins in April.", []),
]


def make_zip(parts):
    """A zip with fixed timestamps, so the same input always gives the same bytes."""
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as archive:
        for name, body in parts:
            info = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            info.compress_type = (
                zipfile.ZIP_STORED if name == "mimetype" else zipfile.ZIP_DEFLATED
            )
            info.external_attr = 0o644 << 16
            archive.writestr(info, body.encode() if isinstance(body, str) else body)
    return buffer.getvalue()


def wrap(text, width):
    lines, line = [], ""
    for word in text.split():
        if line and len(line) + 1 + len(word) > width:
            lines.append(line)
            line = word
        else:
            line = f"{line} {word}".strip()
    return lines + [line]


def make_pdf(sections, per_page=2):
    """A small PDF with real, searchable text in the standard Helvetica fonts, plus an outline."""
    pages = [sections[i : i + per_page] for i in range(0, len(sections), per_page)]
    objects = {}

    def pdf_string(value):
        return (
            "("
            + value.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
            + ")"
        )

    page_ids = [6 + 2 * i for i in range(len(pages))]
    first_item = 6 + 2 * len(pages)
    items = [(title, page_ids[p]) for p, page in enumerate(pages) for title, _ in page]
    objects[1] = "<< /Type /Catalog /Pages 2 0 R /Outlines 5 0 R >>"
    objects[2] = (
        f"<< /Type /Pages /Count {len(pages)} /Kids "
        f"[{' '.join(f'{i} 0 R' for i in page_ids)}] >>"
    )
    objects[3] = "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
    objects[4] = "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>"
    objects[5] = (
        f"<< /Type /Outlines /First {first_item} 0 R "
        f"/Last {first_item + len(items) - 1} 0 R /Count {len(items)} >>"
    )
    for p, page in enumerate(pages):
        content, y = [], 770

        def line(font, size, text, step):
            nonlocal y
            content.append(f"BT /{font} {size} Tf 56 {y} Td {pdf_string(text)} Tj ET")
            y -= step

        for title, paragraphs in page:
            line("F2", 24, title, 40)
            for paragraph in paragraphs:
                for text in wrap(paragraph, 58):
                    line("F1", 16, text, 24)
                y -= 14
            y -= 20
        line_number = f"Page {p + 1} of {len(pages)}"
        content.append(f"BT /F1 11 Tf 270 40 Td {pdf_string(line_number)} Tj ET")
        stream = "\n".join(content)
        objects[page_ids[p]] = (
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
            f"/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents {page_ids[p] + 1} 0 R >>"
        )
        objects[page_ids[p] + 1] = (
            f"<< /Length {len(stream)} >>\nstream\n{stream}\nendstream"
        )
    for i, (title, page_id) in enumerate(items):
        number = first_item + i
        links = f" /Prev {number - 1} 0 R" if i else ""
        links += f" /Next {number + 1} 0 R" if i + 1 < len(items) else ""
        objects[number] = (
            f"<< /Title {pdf_string(title)} /Parent 5 0 R "
            f"/Dest [{page_id} 0 R /Fit]{links} >>"
        )

    out = bytearray(b"%PDF-1.4\n")
    offsets = []
    for number in range(1, len(objects) + 1):
        offsets.append(len(out))
        out += f"{number} 0 obj\n{objects[number]}\nendobj\n".encode("ascii")
    xref = len(out)
    out += f"xref\n0 {len(objects) + 1}\n0000000000 65535 f \n".encode()
    out += "".join(f"{offset:010d} 00000 n \n" for offset in offsets).encode()
    out += (
        f"trailer\n<< /Size {len(objects) + 1} /Root 1 0 R >>\n"
        f"startxref\n{xref}\n%%EOF\n"
    ).encode()
    return bytes(out)


XML = '<?xml version="1.0" encoding="UTF-8"?>\n'


def make_epub():
    chapters = []
    for i, (title, paragraphs) in enumerate(BOOK, 1):
        body = "".join(f"<p>{escape(p)}</p>" for p in paragraphs)
        chapters.append(
            (
                f"OEBPS/c{i}.xhtml",
                f'{XML}<html xmlns="http://www.w3.org/1999/xhtml"><head><title>{title}</title>'
                f"</head><body><h1>{title}</h1>{body}</body></html>",
            )
        )
    toc = "".join(
        f'<li><a href="c{i}.xhtml">{t}</a></li>' for i, (t, _) in enumerate(BOOK, 1)
    )
    manifest = "".join(
        f'<item id="c{i}" href="c{i}.xhtml" media-type="application/xhtml+xml"/>'
        for i in range(1, len(BOOK) + 1)
    )
    spine = "".join(f'<itemref idref="c{i}"/>' for i in range(1, len(BOOK) + 1))
    return make_zip(
        [
            ("mimetype", "application/epub+zip"),
            (
                "META-INF/container.xml",
                f'{XML}<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">'
                '<rootfiles><rootfile full-path="OEBPS/book.opf" '
                'media-type="application/oebps-package+xml"/></rootfiles></container>',
            ),
            (
                "OEBPS/book.opf",
                f'{XML}<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">'
                '<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">'
                '<dc:identifier id="id">urn:sample:button-collector</dc:identifier>'
                f"<dc:title>{BOOK_TITLE}</dc:title><dc:language>en</dc:language>"
                '<meta property="dcterms:modified">2026-01-01T00:00:00Z</meta></metadata>'
                '<manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" '
                f'properties="nav"/>{manifest}</manifest><spine>{spine}</spine></package>',
            ),
            (
                "OEBPS/nav.xhtml",
                f'{XML}<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">'
                f'<head><title>Contents</title></head><body><nav epub:type="toc"><ol>{toc}</ol></nav></body></html>',
            ),
            *chapters,
        ]
    )


def make_odt():
    body, items = [], []

    def flush():
        if items:
            body.append(
                "<text:list>"
                + "".join(
                    f"<text:list-item><text:p>{escape(t)}</text:p></text:list-item>"
                    for t in items
                )
                + "</text:list>"
            )
            items.clear()

    for kind, text in MEETING:
        if kind == "li":
            items.append(text)
            continue
        flush()
        if kind == "h":
            body.append(f'<text:h text:outline-level="1">{escape(text)}</text:h>')
        else:
            body.append(f"<text:p>{escape(text)}</text:p>")
    flush()
    mime = "application/vnd.oasis.opendocument.text"
    return make_zip(
        [
            ("mimetype", mime),
            (
                "content.xml",
                f'{XML}<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" '
                'xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.2">'
                f"<office:body><office:text>{''.join(body)}</office:text></office:body></office:document-content>",
            ),
            (
                "META-INF/manifest.xml",
                f'{XML}<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" '
                f'manifest:version="1.2"><manifest:file-entry manifest:full-path="/" manifest:media-type="{mime}"/>'
                '<manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>'
                "</manifest:manifest>",
            ),
        ]
    )


W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
A = "http://schemas.openxmlformats.org/drawingml/2006/main"
P = "http://schemas.openxmlformats.org/presentationml/2006/main"
R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
CT = "application/vnd.openxmlformats-officedocument."


def relationships(*targets):
    body = "".join(
        f'<Relationship Id="rId{i}" Type="{R}/{kind}" Target="{target}"/>'
        for i, (kind, target) in enumerate(targets, 1)
    )
    return (
        f'{XML}<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/'
        f'relationships">{body}</Relationships>'
    )


def content_types(overrides):
    body = "".join(
        f'<Override PartName="/{name}" ContentType="{CT}{kind}+xml"/>'
        for name, kind in overrides
    )
    return (
        f'{XML}<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.'
        f'relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>{body}</Types>'
    )


def make_docx():
    paragraphs = "".join(
        "<w:p>"
        + (f'<w:pPr><w:pStyle w:val="{style}"/></w:pPr>' if style else "")
        + f"<w:r><w:t>{escape(text)}</w:t></w:r></w:p>"
        for style, text in SOCKS
    )
    return make_zip(
        [
            (
                "[Content_Types].xml",
                content_types(
                    [
                        ("word/document.xml", "wordprocessingml.document.main"),
                        ("word/styles.xml", "wordprocessingml.styles"),
                    ]
                ),
            ),
            ("_rels/.rels", relationships(("officeDocument", "word/document.xml"))),
            (
                "word/document.xml",
                f'{XML}<w:document xmlns:w="{W}"><w:body>{paragraphs}</w:body></w:document>',
            ),
            ("word/_rels/document.xml.rels", relationships(("styles", "styles.xml"))),
            (
                "word/styles.xml",
                f'{XML}<w:styles xmlns:w="{W}"><w:style w:type="paragraph" w:styleId="Heading1">'
                '<w:name w:val="heading 1"/><w:pPr><w:outlineLvl w:val="0"/></w:pPr>'
                '<w:rPr><w:b/><w:sz w:val="32"/></w:rPr></w:style></w:styles>',
            ),
        ]
    )


def make_pptx():
    namespaces = f'xmlns:a="{A}" xmlns:r="{R}" xmlns:p="{P}"'
    tree_head = (
        '<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>'
        "<p:grpSpPr/>"
    )

    def fill(colour):
        return f'<a:solidFill><a:srgbClr val="{colour}"/></a:solidFill>'

    def shape(number, x, y, cx, cy, runs, background=None, geometry="rect", align="l"):
        paragraphs = "".join(
            f'<a:p><a:pPr algn="{align}"/><a:r><a:rPr lang="en-US" sz="{size}" b="{bold}">'
            f"{fill(colour)}</a:rPr><a:t>{escape(text)}</a:t></a:r></a:p>"
            for text, size, bold, colour in runs
        )
        return (
            f'<p:sp><p:nvSpPr><p:cNvPr id="{number}" name="Shape {number}"/><p:cNvSpPr/><p:nvPr/>'
            f'</p:nvSpPr><p:spPr><a:xfrm><a:off x="{x}" y="{y}"/><a:ext cx="{cx}" cy="{cy}"/>'
            f'</a:xfrm><a:prstGeom prst="{geometry}"><a:avLst/></a:prstGeom>'
            f"{fill(background) if background else '<a:noFill/>'}</p:spPr><p:txBody>"
            f'<a:bodyPr wrap="square" anchor="ctr"/><a:lstStyle/>{paragraphs or "<a:p/>"}'
            "</p:txBody></p:sp>"
        )

    slides = []
    black, white = "000000", "FFFFFF"
    for title, subtitle, boxes in SLIDES:
        top = 400000 if boxes else 1700000
        shapes = [
            shape(2, 838200, top, 10515600, 1300000, [(title, 6000, 1, black)]),
            shape(
                3, 838200, top + 1600000, 10515600, 800000, [(subtitle, 3200, 0, black)]
            ),
            shape(4, 838200, top + 1400000, 2200000, 90000, [], black),
        ]
        for i, label in enumerate(boxes):
            shapes.append(
                shape(
                    5 + i,
                    838200 + i * 3600000,
                    3300000,
                    3300000,
                    2500000,
                    [(label, 3600, 1, white)],
                    black,
                    align="ctr",
                )
            )
        slides.append(
            f"{XML}<p:sld {namespaces}><p:cSld><p:bg><p:bgPr>{fill(white)}<a:effectLst/>"
            f"</p:bgPr></p:bg><p:spTree>{tree_head}{''.join(shapes)}</p:spTree></p:cSld></p:sld>"
        )

    colours = "".join(
        f'<a:{name}><a:srgbClr val="{white if name in ("lt1", "lt2") else black}"/></a:{name}>'
        for name in "dk1 lt1 dk2 lt2 accent1 accent2 accent3 accent4 accent5 accent6 hlink folHlink".split()
    )
    font = '<a:latin typeface="Roboto"/><a:ea typeface=""/><a:cs typeface=""/>'
    fills = '<a:solidFill><a:schemeClr val="phClr"/></a:solidFill>' * 3
    lines = (
        '<a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln>'
        * 3
    )
    effects = "<a:effectStyle><a:effectLst/></a:effectStyle>" * 3
    theme = (
        f'{XML}<a:theme xmlns:a="{A}" name="Mono"><a:themeElements>'
        f'<a:clrScheme name="Mono">{colours}</a:clrScheme><a:fontScheme name="Mono">'
        f"<a:majorFont>{font}</a:majorFont><a:minorFont>{font}</a:minorFont></a:fontScheme>"
        f'<a:fmtScheme name="Mono"><a:fillStyleLst>{fills}</a:fillStyleLst>'
        f"<a:lnStyleLst>{lines}</a:lnStyleLst><a:effectStyleLst>{effects}</a:effectStyleLst>"
        f"<a:bgFillStyleLst>{fills}</a:bgFillStyleLst></a:fmtScheme></a:themeElements></a:theme>"
    )

    numbers = range(1, len(slides) + 1)
    slide_ids = "".join(f'<p:sldId id="{255 + i}" r:id="rId{i + 2}"/>' for i in numbers)
    parts = [
        (
            "[Content_Types].xml",
            content_types(
                [
                    ("ppt/presentation.xml", "presentationml.presentation.main"),
                    ("ppt/slideMasters/slideMaster1.xml", "presentationml.slideMaster"),
                    ("ppt/slideLayouts/slideLayout1.xml", "presentationml.slideLayout"),
                    ("ppt/theme/theme1.xml", "theme"),
                ]
                + [
                    (f"ppt/slides/slide{i}.xml", "presentationml.slide")
                    for i in numbers
                ]
            ),
        ),
        ("_rels/.rels", relationships(("officeDocument", "ppt/presentation.xml"))),
        (
            "ppt/presentation.xml",
            f'{XML}<p:presentation {namespaces}><p:sldMasterIdLst><p:sldMasterId id="2147483648" '
            f'r:id="rId1"/></p:sldMasterIdLst><p:sldIdLst>{slide_ids}</p:sldIdLst>'
            '<p:sldSz cx="12192000" cy="6858000"/><p:notesSz cx="6858000" cy="9144000"/></p:presentation>',
        ),
        (
            "ppt/_rels/presentation.xml.rels",
            relationships(
                ("slideMaster", "slideMasters/slideMaster1.xml"),
                ("theme", "theme/theme1.xml"),
                *[("slide", f"slides/slide{i}.xml") for i in numbers],
            ),
        ),
        ("ppt/theme/theme1.xml", theme),
        (
            "ppt/slideMasters/slideMaster1.xml",
            f"{XML}<p:sldMaster {namespaces}><p:cSld><p:spTree>{tree_head}</p:spTree></p:cSld>"
            '<p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" '
            'accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" '
            'folHlink="folHlink"/><p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/>'
            "</p:sldLayoutIdLst></p:sldMaster>",
        ),
        (
            "ppt/slideMasters/_rels/slideMaster1.xml.rels",
            relationships(
                ("slideLayout", "../slideLayouts/slideLayout1.xml"),
                ("theme", "../theme/theme1.xml"),
            ),
        ),
        (
            "ppt/slideLayouts/slideLayout1.xml",
            f'{XML}<p:sldLayout {namespaces} type="blank"><p:cSld name="Blank"><p:spTree>{tree_head}'
            "</p:spTree></p:cSld></p:sldLayout>",
        ),
        (
            "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
            relationships(("slideMaster", "../slideMasters/slideMaster1.xml")),
        ),
    ]
    for i, slide in zip(numbers, slides):
        parts.append((f"ppt/slides/slide{i}.xml", slide))
        parts.append(
            (
                f"ppt/slides/_rels/slide{i}.xml.rels",
                relationships(("slideLayout", "../slideLayouts/slideLayout1.xml")),
            )
        )
    return make_zip(parts)


def samples():
    """(file name, MIME type, bytes), oldest first: the last one tops the home list."""
    return [
        ("repeat.py", "text/plain", REPEAT_PY.encode()),
        ("loops.c", "text/plain", LOOPS_C.encode()),
        ("Project brief.docx", CT + "wordprocessingml.document", make_docx()),
        ("Expenses.csv", "text/csv", EXPENSES.encode()),
        ("Workflow.md", "text/markdown", WORKFLOW.encode()),
        ("Meeting notes.odt", "application/vnd.oasis.opendocument.text", make_odt()),
        ("Inventory.kt", "application/octet-stream", INVENTORY_KT.encode()),
        ("Roadmap.pptx", CT + "presentationml.presentation", make_pptx()),
        (BOOK_TITLE + ".epub", "application/epub+zip", make_epub()),
        ("Garden plan.md", "text/markdown", GARDEN_PLAN.encode()),
        ("Tides.pdf", "application/pdf", make_pdf(TIDES)),
        ("Cheese.pdf", "application/pdf", make_pdf(CHEESE)),
    ]


def adb(*args, check=True, **kwargs):
    return subprocess.run(["adb", *args], check=check, **kwargs)


def sh(*args, check=True):
    """Runs one command in the device shell and returns its output."""
    result = adb("shell", shlex.join(args), check=check, stdout=subprocess.PIPE)
    return result.stdout.decode(errors="replace").strip()


def run_as(script):
    return sh("run-as", PKG, "sh", "-c", script)


def write_private(path, data):
    """Writes a file inside the debug app's data directory and confirms it arrived whole."""
    parent = shlex.quote(os.path.dirname(path))
    script = f"mkdir -p {parent} && cat > {shlex.quote(path)}"
    adb("exec-in", shlex.join(["run-as", PKG, "sh", "-c", script]), input=data)
    wait_until(
        lambda: (
            run_as(f"stat -c %s {shlex.quote(path)} 2>/dev/null || true")
            == str(len(data))
        ),
        f"{path} to be written",
    )


def wait_until(condition, what, timeout=30):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = condition()
        if value:
            return value
        time.sleep(0.15)
    raise RuntimeError(f"Timed out waiting for {what}")


class Device:
    """Pins everything that changes how a screenshot looks, and restores it on exit."""

    SETTINGS = {
        ("global", "window_animation_scale"): "0",
        ("global", "transition_animation_scale"): "0",
        ("global", "animator_duration_scale"): "0",
        ("global", "sysui_demo_allowed"): "1",
        ("system", "font_scale"): "1.0",
        ("system", "accelerometer_rotation"): "0",
        ("system", "user_rotation"): "0",
        ("secure", "show_ime_with_hard_keyboard"): "1",
    }

    def __enter__(self):
        self.saved = {key: sh("settings", "get", *key) for key in self.SETTINGS}
        self.size = re.search(r"Override size: (\S+)", sh("wm", "size"))
        self.density = re.search(r"Override density: (\S+)", sh("wm", "density"))
        night = re.search(
            r"Night mode: (\w+)", sh("cmd", "uimode", "night", check=False)
        )
        self.night = night.group(1) if night else None
        try:
            self.apply()
        except BaseException:
            self.__exit__(None, None, None)
            raise
        return self

    def apply(self):
        sh("input", "keyevent", "KEYCODE_WAKEUP")
        sh("wm", "dismiss-keyguard", check=False)
        for key, value in self.SETTINGS.items():
            sh("settings", "put", *key, value)
        sh("wm", "size", SIZE)
        sh("wm", "density", DENSITY)
        sh("cmd", "uimode", "night", "yes", check=False)
        time.sleep(2)
        self.demo("enter")
        self.demo("clock", hhmm="1200")
        self.demo("battery", level="100", plugged="false")
        self.demo("network", wifi="show", level="4")
        self.demo("network", mobile="hide")
        self.demo("notifications", visible="false")

    @staticmethod
    def demo(command, **extras):
        args = [
            "am",
            "broadcast",
            "-a",
            "com.android.systemui.demo",
            "-e",
            "command",
            command,
        ]
        for key, value in extras.items():
            args += ["-e", key, value]
        sh(*args)

    def __exit__(self, *_):
        steps = [
            lambda: self.demo("exit"),
            lambda: sh("am", "force-stop", PKG),
            lambda: sh("wm", "size", self.size.group(1) if self.size else "reset"),
            lambda: sh(
                "wm", "density", self.density.group(1) if self.density else "reset"
            ),
            lambda: sh("rm", "-rf", REMOTE),
        ]
        if self.night:
            steps.append(lambda: sh("cmd", "uimode", "night", self.night))
        for key, value in self.saved.items():
            if value == "null":
                steps.append(lambda key=key: sh("settings", "delete", *key))
            else:
                steps.append(
                    lambda key=key, value=value: sh("settings", "put", *key, value)
                )
        for step in steps:
            try:
                step()
            except subprocess.CalledProcessError as error:
                print(
                    f"warning: could not restore a device setting: {error}",
                    file=sys.stderr,
                )


def nodes():
    """Every element on screen, or an empty list while the UI is too busy to be read."""
    path = REMOTE + "/ui.xml"
    sh("uiautomator", "dump", path, check=False)
    text = adb("exec-out", "cat", path, check=False, stdout=subprocess.PIPE).stdout.decode(
        errors="replace"
    )
    try:
        return [node.attrib for node in ET.fromstring(text).iter("node")]
    except ET.ParseError:
        return []


def centre(node):
    left, top, right, bottom = map(int, re.findall(r"\d+", node["bounds"]))
    return (left + right) // 2, (top + bottom) // 2


def matching(screen, text=None, desc=None, starts=None, contains=None, cls=None):
    found = []
    for node in screen:
        label, description = node.get("text", ""), node.get("content-desc", "")
        if (
            (text is not None and label == text)
            or (cls is not None and node.get("class") == cls)
            or (desc is not None and description == desc)
            or (starts is not None and description.startswith(starts))
            or (contains is not None and (contains in label or contains in description))
        ):
            found.append(node)
    return found


def find(timeout=30, **query):
    return wait_until(lambda: matching(nodes(), **query), str(query), timeout)[0]


def tap_node(node):
    x, y = centre(node)
    sh("input", "tap", str(x), str(y))


def tap(**query):
    tap_node(find(**query))


def find_row(title):
    """Finds a library row, scrolling the list down if it is below the fold."""
    find(desc="Add files")
    for _ in range(8):
        screen = nodes()
        found = matching(screen, text=title)
        if found and centre(found[0])[1] < 2050:
            return found[0]
        sh("input", "swipe", "540", "1900", "540", "1000", "600")
        time.sleep(1)
    raise RuntimeError(f"No library row called {title!r}")


def launch_home():
    sh("am", "force-stop", PKG)
    sh(
        "am",
        "start",
        "-W",
        "-a",
        "android.intent.action.MAIN",
        "-c",
        "android.intent.category.LAUNCHER",
        "-f",
        "0x10008000",
        "-n",
        ACTIVITY,
    )
    find(desc="Add files")


def go_home():
    """Back closes the viewer and its sheets, which is far cheaper than a cold start."""
    for _ in range(4):
        screen = nodes()
        if matching(screen, desc="Add files"):
            return
        if not any(node.get("package") == PKG for node in screen):
            break
        sh("input", "keyevent", "KEYCODE_BACK")
    launch_home()


def open_document(title, settle=3):
    go_home()
    tap_node(find_row(title))
    find(desc="Back")
    time.sleep(settle)


def menu(item):
    tap(desc="More options")
    tap(text=item)


def keyboard_shown():
    return "mInputShown=true" in sh("dumpsys", "input_method", check=False)


def capture(name, folder):
    time.sleep(1.5)
    remote = f"{REMOTE}/{name}.png"
    sh("screencap", "-p", remote)
    adb("pull", remote, str(folder / f"{name}.png"), stdout=subprocess.DEVNULL)
    print(f"captured {name}.png")


def reset_app():
    """Leaves the app freshly installed, apart from the settings the screenshots need."""
    sh("am", "force-stop", PKG)
    sh("pm", "clear", PKG)
    prefs = (
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
        '<string name="theme_mode">DARK</string>\n'
        '<boolean name="autosave_external" value="true" />\n'
        '<boolean name="remember_position" value="false" />\n'
        '<boolean name="content_indexing" value="true" />\n'
        '<boolean name="notification_prompt_shown" value="true" />\n'
        "</map>\n"
    )
    write_private("shared_prefs/papyrus_settings.xml", prefs.encode())


def seed_library():
    for name, mime, data in samples():
        write_private(f"files/imports/seed/{name}", data)
        uri = f"content://{PKG}.fileprovider/imports/seed/{urllib.parse.quote(name)}"
        sh(
            "am",
            "start",
            "-W",
            "-f",
            "0x20000000",
            "-a",
            "android.intent.action.VIEW",
            "-d",
            uri,
            "-t",
            mime,
            "-n",
            ACTIVITY,
        )
        saved = f"files/imports/{name}"
        wait_until(
            lambda: (
                run_as(f"stat -c %s {shlex.quote(saved)} 2>/dev/null || true")
                == str(len(data))
            ),
            f"{name} to be saved to the library",
        )
        time.sleep(0.5)
        print(f"added {name}")


def star(title):
    row_y = centre(find_row(title))[1]
    buttons = matching(nodes(), desc="More options")
    tap_node(min(buttons, key=lambda node: abs(centre(node)[1] - row_y)))
    tap(text="Star")


def take_screenshots(folder):
    reset_app()
    launch_home()
    find(text="No documents yet")
    capture("home", folder)

    seed_library()
    go_home()
    star("Cheese.pdf")
    star("Inventory.kt")

    time.sleep(4)
    tap(starts="Sort:")
    tap(text="Code")
    find(contains="3 files")
    capture("filter", folder)

    launch_home()
    time.sleep(8)
    tap(cls="android.widget.EditText")
    wait_until(keyboard_shown, "the search keyboard")
    sh("input", "text", "moon")
    find(text="Tides.pdf")
    time.sleep(2)
    capture("search", folder)

    launch_home()
    open_document("Cheese.pdf")
    capture("pdf", folder)

    open_document("Garden plan.md")
    capture("md", folder)

    open_document(BOOK_TITLE + ".epub")
    menu("Find in file")
    find(desc="Close find")
    wait_until(keyboard_shown, "the find keyboard")
    sh("input", "text", "apple")
    find(text="1 of 4")
    tap(desc="Next match")
    find(text="2 of 4")
    if keyboard_shown():
        sh("input", "keyevent", "KEYCODE_BACK")
    capture("find", folder)

    open_document("Meeting notes.odt")
    menu("Read aloud")
    time.sleep(5)
    capture("tts", folder)
    screen = nodes()
    for error in (
        "No speech engine",
        "No voice is available",
        "Read aloud could not start",
        "Speech stopped unexpectedly",
    ):
        if matching(screen, contains=error):
            raise RuntimeError(f"Read aloud failed on this device: {error}")

    tap(desc="More options")
    if matching(nodes(), text="Stop read aloud"):
        tap(text="Stop read aloud")
    else:
        sh("input", "keyevent", "KEYCODE_BACK")

    open_document("Inventory.kt")
    menu("File info")
    find(text="URI")
    capture("info", folder)

    open_document("Roadmap.pptx", settle=6)
    capture("slides", folder)

    open_document("Workflow.md", settle=6)
    capture("diagram", folder)

    open_document("Expenses.csv")
    capture("table", folder)

    go_home()
    tap(desc="Settings")
    find(text="Appearance")
    capture("settings", folder)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument(
        "--no-build", action="store_true", help="install the APK that is already built"
    )
    parser.add_argument(
        "--samples", type=Path, help="only write the sample documents to this folder"
    )
    args = parser.parse_args()

    if args.samples:
        args.samples.mkdir(parents=True, exist_ok=True)
        for name, _, data in samples():
            (args.samples / name).write_bytes(data)
        return

    adb("get-state", stdout=subprocess.DEVNULL)
    started = time.monotonic()

    if not args.no_build:
        gradlew = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
        subprocess.run([str(gradlew), "assembleDebug"], cwd=ROOT, check=True)
    adb("install", "-r", str(APK))

    locale = sh("getprop", "persist.sys.locale") or sh("getprop", "ro.product.locale")
    if not locale.startswith("en"):
        raise RuntimeError(f"Set the device language to English (it is {locale!r})")

    with tempfile.TemporaryDirectory() as temp:
        folder = Path(temp)
        with Device():
            sh("mkdir", "-p", REMOTE)
            take_screenshots(folder)
        OUT.mkdir(parents=True, exist_ok=True)
        for name in NAMES:
            (OUT / f"{name}.png").write_bytes((folder / f"{name}.png").read_bytes())
    print(
        f"{len(NAMES)} screenshots written to {OUT.relative_to(ROOT)} "
        f"in {time.monotonic() - started:.0f}s"
    )


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        sys.exit(
            f"command failed ({error.returncode}): {shlex.join(map(str, error.cmd))}"
        )
    except (RuntimeError, FileNotFoundError) as error:
        sys.exit(f"error: {error}")
