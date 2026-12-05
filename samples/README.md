# ClassTrack 2027 Sample Pack (`Class A`)

This folder contains a complete, ready-to-import 10-file sample pack for a fictional **Class A** cohort in **2027** (`A1`, `A2`, `B1`, `B2`) covering **Mathematics**, **Physics**, **Chemistry**, **English**, and **Computer Lab**.

## Included Files

| File | CSV Format | What It Demonstrates |
|---|---|---|
| `manifest.csv` | `manifest` | Cohort entry (`CLASS_A_2027`), batches `A1`–`B2` (rolls `1–100`), and feed URLs |
| `batches.csv` | `batch` | Standalone batch roster for offline multi-file import |
| `pattern.csv` | `pattern` | Weekly (`Mathematics`, `Physics`) and biweekly (`English`) recurring rules with skip dates |
| `rotation.csv` | `rotation` | `Computer Lab` and `Chemistry Posting` batch rotation blocks |
| `timetable.csv` | `timetable` | Dated lectures, orientation, and tagged campus events (`competition`, `music`, `sports`) |
| `changes.csv` | `changes` | Non-destructive `replace`, `cancel`, and `add` overlays |
| `fa.csv` | `fa` | Assessments with syllabus topics, replacement behavior, and the `kind` column (`Quiz`, `Lab Exam`, `Midterm`) |
| `noclass.csv` | `noclass` | Closures demonstrating `university > college > exam` precedence |
| `announcements.csv` | `announcement` | Pinned and batch-filtered notices with `https://` attachment links |
| `assignments.csv` | `assignment` | Subject tasks with deadlines, instructor names, and batch filtering |

## Quick Tryout

- **Offline import**: Copy any subset of these files to your Android device and load them with **Load CSV files from device** in Welcome / Settings.
- **Online hosting**: Host these files on any static HTTPS server or Google Sheets, update the URLs in `manifest.csv` to point to your live links, and paste the `manifest.csv` link into ClassTrack.

See [`docs/FEED_FORMATS.md`](../docs/FEED_FORMATS.md) for the complete column specification.
