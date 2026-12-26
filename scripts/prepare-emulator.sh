#!/usr/bin/env bash
# Prepare a running emulator to try how Breu opens books: install KOReader from its GitHub release, give it access to
# the files, and put generated EPUBs in the folder Books. Can run again: KOReader keeps its data and the books are the same.
# Usage: scripts/prepare-emulator.sh emulator-<port>
set -euo pipefail

serial="${1:-}"
# Never a physical phone.
[[ "$serial" =~ ^emulator-[0-9]+$ ]] || { echo "usage: scripts/prepare-emulator.sh emulator-<port>" >&2; exit 2; }

version=v2026.07.1
# The arm64 build, because the emulator images of new Android versions run no 32-bit apps, and the x86 build is 32-bit.
apk="koreader-android-arm64-$version.apk"
package=org.koreader.launcher
adb="${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb"
downloads="${XDG_CACHE_HOME:-$HOME/.cache}/breu"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

sha256="$(curl -fsSL "https://api.github.com/repos/koreader/koreader/releases/tags/$version" |
  jq -r --arg name "$apk" '.assets[] | select(.name == $name) | .digest // "" | ltrimstr("sha256:")')"
[[ "$sha256" =~ ^[0-9a-f]{64}$ ]] || { echo "GitHub publishes no SHA-256 for $apk" >&2; exit 1; }

matches() { echo "$sha256  $1" | sha256sum --check --status; }
if [ ! -f "$downloads/$apk" ] || ! matches "$downloads/$apk"; then
  curl -fL --progress-bar -o "$work/$apk" "https://github.com/koreader/koreader/releases/download/$version/$apk"
  matches "$work/$apk" || { echo "$apk does not have the SHA-256 that GitHub publishes" >&2; exit 1; }
  mkdir -p "$downloads"
  mv "$work/$apk" "$downloads/$apk"
fi
echo "$apk has the SHA-256 that GitHub publishes: $sha256"

"$adb" -s "$serial" install -r "$downloads/$apk"
"$adb" -s "$serial" shell appops set --uid "$package" MANAGE_EXTERNAL_STORAGE allow

mkdir "$work/Books"
python3 - "$work/Books" <<'PYTHON'
import sys
import zipfile

CONTAINER = """<?xml version="1.0"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>"""

# File name, title, author, language, and the words for chapter and paragraph.
BOOKS = [
    ("Memórias de um coração à toa.epub", "Memórias de um coração à toa", "Inês Conceição", "pt", "Capítulo", "Parágrafo"),
    ("Plain book.epub", "Plain book", "Ann Example", "en", "Chapter", "Paragraph"),
]


def page(title, body):
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n<html xmlns="http://www.w3.org/1999/xhtml">'
        f"<head><title>{title}</title></head><body>{body}</body></html>"
    )


def add(book, name, text, compression=zipfile.ZIP_DEFLATED):
    # A fixed date, so that the same book is made every time.
    entry = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
    entry.compress_type = compression
    book.writestr(entry, text)


for file_name, title, author, language, chapter, paragraph in BOOKS:
    numbers = range(1, 21)
    with zipfile.ZipFile(f"{sys.argv[1]}/{file_name}", "w") as book:
        add(book, "mimetype", "application/epub+zip", zipfile.ZIP_STORED)
        add(book, "META-INF/container.xml", CONTAINER)
        items = "".join(f'<item id="c{n}" href="c{n}.xhtml" media-type="application/xhtml+xml"/>' for n in numbers)
        spine = "".join(f'<itemref idref="c{n}"/>' for n in numbers)
        points = "".join(
            f'<navPoint id="n{n}" playOrder="{n}"><navLabel><text>{chapter} {n}</text></navLabel>'
            f'<content src="c{n}.xhtml"/></navPoint>'
            for n in numbers
        )
        add(book, "content.opf", f"""<?xml version="1.0" encoding="utf-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="id">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="id">breu-test-{file_name}</dc:identifier>
    <dc:title>{title}</dc:title><dc:creator>{author}</dc:creator><dc:language>{language}</dc:language>
  </metadata>
  <manifest><item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>{items}</manifest>
  <spine toc="ncx">{spine}</spine>
</package>""")
        add(book, "toc.ncx", f"""<?xml version="1.0" encoding="utf-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
  <head/><docTitle><text>{title}</text></docTitle><navMap>{points}</navMap>
</ncx>""")
        for n in numbers:
            body = "".join(f"<p>{paragraph} {n}.{p}. " + f"{title}. " * 12 + "</p>" for p in range(1, 31))
            add(book, f"c{n}.xhtml", page(f"{chapter} {n}", f"<h1>{chapter} {n}</h1>{body}"))
PYTHON

"$adb" -s "$serial" shell mkdir -p /sdcard/Books
"$adb" -s "$serial" push "$work/Books/." /sdcard/Books/
echo "KOReader and the test books are on $serial."
