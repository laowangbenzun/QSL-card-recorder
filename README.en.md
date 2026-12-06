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

Download the latest `QSL卡片记录-x.y.apk` from [Releases](../../releases).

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

"Settings → Data → Export backup" creates a zip wherever you choose; "Import backup" restores it in place after a confirmation dialog.

> Import unpacks and validates first, and only replaces current data once the backup is confirmed usable. Still, exporting a fresh backup before importing is recommended.

## Where the data lives

Everything is in the app's private directory (`/data/data/com.laowangbenzun.qslcard/`) and disappears on uninstall:

- `databases/qsl.db`: card fields
- `files/cards/`: original photos (compressed to 1600 px on the long side on import)
- `cache/thumbs/`: list thumbnails

Backup zip layout:

```
qsl-backup-xxxxxxxx-xxxxxx.zip
├── qsl-cards.csv        # card fields, UTF-8 with BOM, opens in Excel
└── photos/
    ├── 12-front.jpg
    └── 12-back.jpg
```

CSV columns: `id,callsign,type,category,contact_type,contact,date,band,mode,freq,status,notes,front,back,created,updated`.

`status` only applies to outgoing cards (To send / Awaiting reply / Replied); incoming cards leave it empty. Import reads by column name, so columns missing from older backups are treated as empty.

## Building from source

This repository **does not use Gradle**. It is built on Ubuntu (proot, arm64) running on an Android phone with a hand-rolled `aapt + javac + d8 + zipalign + apksigner` pipeline; `build.sh` is the complete build script.

### Requirements

- Linux (x86_64 or arm64)
- JDK 17 (`javac`, `java`)
- `aapt`, `zipalign`, `apksigner` (Debian/Ubuntu `aapt`, `apksigner`, `zipalign` packages)
- Android SDK `android.jar` (API 34) and `r8.jar` (for D8)

Default paths (editable at the top of `build.sh`):

```
/opt/android-sdk/platform-34/android-34/android.jar
/opt/android-sdk/r8.jar
```

### Get the source

```bash
git clone https://github.com/your-name/QSL-card-recorder.git
cd QSL-card-recorder
```

### Build

```bash
./build.sh
```

The output is `build/toolbox.apk`.

### Signing

The script signs with `keystore/release.jks` (alias `qslcard`, password `qslcard2026`; see `KS_PASS` at the top of `build.sh`). The keystore is git-ignored; copy it with you when changing machines.

Without it, the script falls back to a throwaway debug signature whose fingerprint changes on every build — fine for local testing only.

Two warnings: losing the keystore means existing users can never receive updates; leaking it lets someone sign convincing fake updates.

### Constraints

- `javac` compiles with `-source 8 -target 8`, and Android's `android.jar` has no `LambdaMetafactory`, so **lambdas are not allowed**; use anonymous inner classes
- `aapt` is v1 and can only read resource tables up to API 34; a newer `android.jar` breaks resource compilation
- Every new Activity must also be declared in `AndroidManifest.xml`; step 0 of `build.sh` checks this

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
