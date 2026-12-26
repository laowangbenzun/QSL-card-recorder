# QSL Card Recorder

A **QSL card album** for amateur radio operators. Keep callsigns, contact dates, bands, modes, frequencies and photos of both card sides, and track which cards you still need to send and which reply cards you are waiting for.

English | [简体中文](README.md)

- Everything stays on the phone: **no network, no uploads, no accounts, no ads**
- Incoming and outgoing cards are managed separately, with clear sent / replied states
- Backup and restore: one zip carries all card data and photos

> The icon and interface are built around QSL cards, radio waves and callsigns, with light and dark themes.

Repository: `QSL-card-recorder`.

## What it solves

Once paper QSL cards pile up, the usual questions are: whose reply card has not arrived yet, which card has already been mailed, which cards are not photographed, and whether the same callsign has been recorded several times. This app puts those answers in one place:

- **Incoming (来卡)**: cards others sent you, with photos and fields
- **Outgoing (去卡)**: cards you send, tracked by "mailed?" and "replied?"
- The two lists are linked by callsign and can update each other's state

## Quick start

### Install

Download the latest APK from [Releases](../../releases) (use the exact file name listed there; local source builds produce `build/QSL卡片记录-<version>.apk`).

- Requires Android 7.0 (API 24) or newer
- The first launch asks you to accept the user agreement; you can revoke it later via "Settings → Other → Revoke agreement"
- Upgrading over an existing install keeps data; uninstalling deletes every card and photo, so export a backup first

### Three tabs

| Tab | Purpose |
| --- | --- |
| Incoming | Cards you received: photos, fields, details |
| Outgoing | Mailing list: To send / Awaiting reply / Replied |
| Settings | Defaults for new cards, backups, logs, agreement, about |

### Adding an incoming card

Tap **+** at the bottom right, fill in callsign, date, band and mode, add photos if you like, then tap "Save".

```mermaid
flowchart TD
    A[Create an incoming card and save] --> B[An outgoing card with the same callsign appears]
    B --> C{Sent yet?}
    C -- Not yet --> D[To send]
    C -- Sent --> E[Awaiting reply]
    D --> E
    E --> F{Reply received}
    F -- Mark replied manually --> G[Done]
    F -- Add photos to the incoming card --> G
```

A few rules:

- Saving a new incoming card creates an outgoing card in "To send" if that callsign has none; existing ones are not duplicated
- Adding photos to an incoming card, or marking it replied, updates the outgoing card for the same callsign
- Marking the outgoing card replied does not change the incoming card; add its photos separately

### Card fields

| Field | Notes |
| --- | --- |
| Callsign | Uppercased on save; the same callsign may have several incoming cards (one per QSO) |
| QSO date | Picked from a calendar |
| Band / mode | Band is free text, mode is picked from a list and can be customized |
| Frequency | MHz, optional |
| Category | `OUR QSL`, `YOUR QSL`, `SWL REPORT`, `EYEBALL QSO`, custom, or empty |
| Contact | Pick a type first (phone / WeChat / QQ / email / other), then enter the value |
| Notes | Anything about the card style or reply status |

### Sending and replies

Outgoing cards have three states, changed by tapping a card or through batch mode:

| State | Meaning |
| --- | --- |
| To send | Not mailed yet |
| Awaiting reply | Mailed, waiting for the reply card |
| Replied | Reply card received |

If an outgoing card has been in "Awaiting reply" for 30 days, the app reminds you once a day when opened.

### Search, filters, batch

- Search covers callsign, notes and category
- The filter bar filters by band, mode, category and state; options only list values that exist in the current tab
- Sort by date ascending / descending or by callsign
- Long-press a card or tap "Multi-select" for batch delete, batch category or batch reply state

### Backup and restore
"Settings → Data → Export backup" writes a zip wherever you choose. "Import backup" is an overwrite restore with a confirmation dialog.

Restore protects existing data in three steps:

1. **Extract and validate first**: checks zip integrity, CSV headers (`callsign` required), blank callsigns, duplicate record IDs, path safety and size limits. Invalid backups abort before touching anything.
2. **Automatic safety backup**: if you currently have cards, everything is first exported to `files/safety-backup/last-import-safety.zip`. If that fails, the import is cancelled. After a successful import, export that pre-import copy via "Settings → Data → Export last pre-import automatic backup" or from the import result dialog.
3. **Atomic swap with rollback**: the current photo directory is renamed aside before new photos are copied and records are written inside a single SQLite transaction. Any failure rolls the old photo directory back, leaving original cards and photos intact.

Empty backups (0 cards) are rejected to prevent accidental wiping.

## Where the data lives
Everything lives in the app-private directory (`/data/data/com.laowangbenzun.qslcard/`) and is deleted on uninstall:

- `databases/qsl.db`: card fields
- `files/cards/`: full-size photos (compressed to 1600px long edge on import)
- `files/safety-backup/last-import-safety.zip`: the most recent automatic pre-import safety backup (latest one only, not included in exported backups)
- `cache/thumbs/`: list thumbnails

Backup zip layout:

