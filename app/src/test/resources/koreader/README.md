# KOReader test files

What KOReader leaves on a phone, for the tests: its settings and history, and a folder of books with their progress files. On the device, `settings.reader.lua` and `history.lua` are in `/storage/emulated/0/koreader` and the books in `/storage/emulated/0/Books`.

- **KOReader:** v2026.07.1 for arm64, from its GitHub release, on an Android 37 emulator on 2026-12-26. Nothing comes from a real phone, and nothing had to be built from KOReader’s source.
- **Books:** made by `scripts/make-koreader-books.py`, which makes the same files every time.

| File | Written by | How |
| --- | --- | --- |
| `settings.reader.lua` | KOReader | The line with `device_id` was removed by hand. No account was ever set up |
| `history.lua` | KOReader | Unchanged. The last entry is KOReader’s own guide, which it opens on its first start and is not in this folder |
| `Books/Just started.sdr` | KOReader | Left at page 1 of 240: 0.4% |
| `Books/Memórias de um coração à toa.sdr` | KOReader | Left at page 56 of 120: 46.7%. Opened last, so it is the current book |
| `Books/Last page.sdr` | KOReader | Left at page 60 of 60: 100%, but not marked as finished |
| `Books/Finished.sdr` | KOReader | Page 60 of 60, then “Mark as finished” in KOReader: status `complete` |
| `Books/No cover.sdr` | KOReader | Left at page 9 of 60: 15%. The EPUB has no cover |
| `Books/No progress.epub` | Script | Opened in KOReader, so it is in the history. Its `.sdr` folder was then left out by hand |
| `Books/Damaged progress.sdr` | KOReader, then by hand | Cut after 1500 bytes, as if the phone had turned off while saving |

## Make them again

1. Start an emulator and run `scripts/prepare-emulator.sh emulator-<port>`.
2. Run `scripts/make-koreader-books.py app/src/test/resources/koreader/Books` and copy the books to `/sdcard/Books`.
3. Read each book in KOReader to the page above, the current one last, and press Home so that KOReader saves.
4. Copy the files here and repeat the changes made by hand. `KoreaderFixturesTest` fails if an account, password, key or device id is left.
