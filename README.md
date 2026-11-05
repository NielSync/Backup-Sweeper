# 🧹 Backup Sweeper

[![Build release APK](https://github.com/NielSync/Backup-Sweeper-Kotlin/actions/workflows/build-release.yml/badge.svg)](https://github.com/NielSync/Backup-Sweeper-Kotlin/actions/workflows/build-release.yml)
![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![API](https://img.shields.io/badge/API-24%2B-4285F4?logo=android&logoColor=white)

**Keep your backup folders tidy — without typing a single regular expression.**

Backup folders grow forever: `backup_10272026.bkp`, `backup (1).json`, `backup (2).json`…
Backup Sweeper figures out which files belong to the same backup scheme all by itself, shows
you exactly what will be deleted before anything happens, and sweeps the rest — safely,
offline, and always undoable.

---

## ✨ Features

- 🔍 **Zero-typing pattern detection** — pick two or three recent backups and the app derives
  the matching pattern *and* the date format automatically
- 👁️ **Preview before deleting** — every matched file ranked newest-first with clear
  **KEEP** / **DELETE** badges; nothing is removed without your confirmation
- ↩️ **Undo anything** — every swept file is kept as a private copy and restored with one tap
- 🗂️ **Multiple rules, one tap** — one rule per backup scheme, plus a sweep-all button
- 📅 **Date-aware ranking** — files are ordered by the date stamp in their names, so old
  backups can't hide behind freshly-touched timestamps
- 💾 **Portable configuration** — export all rules as a JSON file and restore them on any
  device in seconds
- 🎨 **Material You** — dynamic color from your wallpaper, dark mode, themed adaptive icon
- 🔒 **100% offline** — no internet permission, no accounts, no tracking. Your files never
  leave your phone.

## 🚀 Getting started

1. **Download** the latest APK from the
   [Actions page](https://github.com/NielSync/Backup-Sweeper-Kotlin/actions/workflows/build-release.yml)
   (open the most recent green run → *Artifacts* → `backup-sweeper-release-apk`)
2. **Install** it — allow installing from your browser/files if Android asks
3. **Grant *All files access*** — the app guides you straight to the right switch
4. **Add your first rule** — pick a folder, tap its two most recent backups, review, sweep ✅

**Requirements:** Android 7.0 (Nougat) or newer.

## 🧰 How it works

1. Choose the folder where your backups live
2. Tap the two or three most recent backup files
3. Backup Sweeper compares their names and infers the whole backup scheme —
   `backup (1).json` + `backup (10).json` → `backup (N).json`, and even
   date stamps like `10272026` → `MMddyyyy`
4. Every match is ranked newest first — the newest files stay, the rest are swept
5. Changed your mind? Restore any file from the History tab

Manual fine-tuning (custom regex, case sensitivity, capture group, date format) is available
under **Advanced** — but most people never need it.

## 🛠️ Tech stack

- [Kotlin](https://kotlinlang.org) ·
  [Jetpack Compose](https://developer.android.com/compose) ·
  [Material 3](https://m3.material.io)
- [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) — JSON rule backup
- [JUnit](https://junit.org) — the rule engine is pure Kotlin and fully unit-tested