```
qsl-backup-xxxxxxxx-xxxxxx.zip
├── qsl-cards.csv        # UTF-8 with BOM, opens in Excel
└── photos/
    ├── 12-front.jpg
    └── 12-back.jpg
```
CSV columns: `id,callsign,type,category,contact_type,contact,date,band,mode,freq,status,notes,front,back,created,updated,sent_at`.

- `status` applies only to outgoing cards (待寄出 / 待回卡 / 已回卡); blank for incoming cards.
- `front` / `back` are photo file names inside `photos/` (blank when absent). Legacy 1.0 absolute paths in older backups are also supported by falling back to `<id>-front.jpg` / `<id>-back.jpg`.
- `sent_at` is the sent timestamp in epoch milliseconds so the 30-day reply reminder stays accurate. For v1.0 backups without this column, the updated timestamp is used as an approximation.
- Import reads columns by name; missing optional columns default to empty.

## Building from source
The repository does **not** use Gradle. It was originally built on an Android phone running Ubuntu (proot, arm64) with `aapt + javac + d8 + zipalign + apksigner`, and `build.sh` is the complete pipeline. It also runs on regular Linux desktops or servers.

### Requirements

- Linux (x86_64 or arm64), JDK 17
- `aapt`, `zipalign`, `apksigner` (on `PATH` or inside Android SDK `build-tools`)
- Android SDK API 34 `android.jar`, plus `r8.jar` or `d8.jar` from `build-tools`

Paths can be overridden with environment variables (defaults check `/opt/android-sdk/platform-34/android-34/android.jar` and then `$ANDROID_SDK_ROOT/platforms/android-34/android.jar`):

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
# Or set individually: QSL_ANDROID_JAR=... QSL_R8_JAR=... ./build.sh
```

### Get the source

```
git clone https://github.com/laowangbenzun/QSL-card-recorder.git
cd QSL-card-recorder
```

### Build

```bash
./build.sh
```

Output: `build/QSL卡片记录-<version>.apk` (e.g. `build/QSL卡片记录-1.0.1.apk`), along with a `.sha256` checksum file.

### Signing

The script **no longer hard-codes passwords**. Provide the password via an environment variable or a local properties file:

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
- Only when `release.jks` is absent (or `QSL_DEBUG=1` is set) does it use a fixed local debug keystore `keystore/debug.keystore`. That debug key is generated once and reused, so consecutive local test builds can be installed over each other.
- Over-the-air/update installation requires the same `release.jks` used by the version already installed on the phone.

### Constraints

- Compiled with `-source 8 -target 8`; Android's `android.jar` has no `LambdaMetafactory`, so **do not use lambdas** in app code — use anonymous inner classes.
- `aapt` is v1 and reads resource tables up to API 34; verify resource compilation before trying newer `android.jar` files.
- New Activities must be declared in `AndroidManifest.xml`; `build.sh` step 0 checks this.

### Running tests

`tests/` contains JUnit4 + Robolectric tests (no phone required; runs the real SQLite, `Backup`, `MainActivity` and `EditCardActivity` code):

```bash
./tests/run-tests.sh
```

Requires JDK 17+, Maven (`mvn`) and `aapt`; downloads test dependencies on first run.

## Project layout

```
AndroidManifest.xml
build.sh                       # full build (aapt → javac → d8 → package → align → sign)
res/                           # icons, animations, colors, strings
src/com/laowangbenzun/qslcard/
├── MainActivity.java          # the three tabs, search, filters, batch mode
├── EditCardActivity.java      # create / edit a card
├── CardDetailActivity.java    # card details
├── ImageViewerActivity.java   # full-screen photo viewer
├── ZoomImageView.java         # pinch zoom and pan
├── QslDb.java                 # SQLite access
├── QslCard.java               # data model
├── Backup.java                # backup export / import
├── ImageStore.java            # photo compression and storage
├── ThumbLoader.java           # list thumbnail cache
├── ExifReader.java            # photo orientation
├── SettingsPanel.java         # settings page
├── AgreementActivity.java     # user agreement
├── Consent.java               # agreement state
├── AboutActivity.java         # about page
├── LogActivity.java           # runtime logs
├── Changelog.java             # changelog data
├── Modes.java / Defaults.java # mode list and new-card defaults
├── Palette.java               # light / dark colors
└── QslApp.java                # Application, crash log
```

## FAQ

**How do I move to a new phone?**
Export a backup on the old phone, copy the zip over, install and import on the new one. Photos are inside the zip.

**Does uninstalling keep my data?**
No. Data lives only in the app's private directory and is deleted on uninstall — back up first.

**Why do outgoing cards have no photos?**
They are a mailing checklist; photos belong to the incoming card.

**Can I record several cards for one callsign?**
Yes for incoming cards (one per QSO). Outgoing cards are merged per callsign and never duplicated.

**The app crashed. What now?**
Open "Settings → Other → Runtime logs", copy the log and send it over.

## Feedback

- Email: laowangbenzun@qq.com
- GitHub Issues (QSL-card-recorder): bugs and suggestions welcome
- Author: BH6TJU

## License

Released under the **GNU General Public License v3.0** (GPL-3.0); see [LICENSE](LICENSE).

- You may use, modify and redistribute the program under GPLv3
- Modified versions you distribute must publish the corresponding source under GPLv3
- The program comes with no warranty

By submitting a pull request you agree to license your contribution under GPLv3.
