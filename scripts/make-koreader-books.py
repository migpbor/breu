#!/usr/bin/env python3
"""Make the generated EPUBs of app/src/test/resources/koreader/Books. The same books are made every time.

Usage: scripts/make-koreader-books.py <folder>
"""

import struct
import sys
import zipfile
import zlib
from pathlib import Path

# File name, title, author, language, the words for chapter and paragraph, the gray of the cover, if it has one,
# and the number of chapters.
BOOKS = [
    ("Just started.epub", "Just started", "Ann Example", "en", "Chapter", "Paragraph", 40, 80),
    ("Memórias de um coração à toa.epub", "Memórias de um coração à toa", "Inês Conceição", "pt", "Capítulo", "Parágrafo", 80, 20),
    ("Last page.epub", "Last page", "Ann Example", "en", "Chapter", "Paragraph", 120, 20),
    ("Finished.epub", "Finished", "Ann Example", "en", "Chapter", "Paragraph", 160, 20),
    ("No progress.epub", "No progress", "Ann Example", "en", "Chapter", "Paragraph", 200, 20),
    ("Damaged progress.epub", "Damaged progress", "Ann Example", "en", "Chapter", "Paragraph", 220, 20),
    ("No cover.epub", "No cover", "Ann Example", "en", "Chapter", "Paragraph", None, 20),
]

CONTAINER = """<?xml version="1.0"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>"""


def png(gray, width=60, height=90):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    header = struct.pack(">IIBBBBB", width, height, 8, 0, 0, 0, 0)
    rows = (b"\0" + bytes([gray]) * width) * height
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b"")


def add(book, name, content, compression=zipfile.ZIP_DEFLATED):
    # A fixed date, so that the same book is made every time.
    entry = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
    entry.compress_type = compression
    book.writestr(entry, content)


def make(path, title, author, language, chapter, paragraph, gray, count):
    chapters = range(1, count + 1)
    with zipfile.ZipFile(path, "w") as book:
        add(book, "mimetype", "application/epub+zip", zipfile.ZIP_STORED)
        add(book, "META-INF/container.xml", CONTAINER)
        items = "".join(f'<item id="c{n}" href="c{n}.xhtml" media-type="application/xhtml+xml"/>' for n in chapters)
        cover = ""
        if gray is not None:
            items += '<item id="cover" href="cover.png" media-type="image/png"/>'
            cover = '<meta name="cover" content="cover"/>'
            add(book, "cover.png", png(gray))
        spine = "".join(f'<itemref idref="c{n}"/>' for n in chapters)
        add(book, "content.opf", f"""<?xml version="1.0" encoding="utf-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="id">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="id">breu-test-{path.name}</dc:identifier>
    <dc:title>{title}</dc:title><dc:creator>{author}</dc:creator><dc:language>{language}</dc:language>{cover}
  </metadata>
  <manifest>{items}</manifest>
  <spine>{spine}</spine>
</package>""")
        for n in chapters:
            text = "".join(f"<p>{paragraph} {n}.{p}. " + f"{title}. " * 12 + "</p>" for p in range(1, 31))
            add(book, f"c{n}.xhtml", f"""<?xml version="1.0" encoding="utf-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><head><title>{chapter} {n}</title></head>
<body><h1>{chapter} {n}</h1>{text}</body></html>""")


if len(sys.argv) != 2:
    sys.exit(__doc__)
folder = Path(sys.argv[1])
folder.mkdir(parents=True, exist_ok=True)
for file_name, *details in BOOKS:
    make(folder / file_name, *details)
