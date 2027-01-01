# QSL Card Recorder

A **QSL card album and QSO log companion** for amateur radio operators. Keep callsigns, UTC dates/times, bands, modes, frequencies, RST reports, grid locators and photos of both card sides — and track which cards you still need to mail and which reply cards you are waiting for.

English | [简体中文](README.md)

[![Release](https://img.shields.io/badge/Release-2.4-blue)](https://github.com/laowangbenzun/QSL-card-recorder/releases/tag/v2.4) [![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-green)](https://github.com/laowangbenzun/QSL-card-recorder/releases/latest) [![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

- **Private local data & minimal permissions**: all business records stay in private app storage. Exactly **two** permissions are declared: `INTERNET` (only for opt-in AI voice logging, the Hitokoto quote line and the software update check) and `RECORD_AUDIO` (only while you actively record voice). No camera, storage, contacts or location permissions; no accounts, ads or third-party analytics SDKs.
- **Separate incoming & outgoing + dedicated QSO log tab**: links cards by **the same individual QSO**, never by blindly merging a callsign, plus a 4th bottom tab **QSO (通联)** for standalone contact logging.
- **AI voice QSO logging (optional network)**: push-to-talk voice capsule or long-press Volume Down raw-audio recording. DeepSeek ASR + LLM with a station-callsign-aware prompt fills callsign, RST, frequency/band, mode, grid, QTH, rig, antenna, power and notes, with local-call near-duplicate protection and radio-model homophone correction.
- **Multi-QSO cards (合卡)**: one physical QSL card can confirm multiple QSOs (`合卡×N`). Status is managed per physical card; ADIF export expands each QSO into its own record.
- **Standard ADIF import / export & offline confirmation sync**: ADIF 3.1.4 (`.adi`) interchange with Log4OM, HRD and N1MM+, plus offline LoTW / eQSL confirmed-QSO reconciliation.
- **Safe backup & restore**: one zip carries cards, extra QSO details, QSO log and photos, with validation, automatic pre-import safety backup and transactional rollback. Backward compatible with 1.0 / 1.0.1 / 2.0 backups.
- **HyperOS 4-inspired frosted-glass UI**: independent dark-mode switch (system / light / dark), horizontal swipe across four tabs, spring-driven motion and real backdrop blur.

> **Note on UI language:** the app's user interface is currently **Chinese** (Simplified). Menu names below include the Chinese labels in parentheses so you can find them on screen.

**Latest stable release: 2.4 (versionCode 51)** → [Download QSL Card Recorder 2.4](https://github.com/laowangbenzun/QSL-card-recorder/releases/tag/v2.4) (file: `QSL-Card-Recorder-2.4.apk`, plus `.sha256` checksum) ｜ [All releases](../../releases) ｜ [Changelog (中文)](CHANGELOG.md)

## What's new in 2.4

- **Software update check**: enabled by default and queries GitHub's public latest-release endpoint at most once every 24 hours per launch. It only fetches the version, release notes and download link — never your callsign, logs or device identifiers — and never downloads or installs automatically. A new version opens a dialog with current/latest versions, release notes and APK/release-page links; choosing Later won't nag again the same day. **Settings → 软件更新** can turn automatic checks off while keeping manual checks available.
- **AI voice logging fixes**: qualitative power phrases such as 「高功率发射」 (high-power transmit) with no explicit wattage are now kept in the notes instead of being dropped or forced into the power field; explicit numeric power is still stored normally, QRP never gets an invented number, and frequency/RST/report values are not mistaken for power. Thinking-mode `max_tokens` rises to 8192 / 16384 (380 when thinking is off); on a `length` truncation the request retries once with a doubled budget (capped at 32768) before falling back to local rules with a clear explanation.
- **Cleaner Settings hints**: long startup/input explanations under Hitokoto and the inline callsign keyboard are collapsed into an exclamation icon beside the switches; tapping opens the full Startup & Input Help via dialog. A dedicated Software Update section keeps the page tidy without changing any switch or network logic.
- **Agreement v6 & minimal permissions**: the User Agreement and Privacy Policy move to v6 and disclose the update check's network use and data scope — it only reads the public GitHub release endpoint and never reads or uploads your callsign, logs or device identifiers. The app still declares exactly two permissions: network and microphone.
- **Version and docs sync**: Welcome, the Settings banner, About's 2.4 highlights button, the About changelog, ADIF `PROGRAMVERSION` and the network User-Agent all move to 2.4; `versionName = 2.4`, `versionCode = 51`, same official certificate as previous releases so installation overwrites directly with all data kept.

> Upgrading from official 2.3 (versionCode 50) to 2.4 (versionCode 51) shows the **2.4 Welcome screen** automatically once after agreement confirmation. Reopen it anytime via the banner at the top of Settings or **About (关于) → 2.4 新特性一览**.

## What it solves

Once paper QSL cards pile up, the usual questions are: whose reply has not arrived yet, which card has already been mailed, which cards are still not photographed, how to record one card that confirms several QSOs, and how to move QSO logs between your phone and desktop logger. This app brings them together:

- **Incoming (来卡)**: cards others sent you — photos and contact fields
- **Outgoing (去卡)**: cards you mail — tracked as To send / Awaiting reply / Replied
- **Linked per QSO, not per callsign**: multiple contacts with the same station on different days or bands stay independent

## Quick start

### Install

Download the release APK from [Releases](../../releases). The recommended current build is **[QSL 卡片记录 2.4](https://github.com/laowangbenzun/QSL-card-recorder/releases/tag/v2.4)** (`QSL-Card-Recorder-2.4.apk`). Building from source locally produces `build/QSL卡片记录-<version>.apk`.

- **Requirement**: Android 7.0 (API 24) or newer.
- **Upgrading from an official 1.0 / 1.0.1 / 2.0 / 2.3 release**: signed with the same official certificate, so 2.4 installs directly over them without data loss (cards, photos and QSO logs are kept).
- **Debug-signed test builds vs official builds**: test APKs built with a local debug keystore cannot directly overwrite an official-signed install (or vice versa). Export a backup zip first, uninstall, install the new APK and import the zip.
- **Agreement**: first launch requires accepting the User Agreement & Privacy Policy. After the agreement version rises to v6 (software update check disclosure), existing users re-confirm once. Later you can read it anytime via **Settings (设置) → Other (其他) → 用户协议与隐私政策** without changing consent, or revoke it via **撤回同意用户协议**.
- **Uninstall wipes data**: all records live in private app storage; export a backup before uninstalling.

### Four tabs (swipeable left/right)

The bottom bar has **Incoming (来卡)**, **Outgoing (去卡)**, **QSO (通联)** and **Settings (设置)**. Switch by tapping a tab or swiping horizontally across the page content.

| Tab | Purpose |
| --- | --- |
| Incoming (来卡) | Received cards: photos, QSO fields, extra QSO details |
| Outgoing (去卡) | Mailing checklist: To send / Awaiting reply / Replied, 30-day reminder |
| QSO (通联) | Standalone QSO log & quick entry (AI voice logging, Volume-key PTT), Hitokoto quote line |
| Settings (设置) | 2.4 highlights banner, software updates (auto-check toggle & manual check), theme & Hitokoto toggle, QSO & card defaults, default launch tab, AI voice settings (prompt, thinking effort, voice history, DeepSeek key), inline keyboard toggle, backup & ADIF, runtime logs, agreement, about |

### Adding an incoming card & linkage rules

Tap **+** at the bottom right, fill in callsign, UTC date, UTC time, band/frequency, mode, RST, etc., add front/back photos if you like, and tap **Save (保存)** at the top right. A **"保存成功" (Saved successfully)** Toast is shown.

Saving a **new** incoming card — or adding a **front photo** to an existing one that previously had none — links to the outgoing list strictly by **"the same QSO"**:

```mermaid
flowchart TD
    A["Save new incoming card / add front photo"] --> B{"Matching QSO already in Outgoing?"}
    B -- "Unreplied outgoing for this QSO" --> C["Mark that outgoing card Replied (keep original sent time)"]
    B -- "Already recorded and replied" --> D["Do not create a duplicate"]
    B -- "No outgoing record for this QSO" --> E["Create a separate To-send outgoing card with full QSO fields & extra details"]
```

Key rules (different from the old 1.0 behavior):

- **What counts as "the same QSO" (`isSameQso`)**: same callsign (case-insensitive) **and** (if both specify a band, bands match) **and** (if both specify UTC time, UTC instants differ by **30 minutes or less**; if either lacks UTC time, UTC dates must be the same). Matching checks both the card's primary QSO and its extra QSO details.
- **No broad callsign merging**: two contacts with the same callsign on different dates, far-apart times (>30 min when times are given), or different bands are treated as separate QSOs and never disturb each other.
- **No reverse linkage**: manually marking an outgoing card Replied does not modify the incoming card.
- **ADIF import never auto-creates the other direction**: bulk-importing logs will not spawn empty outgoing cards from incoming QSOs.

### Card fields

| Field | Notes |
| --- | --- |
| Callsign | Uppercased on save (suffixes like `/P`, `/M` supported); multiple cards per callsign allowed |
| QSO date (UTC) | Calendar picker, stored as UTC calendar date |
| UTC time | `HH:mm` 24-hour format; blank means unknown — **never defaults to `00:00`**; detail view shows a local-time hint |
| Band / frequency | Frequency in MHz (e.g. `14.270`), optional. **Frequency → band auto-linking** recognizes ham bands as you type and re-syncs on save; band can also be edited manually |
| Mode / submode | Mode picked from list or custom (SSB, CW, FT8, RTTY…); submode stores detail (e.g. USB / LSB). In ADIF, `USB`/`LSB` are normalized to `MODE=SSB` + `SUBMODE` |
| RST sent / received | Signal reports such as `59` (phone), `599` (CW) or `-12` (FT8) |
| Grid (theirs) | Maidenhead locator, **4 / 6 / 8 characters** (e.g. `OL23`, `OL23AB`), uppercased and validated |
| QTH | Free-text location of the other station |
| My callsign / my grid | Station callsign used for this QSO (e.g. `BH6TJU`, `BH6TJU/P` portable) and my grid, handy for portable/multi-call operation and ADIF export |
| TX power | Watts, positive number (e.g. `5`, `50`), optional |
| Category | `OUR QSL`, `YOUR QSL`, `SWL REPORT`, `EYEBALL QSO`, custom or blank |
| Contact | Type (phone / WeChat / QQ / email / other) plus value |
| Notes | Free text (card style, reply status, story); exported to ADIF `COMMENT` |
| Photos | Front and back photos, compressed to 1600 px long edge and stored privately |

### Multi-QSO cards (one card confirming several QSOs)

When one physical card confirms several QSOs (or your outgoing reply confirms theirs), keep them in **one combined card**:

- **Structure**: the card row stores the 1st (primary) QSO; extra confirmed QSOs (band, mode, submode, frequency, date, UTC time, RSTs, grid, power) are stored in the `card_qsos` child table. The list shows a **`合卡×N`** badge.
- **Filtering**: band and mode filters match cards whose primary QSO **or any extra detail** matches.
- **State per physical card**: outgoing reply status and sent timestamp belong to the whole physical card (noted on the detail screen).
- **Full ADIF fidelity**: exporting ADIF writes the primary QSO and every extra detail as **separate `<EOR>` records**.

Two ways to create them:

1. **Edit details directly**: open Create / Edit Card and use **"其它确认的通联（多 QSO 合卡）"** to add, edit or remove QSO #2..N.
2. **Batch merge on the main screen**: enter multi-select (long-press or "多选"), select at least **2 cards with the same callsign and the same direction**, then pick **"合并为合卡（同呼号同方向）"**:
   - Only same-callsign, same-direction cards (all incoming or all outgoing) can be merged.
   - The primary card keeps its ID, primary QSO and photos; if it lacks a front or back photo, a non-empty one from another card is borrowed.
   - Other cards' primary QSOs and extra details are appended (deduplicated) into the primary card's extra details, and their old rows are deleted inside one transaction.
   - When merging outgoing cards: `sent` and `done` flags are OR-ed together, and the **earliest** sent timestamp is kept so the 30-day reminder clock never resets.
   - **Strict photo safety**: if any other card holds a photo that would not remain referenced after the merge ("different photo"), the whole merge **aborts and rolls back inside the transaction** with a prompt to consolidate photos first — no photo is silently lost.

### ADIF import & export

Found under **Settings (设置) → Data (数据)**:

- **Export ADIF（导出 ADIF，.adi）**
  - Scope: `全部卡片（来卡 + 去卡）` (All), `仅来卡` (Incoming only), or `仅去卡` (Outgoing only).
  - Saves via Android's Storage Access Framework (`ACTION_CREATE_DOCUMENT`) as standard **ADIF 3.1.4** (`ADIF_VER=3.1.4`, `PROGRAMID=QSLCardRecorder`, `PROGRAMVERSION=2.4`), ready to import into **Log4OM, HRD, N1MM+**, etc.
  - Field mapping: `CALL`, `QSO_DATE` (`yyyyMMdd`), `TIME_ON` (`HHmm`), `BAND`, `FREQ`, `MODE` / `SUBMODE` (`USB`/`LSB` → `MODE=SSB` + `SUBMODE`), `RST_SENT`, `RST_RCVD`, `GRIDSQUARE`, `MY_GRIDSQUARE`, `QTH`, `MY_CALLSIGN` (station callsign tag written by this app), `TX_PWR`, `MY_RIG` (rig), `MY_ANTENNA` (antenna), `COMMENT`; import also accepts `RIG` / `ANTENNA` aliases.
  - QSL states use the paper-card medium (`QSL_*_VIA=CARD`): received incoming card → `QSL_RCVD=Y`; replied outgoing card → `QSL_RCVD=Y`; mailed outgoing card → `QSL_SENT=Y` plus `QSLSDATE`; unmailed → `QSL_SENT=Q`. An app-specific tag `APP_QSLCR_CARDTYPE` (`IN`/`OUT`) also records direction.
  - Multi-QSO cards expand to individual `<EOR>` records. Records without UTC time are kept and counted in a post-export notice.
- **Import ADIF（导入 ADIF，.adi / .adif）**
  - Parses first and shows a preview summary (including how many malformed records were ignored), then offers three radio options:
    1. **Auto by QSL flags (default)**: `QSL_RCVD=Y` → incoming; `QSL_SENT=Y` or `Q` → outgoing; records with no QSL flag are skipped.
    2. **All as incoming cards**.
    3. **All as outgoing cards**: `QSL_SENT=Y` → mailed, `QSL_RCVD=Y` → replied, everything else → To send.
  - **Deduplication & safety**: records are matched only by the **same-QSO rule** above (against both primary and extra QSOs). Existing cards are **only filled where fields are empty** — **no merging by callsign, never overwrites photos or sent timestamps, never reverts a replied card back to unreplied, and never creates cards in the opposite direction**. If `MY_CALLSIGN` or `MY_GRIDSQUARE` is absent, your configured default station callsign / grid from Settings is filled in. Everything runs in a single SQLite transaction.

### Sending and replies

Outgoing cards have three states, changed by tapping a card or through batch mode:

| State (中文界面) | Meaning |
| --- | --- |
| 待寄出 (To send) | Not mailed yet (and reply not received) |
| 待回卡 (Awaiting reply) | Mailed, waiting for the reply card |
| 已回卡 (Replied) | Reply card received |

If an outgoing card stays unreplied for 30 days after mailing, the app reminds you once per day on launch (anchored to the exact `sent_at` timestamp).

### Search, filters, batch

- Search covers callsign, notes and category. **When the soft keyboard hides and the search field no longer has focus, search mode exits automatically.**
- Filters cover band, mode, category and status, listing only values present in the current tab (band/mode filters include extra QSO details).
- Sort by date ascending / descending or callsign.
- Batch mode (long-press or "多选"): select all, **merge into multi-QSO card**, change category, change status (outgoing only), delete.

### Theme, viewer & visual polish

- **Dark-mode switch**: **Settings (设置) → Appearance (外观)** offers System / Light / Dark segmented controls, persisted and applied with a smooth refresh while staying on the same settings scroll position.
- **Frosted glass & motion**: low-resolution off-screen real Gaussian backdrop blur, ambient breathing light pool, damped touch light tracking and spring animations.
- **Full-screen viewer details**: tap a photo in card details to view full-screen, then tap the **ⓘ** button at the top right to open **图片详情 (Image details)** — file name, dimensions in pixels (with megapixel count), file size, image format, aspect ratio and linked card fields. Multi-photo entries show `index / total` in the dialog title.

### Backup and restore

In **Settings (设置) → Data (数据)**, **Export backup (导出备份)** writes a zip to a location you choose via SAF. **Import backup (导入备份)** is an overwrite restore guarded by a confirmation dialog. Separate entries exist for automatic backup and exporting the last pre-import safety copy.

Restore protects existing data in three steps:

1. **Extract and validate first**: checks zip integrity, CSV headers (`callsign` required), blank callsigns, duplicate record IDs, extra-QSO references, path safety and size limits. Invalid backups abort before touching anything.
2. **Automatic safety backup**: if you currently have cards, everything is first exported to `files/safety-backup/last-import-safety.zip`. If that fails, import is cancelled. After a successful import you can export this pre-import snapshot separately.
3. **Atomic swap with rollback**: the current photo directory is renamed aside before new photos are written and all cards plus extra QSO details are written in one SQLite transaction. Any failure rolls back both database and photo directory.

Empty backups (0 cards) are rejected to prevent accidental wiping.

## Data location, permissions & privacy

All business data lives in the app's private directory (`/data/data/com.laowangbenzun.qslcard/`) and is deleted on uninstall:

- `databases/qsl.db`: `cards` table, `card_qsos` extra-details table and standalone `qsos` log table
- `files/cards/`: full-size photos (1600 px long edge on import)
- `files/safety-backup/last-import-safety.zip`: most recent pre-import safety backup (one copy, not re-packed into normal backups)
- `files/crash-log.txt`: crash log (capped at 512 KB with truncation)
- `cache/thumbs/`: list thumbnail cache

If external app-specific storage is available (`Android/data/com.laowangbenzun.qslcard/files/`), a second copy of the crash log is written to `crash-log.txt` there as well. **Clearing logs in Settings → Other → Runtime logs (设置 → 其他 → 运行日志 → 清空日志) deletes both copies.** Logs contain only exception stack traces, app state and device brand/model/Android version — never uploaded anywhere.

**Which permissions are declared, and why do photos, file picking and saving to album need none?**

- Only `INTERNET` (for user-initiated AI voice logging, the Hitokoto line, and the default-on software update check that can be disabled in Settings) and `RECORD_AUDIO` (only while you actively hold to talk or long-press volume PTT) are declared. **No** `CAMERA` or `READ/WRITE_EXTERNAL_STORAGE` permissions are declared, and `allowBackup="false"` blocks ADB backup extraction of private data. Raw audio is processed in memory and never saved as a file.
- **Software update check**: enabled by default and requests GitHub's public latest-release endpoint `https://api.github.com/repos/laowangbenzun/QSL-card-recorder/releases/latest` at most once every 24 hours. It only fetches the latest release version, notes and download link for local version comparison; the request carries no callsign, QSO log, card, location or device identifier. **Settings → 软件更新** can disable automatic checks (manual checks stay available); a new version only shows notes and APK/release-page links, never an automatic download or install.
- **Camera**: uses a system camera intent. On **Android 10 (API 29)+** you can shoot directly inside the app flow: the temporary public-gallery file is imported into private storage and its temporary original is cleaned up afterwards (in the rare case the process is force-killed mid-import, an un-imported temporary photo could remain in the gallery for manual deletion). On **Android 7.0–9.0 (API 24–28)**, take the picture with your system camera app first, then pick it from the album inside the app.
- **Picking images / exporting files / Save to album**: picking and exporting use Android's Storage Access Framework (`ACTION_GET_CONTENT` / `ACTION_CREATE_DOCUMENT`) for the single file you choose. **Save to album** writes via `MediaStore` to `Pictures/QSL卡片` without permission on Android 10+, and falls back to the system save-as dialog on Android 7–9 — no broad storage permission required.

### Backup zip layout & CSV columns

```
qsl-backup-xxxxxxxx-xxxxxx.zip
├── qsl-cards.csv        # main card table (UTF-8 with BOM, opens in Excel)
├── extra_qsos.csv       # multi-QSO extra details (UTF-8 with BOM)
├── qsos.csv             # standalone QSO log (preserved if absent when restoring older backups)
└── photos/
    ├── 12-front.jpg
    └── 12-back.jpg
```

`qsl-cards.csv` has **28 columns** (read by column name):

```
id,callsign,type,category,contact_type,contact,date,band,mode,freq,status,notes,front,back,created,updated,sent_at,time_on,rst_sent,rst_rcvd,gridsquare,qth,my_callsign,my_grid,submode,power,rig,antenna
```

`extra_qsos.csv` has **13 columns**:

```
card_id,band,mode,submode,freq,date,time_on,rst_sent,rst_rcvd,grid,power,rig,antenna
```

- `extra_qsos.csv` links to `qsl-cards.csv` via `card_id` → `id`; `qsos.csv` stores the standalone QSO log entries.
- `rig` and `antenna` hold rig name and antenna name; `power` is TX power in watts.
- `status` applies only to outgoing cards (待寄出 / 待回卡 / 已回卡); `sent_at` is the sent timestamp in epoch milliseconds.
- `front` / `back` are relative names inside `photos/` (blank when absent). Legacy 1.0 absolute paths also work by falling back to `<id>-front.jpg` / `<id>-back.jpg`.
- **Backward compatibility**: 1.0 / 1.0.1 / 2.0 backups missing `qsos.csv` keep your existing local QSO log (with dangling card links cleared); backups missing `extra_qsos.csv` or newer columns also import normally — missing fields default to blank. Grid strings are normalized on import.

## Building from source

The repository does **not** use Gradle. It was originally built on an Android phone running Ubuntu (proot, arm64) with `aapt + javac + d8 + zipalign + apksigner`, and `build.sh` is the complete pipeline. It also runs on regular Linux desktops or servers.

### Requirements

- Linux (x86_64 or arm64), JDK 17
- `aapt`, `zipalign`, `apksigner` (on `PATH` or inside Android SDK `build-tools`)
- Android SDK API 34 `android.jar`, plus `r8.jar` or `d8.jar` from `build-tools`

Paths can be overridden with environment variables:

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
# Or set individually: QSL_ANDROID_JAR=... QSL_R8_JAR=... ./build.sh
```

### Get the source

```bash
git clone https://github.com/laowangbenzun/QSL-card-recorder.git
cd QSL-card-recorder
```

### Build

```bash
./build.sh
```

Output: `build/QSL卡片记录-<version>.apk` (e.g. `build/QSL卡片记录-2.4.apk`), along with a `.sha256` checksum file.

### Signing

The script **does not hard-code passwords**. Provide the password via an environment variable or a local properties file:

Option 1 — environment variable (recommended):

```bash
QSL_KS_PASS=your-keystore-password ./build.sh
# Optional overrides: QSL_KS_PATH (default keystore/release.jks), QSL_KS_ALIAS (default qslcard), QSL_KEY_PASS
```

Option 2 — `keystore/keystore.properties` (`keystore/` is git-ignored):

```properties
storeFile=keystore/release.jks
keyAlias=qslcard
storePassword=your-keystore-password
keyPassword=your-key-password
```

Signing rules:

- If `keystore/release.jks` exists but **no password is provided**, the script exits with an error rather than silently falling back to a debug signature.
- Only when `release.jks` is absent (or `QSL_DEBUG=1` is set) does it use a fixed local debug keystore `keystore/debug.keystore`, which is generated once and reused so consecutive test builds can overwrite each other.
- Official updates require signing with the exact same `release.jks` used by the installed version.

### Constraints

- Compiled with `-source 8 -target 8`; Android's `android.jar` has no `LambdaMetafactory`, so **do not use lambdas** in app code — use anonymous inner classes.
- `aapt` is v1 and reads resource tables up to API 34; verify resource compilation before trying newer `android.jar` files.
- New Activities must be declared in `AndroidManifest.xml`; `build.sh` step 0 checks this.

### Running tests

`tests/` contains **JUnit4 + Robolectric** tests (no phone required; runs real SQLite, `Backup`, `AdifIO` and Activity code). Currently **226 tests** across eleven suites:

- `BackupDbTest` — database, backup import/export safety and rollback
- `ActivitySmokeTest` — Activity lifecycles, UI rendering, agreement view-only mode and About page
- `QsoToolsTest` — band/frequency linking, UTC time and grid normalization
- `AdifIOTest` — ADIF parsing, deduplicated import merge and export field mapping
- `MultiQsoCardTest` — multi-QSO cards, same-QSO linkage and photo-safe batch merge
- `HyperUiMotionTest` — theme switching, motion/glass state, compliance texts and release-only changelog
- `Round29GearPowerTest` — rig, antenna and power fields end-to-end plus AI prompt sync
- `Round30HitokotoTest` — default-on Hitokoto quote, agreement v6, settings toggle and info-dot explanation dialog
- `Round31UxMotionTest` — multi-select Back, album save, About credit and release permission guards
- `Round32VoiceFixesTest` — qualitative power kept in notes, thinking-budget tokens and truncation retry
- `Round33UpdateTest` — update version parsing, 24-hour throttle and master switch, settings entry, dialog/link safety and startup auto-check

Run with:

```bash
./tests/run-tests.sh
```

Requires JDK 17+, Maven (`mvn`) and `aapt`; downloads test dependencies on first run. Behind an HTTPS-intercepting proxy, point `JAVA_TOOL_OPTIONS` / `MAVEN_OPTS` to your system CA truststore.

## Project layout

```
AndroidManifest.xml            # manifest (versionCode 51 / 2.4, only INTERNET & RECORD_AUDIO permissions)
build.sh                       # full build (aapt → javac → d8 → package → align → sign)
CHANGELOG.md                   # release-only changelog
CHANGELOG-TEST.md              # archived development test-build changelogs
LICENSE                        # GNU GPL v3.0
res/                           # icons, animations, interpolators, night resources, styles
tests/                         # JUnit4 + Robolectric tests and runner
src/com/laowangbenzun/qslcard/
├── MainActivity.java          # four tabs (incoming/outgoing/QSO/settings) + horizontal swipe, search/filter, batch & merge, ADIF callbacks
├── EditCardActivity.java      # create/edit card, extra QSO editor, photo import, freq-band & same-QSO linkage
├── CardDetailActivity.java    # card details and multi-QSO detail list
├── ImageViewerActivity.java   # full-screen viewer with Image details sheet, folder path and Save to album
├── ZoomImageView.java         # pinch zoom and pan
├── WelcomeActivity.java       # 2.4 release welcome screen
├── AboutActivity.java         # About page (version, author, GPL, 2.4 highlights, release changelog)
├── AgreementActivity.java     # User Agreement & Privacy Policy (consent or view-only mode)
├── Consent.java               # agreement consent state and version (VERSION = 6)
├── LogActivity.java           # runtime/crash log viewer, copy and dual-location clear
├── SettingsPanel.java         # Settings: software updates, theme & Hitokoto, defaults & launch tab, AI voice, keyboard, backup & ADIF, agreement, about
├── UpdateClient.java          # GitHub release endpoint, version parsing/comparison and injectable HTTPS transport
├── UpdateManager.java         # automatic/manual check scheduling, consent & switch, 24-hour throttle and test hooks
├── UpdateUi.java              # new-version dialog, release notes and safe http/https link opening
├── QslDb.java                 # SQLite database, migrations, same-QSO matching & transactional merge
├── QslCard.java               # card model with extended QSO fields
├── QsoItem.java               # extra QSO detail model (#2..N on a card)
├── Backup.java                # zip backup export / validation / safety backup / atomic restore
├── Adif.java                  # ADIF 3.1.4 parser & serializer, field mapping
├── AdifIO.java                # ADIF file IO, import preview/dedup merge and export summary
├── QsoTime.java               # UTC time parsing, normalization, epoch math and local-time hint
├── BandPlan.java              # ham band plan and frequency ↔ band helpers
├── GridLocator.java           # Maidenhead locator validation (4/6/8 chars) and normalization
├── Modes.java / Defaults.java # mode list and new-card defaults (default station call/grid)
├── ImageStore.java            # photo compression, storage and temporary gallery cleanup
├── ThumbLoader.java           # list thumbnail cache
├── ExifReader.java            # photo EXIF orientation
├── ThemeMode.java             # in-app dark mode preference (system / light / dark)
├── BasePage.java              # base activity injecting dark mode and touch ambient-light follow
├── Palette.java               # HyperOS 4 frosted-glass color tokens
├── GlassDrawable.java         # frosted glass background drawable (highlights, stroke, shadow)
├── BackdropBlur.java          # off-screen real Gaussian backdrop blur sampler
├── AuroraBackdrop.java        # ambient color light pool and touch light flow background
├── Motion.java                # spring physics and global motion engine
├── Ui.java                    # UI builders, glass cards, segmented controls and dialogs
├── IconDrawable.java          # pure-code vector line icons
├── CheckDotView.java          # path-drawn checkmark selection dot (no font glyph needed)
├── WaveAccentView.java        # radio wave themed decorations and empty-state emblem
├── QslApp.java                # Application class, crash logging with 512 KB cap
└── Changelog.java             # in-app release-only changelog data
```

## FAQ

**How do I move to a new phone?**
Export a backup zip on the old phone, transfer it, install on the new phone, accept the agreement and choose **Import backup (导入备份)**.

**Can I record several cards for one callsign? Will they auto-merge?**
Yes, and **cards are never auto-merged by callsign**. Only contacts matching the strict same-QSO rule are treated as the same contact. Use multi-QSO merge only when one physical card confirms several QSOs.

**Will ADIF import overwrite my photos or replied status?**
Never. It only fills empty fields, preserves photos and sent timestamps, never reverts a replied card to unreplied, and never creates cards in the opposite direction.

**Why do outgoing cards have no photos?**
Outgoing cards are a mailing checklist; photos belong to the incoming card.

**How do I take a photo without a camera permission?**
The app launches your **system camera app** via an intent. On Android 10+ the in-app flow handles temporary gallery cleanup; on Android 7–9 take the photo with your camera app first, then pick it from the album.

**The app crashed. What now?**
Open **Settings → Other → Runtime logs (设置 → 其他 → 运行日志)** to copy the stack trace for support. Clearing logs there removes both internal and external-app-specific crash logs.

## Feedback

- Email: laowangbenzun@qq.com
- GitHub Issues (`QSL-card-recorder`): bugs and suggestions welcome
- Author: BH6TJU (73!)

## License & name

The source code is released under **GNU General Public License v3.0 (or later)**; see [LICENSE](LICENSE):

- You may run, use, modify and redistribute the program under GPLv3 (commercial use included, subject to GPLv3 terms).
- When distributing modified versions, you must publish the complete corresponding source under GPLv3 and state your changes.
- The program comes with no warranty (see LICENSE and the in-app User Agreement & Privacy Policy).

The name **"QSL卡片记录" (QSL Card Recorder)** and official branding belong to the author BH6TJU. Please do not pass off modified builds as official releases or imply official endorsement without permission.

By submitting a pull request you agree to license your contribution under GPLv3.
