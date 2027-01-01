# :core-storage

Responsibility: pure-Kotlin file storage (no Android). Restructure P2-8, moved unchanged from `:app` (rebuild ADR-0001
L63: `core-storage` holds files, prefs and cache; the Android part is `:core-android-storage`).

- `SafeJsonFile` (package `dev.asfakul.yumeiro.data`, unchanged, so no caller changed an import): reads and writes the
  small JSON files that hold personal data (My List, online history, reading library, online downloads, inbox and the
  other stores: 28 write and 24 read call sites in `:app`).

API:
- `read(file, parse): Result<T>`: the file; if it can't be parsed, a leftover `<name>.tmp`; an unreadable file is kept
  as `<name>.bad` before the store starts empty. Never throws. `Result(value, recoveredFrom, keptBadCopy)`.
- `write(file, text)`: UTF-8 to a synced `<name>.tmp`, then renamed over the file (the old copy is never deleted first;
  if rename fails, a full copy replaces it, then the temp file is removed). Throws on failure (callers log it).
- `tmpOf(file)`, `badOf(file)` (`backup.Backup` and `profiles.ProfileData` skip these side files).
- Hook `:app` sets in `MTApplication.onCreate`, before the restore: `logger: ((String) -> Unit)?` =
  `data.SafeJsonFileLog::write` (Android's log, tag `SafeJsonFile`, and `DiagLog` STORAGE "saved file", each tried
  on its own, as before the move). Null: the notes are dropped; reads and writes work the same.

The contract: file names, bytes and side-file names are unchanged, so users' files survive the update.
`SafeJsonFileGoldenTest` pins the bytes, the recovery paths and the log lines; `SafeJsonFileModuleWiringTest` in `:app`
checks the hand-over.

Dependencies: none (Kotlin stdlib). Tests: JUnit 4.
