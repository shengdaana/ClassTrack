# ClassTrack

**ClassTrack** is an open-source (GPL-3.0) Android timetable, assignment, assessment, and campus-notice companion built with Kotlin, Jetpack Compose, Material 3, and Room (`io.github.introbird.classtrack`). Load your cohort's schedule from public HTTPS CSV feeds or local CSV files—with zero accounts, zero analytics, and zero institution lock-in.

---

## Install

- **F-Droid**: Install from F-Droid *(pending listing under `io.github.introbird.classtrack`)*.
- **GitHub Releases**: Download the latest signed APK from [**GitHub Releases**](https://github.com/shengdaana/ClassTrack/releases).
- **Obtainium**: Track releases directly from `https://github.com/shengdaana/ClassTrack`.

---

## Features

- **Universal HTTPS Feeds & Offline CSV Import**: Paste a single `https://` manifest CSV URL during onboarding (including Google Sheets share links) or import `.csv` files directly from device storage using Android's system document picker.
- **Step-by-Step Setup & Fast Sync**: Live progress screen (`Checking your link` → `Downloading feeds` → `Building your schedule` → `Done`) with cancellation, retry, diagnostic reporting, and single-transaction Room updates.
- **Patterns, Rotations & Non-Destructive Changes**: Supports dated `timetable` sheets, weekly/biweekly `pattern` rules, batch `rotation` blocks, and dynamic `changes` (`replace`, `cancel`, `add`) overlaid cleanly while preserving local user edits.
- **Assessments & Floating Syllabus Dialogs**: Subject-hashed assessment cards show custom exam `kind` badges (`Quiz`, `Midterm`, `Lab Exam`, etc.), quick `"View syllabus"` floating dialogs, unwrapped time ranges, countdowns, and per-exam notification toggles.
- **Assignments & Announcements With Clickable Links**: Feed announcements and assignments support `https://` attachment links with optional custom names (`attachment_labels` / `attachmentLabels`), clean host-and-path fallback labels, and clipboard fallback if no handler is available.
- **Dedicated Personal Reminders**: **Planner → My reminders** stores personal reminders in a dedicated Room table with one-time, daily, or weekly repeat rules—kept separate from class timetable slots and widgets.
- **Fluid Navigation, Themes & Widgets**: Horizontal swiping across **Schedule (Day)**, **Assignments**, and **Planner**, plus Week (grid & list), Month calendar, animated date strip (`Mon`–`Sun`), four built-in themes (**Classic Light**, **Classic Dark**, **Citrus Pop**, **Ocean Dusk**), and three home screen widgets (**Today**, **Due soon**, **Exam countdown**).

---

## Setting Up Feeds (For Students & Cohort Admins)

1. Check the complete CSV schema reference in [`docs/FEED_FORMATS.md`](./docs/FEED_FORMATS.md) (and [`docs/TIMETABLE_CSV_FORMAT.md`](./docs/TIMETABLE_CSV_FORMAT.md) for standalone timetable imports).
2. Try out or adapt the ready-to-import 10-file 2027 `Class A` sample pack in [`samples/`](./samples/) (`manifest`, `batches`, `timetable`, `pattern`, `rotation`, `changes`, `fa`, `noclass`, `announcements`, `assignments`).
3. Cohort maintainers can host published Google Sheets CSV tabs or static HTTPS CSV files—an optional companion admin tool is also available to prepare and validate feed sheets without editing raw CSV columns manually.
4. On first launch (or in **Settings → Updates**), paste your `https://` manifest URL or choose **Load CSV files from device**.

---

## Permissions

ClassTrack requests only the minimum Android permissions needed for core functionality:

| Permission | Why It Is Requested | Optional? |
|---|---|---|
| `android.permission.INTERNET` | Fetch the `https://` manifest and CSV feeds configured by the user. | Normal install-time permission (used only for configured feed URLs) |
| `android.permission.POST_NOTIFICATIONS` | Deliver upcoming class alerts, personal reminders, assignment deadlines, assessments, announcements, and schedule changes (Android 13+). | Yes — requested only if you enable notifications |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Re-schedule local reminders cleanly after your phone reboots. | Normal install-time permission |

- **Zero Storage Permissions**: Offline CSV import and attachment picking use Android's zero-permission system Document Picker (`OPEN_DOCUMENT`).
- **Privacy & Security**: `android:allowBackup="false"`, cleartext HTTP blocked (`usesCleartextTraffic="false"`), no telemetry or user accounts, and optional **Tell me about new versions** (off by default — when enabled, checks `api.github.com` once a day and links to the release page without downloading APKs; F-Droid users should update via F-Droid). See [`SECURITY.md`](./SECURITY.md).

---

## Attachments and downloads

- **Download button**: Assignment and announcement `https://` links show a **Download** button next to **Open** for Google Drive files (`/file/d/...`, `open?id=`, `uc?id=`), Google Docs/Sheets/Slides (saved as `.pdf`), and direct `pdf`, `doc`, `docx`, `ppt`, `pptx`, `xls`, `xlsx`, `jpg`, `jpeg`, `png`, `webp`, and `txt` links. Telegram links, Drive folders, and regular websites stay **Open** only.
- **Sharing requirement**: For Google Drive, Docs, Sheets, and Slides links to download, the teacher must set sharing to **"Anyone with the link: Viewer"**.
- **Size limit & large-file caveat**: Downloads are capped at **50 MB**. Google Drive may return an HTML virus-scan warning page for some large files; ClassTrack treats HTML responses as a download failure and advises using **Open** instead.
- **Offline & management**: Downloaded files open from local storage when you tap the row or **Open file**, and can be removed individually from the 3-dot menu or cleared in bulk under **Settings → Advanced → Downloaded files**.
- **Privacy**: Downloads connect only to the `https://` links listed in your feed (plus trusted Google download redirects), and saved files stay on your phone inside app-private storage.

---

## Setup Links, Class Details & Tips

- **One-tap setup links**: ClassTrack handles `classtrack://setup?url=<https-manifest-url>` links (and includes a static helper page in [`docs/open/index.html`](./docs/open/index.html)). The app always asks for confirmation showing the full URL before downloading anything. Example: `classtrack://setup?url=https%3A%2F%2Fexample.org%2Fclass-a%2Fmanifest.csv`.
- **Add details with AI (offline CSV overlay)**: In **Settings → My timetable → Add details with AI**, copy the built-in prompt to convert a monthly PDF or photo schedule into a CSV using any tool you choose, then import or paste the CSV back. ClassTrack fills only blank topic, faculty, or venue fields on existing classes without touching hand-edited or cancelled cards, and never sends your schedule anywhere.
- **Tips & What's new**: Tap the lightbulb button in the Day header to browse 8 offline tips, including a direct link to Android App info for phones that restrict background reminders. A compact, dismissible **Tip of the day** card appears on **Assignments** and **Planner** and can be turned off in **Settings → Appearance**.

---

## Building From Source

Requires **JDK 21** and Android SDK 36. Debug and release builds work cleanly without signing secrets (release outputs are signed when keystore environment variables are supplied in CI or locally):

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest
```

See [`CONTRIBUTING.md`](./CONTRIBUTING.md) for architecture/migration rules and [`docs/DEPENDENCIES.md`](./docs/DEPENDENCIES.md) for bundled open-source libraries.

---

## License

Copyright (C) 2026 IntroBird

ClassTrack is free software licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [`LICENSE`](./LICENSE) for the full license text.
