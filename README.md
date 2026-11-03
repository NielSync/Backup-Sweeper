# Backup Sweeper

Backup folders grow without end: `backup_10272026.bkp`, `backup (1).json`, `backup (2).json`…
**Backup Sweeper** keeps them tidy — with **zero regular expressions to type**.

This is the native **Kotlin / Jetpack Compose** implementation of Backup Sweeper (Material 3,
dynamic color, dark mode, adaptive + themed launcher icons).

## How it works

1. **Grant storage access** — All files access on Android 11+ (the app guides you there),
   the classic write permission below.
2. **Pick a folder** — via the built-in folder browser (internal storage and SD cards).
3. **Select the two or three most recent backups** — the app compares their names and derives
   a regular expression for the whole scheme, plus the date format of any stamp in the name
   (e.g. `10272026` → `MMddyyyy`; day-first, year-first and separated stamps are detected too).
4. **Review the plan** — every match is ranked newest first with explicit KEEP/DELETE chips;
   nothing is deleted until you confirm.
5. **Sweep** — delete the older matches, or sweep all rules at once. Every swept file is kept
   as a copy in the app cache (History tab) so it can be restored with one tap.

Inferred patterns can be fine-tuned any time under **Advanced** (manual regex, case sensitivity,
capture group, date format, rule name). Settings can export and re-import all rules as JSON.

## Building

```bash
./gradlew assembleRelease
```

The debug build variant is disabled by design; release APKs are signed with the debug keystore
(for in-place updates on test devices). CI builds a release APK on every push — see
`.github/workflows/build-release.yml`.

## Testing

```bash
./gradlew testReleaseUnitTest
```

The engine (sweep planning, pattern inference, stamp parsing, undo history, config export) is
pure Kotlin and covered by the ported unit-test suite.
