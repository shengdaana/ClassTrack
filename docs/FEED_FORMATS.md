# ClassTrack Feed & CSV Formats

This document is the authoritative specification for all online HTTPS CSV feeds, manifest indexes, and offline CSV files supported by **ClassTrack**. Ready-to-edit 2027 sample files covering all 10 CSV formats are included in [`samples/`](../samples/).

> An optional companion setup tool can generate and validate these CSV tabs from a spreadsheet layout without hand-editing raw columns.

---

## 1. General Rules

1. **Encoding & Comments**
   - UTF-8 plain text; a leading UTF-8 BOM (`\uFEFF`) is stripped automatically.
   - Blank lines and lines beginning with `#` are ignored.
   - Standard RFC-4180 quoting (`"..."` with `""` for literal quotes) is supported.
2. **Header Normalization**
   - Column header names ignore case, spaces, underscores (`_`), and hyphens (`-`). For example, `Start_Time`, `start time`, and `startTime` all resolve to `startTime`.
   - Extra unknown columns are safely ignored.
3. **Dates & Times**
   - Dates: strictly `YYYY-MM-DD` (ISO-8601), e.g., `2027-02-01`.
   - Times: 24-hour `HH:mm` (single-digit hours such as `9:00` are normalized to `09:00`). `endTime` must be strictly after `startTime` for scheduled slots.
4. **Batch Matching (`batch` column)**
   - Blank, `all`, or `*` matches every student in the class.
   - Multiple batches are separated by `|`, `;`, `,`, or spaces (recommended: `|`), e.g., `A1|A2` or `A`.
   - Tokens match either an exact batch code (such as `A1`) or the parent batch letter (such as `A`, matching `A1`, `A2`, etc.).
5. **Transport, Redirects & Limits**
   - Online manifest and feed links must use `https://`.
   - Up to 5 redirects are followed. If a server returns an HTML web page (such as a sign-in gate instead of public CSV text), the download is rejected safely before any local data changes.
   - Google Sheets share links (`/edit`, `/view`, `/pubhtml`) are automatically converted to CSV export URLs (`/export?format=csv&gid=...` or `output=csv`) when entered during onboarding or verified with the built-in Link Tester.
   - Maximum size per download or offline file: **2 MB**.
   - Maximum expanded items per feed: **5,000 events** and maximum calendar span **800 days**.
6. **Whole-File Validation Before Apply**
   - Every feed or offline CSV file is validated in memory before any Room database transaction runs.

---

## 2. Manifest CSV (`manifest`)

The manifest is the cohort index with rows shaped as:

```csv
type,col1,col2,col3,col4,col5
```

An optional header row (`type`, `row_type`, `kind`, or `record_type` in column 1) is skipped automatically.

### Row Types

| `type` (aliases) | `col1` | `col2` | `col3` | `col4` | `col5` | Notes |
|---|---|---|---|---|---|---|
| `program` | `program_id` | `title` | `status` | — | — | `status`: `available`, `active`, or `ready` (default `available`), or `coming_soon`. Optional if only one default cohort is needed. |
| `batch` | `program_id` | `batch_code` | `letter` | `roll_from` *(optional)* | `roll_to` *(optional)* | Defines batch selection chips and optional roll-number auto-mapping. Leave `roll_from` and `roll_to` blank if your cohort has no roll ranges. |
| `timetable` | `program_id` or `*` | `version` (int ≥ 0) | `https://...` | `label` *(optional)* | — | Dated classes, workshops, or campus events. |
| `pattern` (`patterns`) | `program_id` or `*` | `version` (int ≥ 0) | `https://...` | `label` *(optional)* | — | Compact weekly / N-week recurring rules expanded on device. |
| `rotation` (`rotations`, `posting`, `postings`) | `program_id` or `*` | `version` (int ≥ 0) | `https://...` | `label` *(optional)* | — | Date-range lab / studio / block postings expanded as `PRACTICAL`. |
| `changes` (`change`) | `program_id` or `*` | `version` (int ≥ 0) | `https://...` | `label` *(optional)* | — | One-off cancellations, replacements, and extra sessions overlaid dynamically at render time. |
| `fa` | `program_id` or `*` | `version` (int ≥ 0) | `https://...` | `label` *(optional)* | — | Formative assessments shown in **Day** view and **Planner → Assessments**. |
| `noclass` (`no_class`, `no-class`) | `program_id` or `*` | `version` (int ≥ 0) | `https://...` | `label` *(optional)* | — | Date-range closures / holiday / exam blocks. |
| `announcement` (`announcements`) | `program_id` or `*` | `version` (int ≥ 0) | `https://...` | `label` *(optional)* | — | Notices shown in **Planner → Announcements** (pinned notices also surface on **Today**). |
| `assignment` (`assignments`) | `program_id` or `*` | `version` (int ≥ 0) | `https://...` | `label` *(optional)* | — | Tasks shown under **Assignments** and Month view. |

### Multi-Feed & Versioning Behavior
- **Multiple feeds of the same type**: Allowed (for example two `pattern` sheets or separate `rotation` sheets). Each feed is keyed by `type + label`, or `type + url` when `label` is omitted.
- **Event key stability**:
  - Labelled feed (`label` non-blank): `slotKey = "feed|<label>|<id>"` (or `"feed|<label>|fa|<id>"` for assessments)
  - Unlabelled feed: `slotKey = "feed|<id>"` (or `"fa|<id>"` for assessments)
- **Version checks**: Each feed stores its own installed integer `version`. Only feeds whose manifest `version` is strictly higher than the installed version are downloaded.
- **Removed feeds**: When a previously installed feed disappears from the manifest on a later check, its unedited events/changes are automatically removed while preserving local user edits.

### Manifest Example

```csv
type,col1,col2,col3,col4,col5
program,CLASS_A_2027,Class A · Spring 2027,available,,
program,CLASS_A_FALL_2027,Class A · Fall 2027,coming_soon,,
batch,CLASS_A_2027,A1,A,1,25
batch,CLASS_A_2027,A2,A,26,50
batch,CLASS_A_2027,B1,B,51,75
batch,CLASS_A_2027,B2,B,76,100
pattern,CLASS_A_2027,1,https://example.org/classtrack/2027/pattern.csv,Core
rotation,CLASS_A_2027,1,https://example.org/classtrack/2027/rotation.csv,Labs
timetable,*,1,https://example.org/classtrack/2027/timetable.csv,Campus
changes,CLASS_A_2027,1,https://example.org/classtrack/2027/changes.csv,Weekly
fa,CLASS_A_2027,1,https://example.org/classtrack/2027/fa.csv,Assessments
noclass,*,1,https://example.org/classtrack/2027/noclass.csv,Holidays
announcement,*,1,https://example.org/classtrack/2027/announcements.csv,Notices
assignment,CLASS_A_2027,1,https://example.org/classtrack/2027/assignments.csv,Coursework
```

---

## 3. Timetable CSV (`timetable`)

Explicit row-by-row calendar classes, workshops, or campus events.

- **Required columns**: `date`, `startTime` (alias `start`), `endTime` (alias `end`), `subject` (aliases `course`, `title`)
- **Optional columns**: `id` (aliases `slotId`, `eventId`), `topic`, `faculty` (aliases `teacher`, `professor`), `venue` (aliases `room`, `location`), `eventType` (alias `type`), `seriesId` (alias `series`), `color` (aliases `colour`, `hex`; `#RRGGBB`), `batch` (alias `batches`), `tag` (alias `category`)

### `eventType` Values
- `LECTURE` *(default)*, `PRACTICAL` (also matches `PRAC`/`LAB`), `SEMINAR` (also `TUTORIAL`), `EXAM` (also `TEST`/`ASSESS`/`FA`), `HOLIDAY` (`BREAK`), `PERSONAL` (`DUTY`)

### `tag` Values (Campus Event Accents)
- Explicit values: `fest`, `competition`, `music`, `dance`, `sports`, `cultural`
- If left blank, ClassTrack infers a tag automatically from keywords in `subject` and `topic` (such as `Music`, `Sports`, `Hackathon`, `Fest`, or `Cultural`).

```csv
id,date,startTime,endTime,subject,topic,faculty,venue,eventType,seriesId,color,batch,tag
tt_orient_2027,2027-01-18,09:00,10:30,Spring Term Orientation,Department Welcome & Lab Safety,Prof. K. Rao,Main Auditorium,SEMINAR,,,
tt_hack_2027,2027-02-20,17:30,20:30,Campus Code Sprint,Team Prototype Showcase,,Innovation Hall,PERSONAL,,#7C4DFF,,competition
```

---

## 4. Recurring Pattern CSV (`pattern`)

Compact recurring class rules expanded on device into daily timetable rows (up to 5,000 events and 800 days).

- **Required columns**: `id`, `weekday` (aliases `weekdays`, `day`, `days`), `startTime` (`start`), `endTime` (`end`), `subject` (`course`, `title`), `startDate`, `endDate`
- **Optional columns**: `topic`, `faculty` (`teacher`, `professor`), `venue` (`room`, `location`), `eventType` (`type`), `seriesId` (`series`; defaults to `pattern|<id>`), `color` (`colour`, `hex`), `batch` (`batches`), `everyNWeeks` (`intervalWeeks`, `weeksInterval`; default `1`), `weeksOn` (`activeWeeks`; default `1`), `skipDates` (`skip`, `excludeDates`; `|`-separated `YYYY-MM-DD`), `tag` (`category`)

### Expansion Rules
- `weekday`: `MON`, `TUE`, `WED`, `THU`, `FRI`, `SAT`, `SUN` (full weekday names also accepted; combine multiple days with `|`, `;`, or `,`).
- Week `0` is the Monday-aligned week containing `startDate`.
- For each date in `startDate..endDate` matching `weekday` and not in `skipDates`, week index `w` emits a session when `(w mod everyNWeeks) < weeksOn`.
- Generated event key seed becomes `<id>|<date>`.

```csv
id,weekday,startTime,endTime,subject,startDate,endDate,topic,faculty,venue,eventType,batch,everyNWeeks,weeksOn,skipDates,tag
pat_algo,MON|WED|FRI,09:00,10:00,Algorithms,2027-01-25,2027-05-07,Graphs & Dynamic Programming,Prof. K. Rao,Room 204,LECTURE,,1,1,2027-03-26,
pat_sem,THU,14:00,15:30,Research Colloquium,2027-01-28,2027-05-06,Biweekly Faculty Papers,Dr. M. Bose,Seminar Room 2,SEMINAR,A,2,1,,
```

---

## 5. Rotation / Posting CSV (`rotation`)

Expands multi-day departmental postings, labs, or studio blocks cleanly without repeating daily rows.

- **Required columns**: `id`, `startDate`, `endDate`, `batch` (`batches`), `department` (`dept`, `subject`), `startTime` (`start`), `endTime` (`end`)
- **Optional columns**: `days` (`weekday`, `weekdays`; default `MON|TUE|WED|THU|FRI|SAT`), `topic`, `faculty` (`teacher`, `professor`), `venue` (`room`, `location`), `color` (`colour`, `hex`), `tag` (`category`)

### Expansion Rules
- `subject` becomes `<department> Posting` unless `<department>` already ends with `Posting`.
- `eventType` is always `PRACTICAL` and `seriesId` is `"posting|<subject>"`.
- Generated event key seed becomes `<id>|<date>`.

```csv
id,startDate,endDate,batch,department,startTime,endTime,days,topic,faculty,venue
rot_sys_a1,2027-02-01,2027-03-13,A1,Systems Lab,14:00,16:00,MON|WED,Kernel & Shell Modules,Dr. R. Sen,Systems Lab 1
rot_net_a2,2027-02-01,2027-03-13,A2,Networks Posting,14:00,16:00,TUE|THU,Socket Routing & Packet Capture,Prof. S. Nair,Network Studio B
```

---

## 6. Schedule Changes CSV (`changes`)

One-off schedule updates applied dynamically in memory over base classes (`CompositeScheduleEngine`). **Base timetable rows stored in Room are never mutated**, and user-edited local events remain protected.

- **Required columns**: `id`, `date`, `startTime` (`start`), `endTime` (`end`), `action` (`changeAction`, `mode`)
- **Optional columns**: `subject` (`course`, `title`), `topic`, `faculty` (`teacher`, `professor`), `venue` (`room`, `location`), `eventType` (`type`), `color` (`colour`, `hex`), `batch` (`batches`), `note` (`notes`, `reason`), `tag` (`category`)

### `action` Values & Overlay Behavior
Targets regular base classes (`LECTURE`, `PRACTICAL`, `SEMINAR`) for matching batches whose times overlap `startTime..endTime` (`a.start < b.end && b.start < a.end`). `HOLIDAY`, `PERSONAL`, and `EXAM` events are never hidden by change rows.

- `replace` *(default)*: Hides overlapping base classes and renders the replacement session with a subtle `"Replaces <subject>"` tag.
- `cancel`: Marks overlapping base classes as cancelled in the live overlay, displaying `note` if provided.
- `add`: Adds an extra session (`subject` is required for `add`) without hiding existing classes.

```csv
id,date,startTime,endTime,action,subject,topic,faculty,venue,eventType,batch,note
chg_101,2027-02-10,09:00,10:00,replace,Distributed Consensus Talk,Raft & Paxos Walkthrough,Dr. P. Iyer,Main Auditorium,SEMINAR,,Visiting speaker session
chg_102,2027-02-15,14:00,16:00,cancel,,,,,,A1,Lab equipment maintenance
chg_103,2027-02-19,16:00,17:00,add,Algorithms Office Hours,Graph Problem Review,Prof. K. Rao,Room 204,LECTURE,,Optional problem clinic
```

---

## 7. Formative Assessments CSV (`fa`)

Populates **Planner → Assessments** and Day view with subject-themed exam cards, countdowns, compact floating **"View syllabus"** dialogs, and dedicated reminders.

- **Required columns**: `date`, `startTime` (`start`), `endTime` (`end`), `subject` (`course`)
- **Optional columns**: `id` (`faId`), `title` (`topic`, `name`; defaults to `"Formative Assessment"`), `syllabus` (`portions`, `portion`, `details`), `venue` (`room`, `location`), `batch` (`batches`), `replaces` (`replace`; `yes`/`true`/`1`/`y` or `no`, default `no`), `tag` (`category`), `kind` (aliases `examKind`, `assessmentType`, `examType`; short badge label trimmed to 12 characters max, such as `Quiz`, `Midterm`, `Lab Exam`, `Viva`; defaults to `"Exam"`)

When `replaces = yes`, overlapping regular base classes for matching batches on that time slot are dynamically hidden in the schedule overlay without altering base database rows.

```csv
id,date,startTime,endTime,subject,title,syllabus,venue,batch,replaces,kind
fa_math_2027,2027-03-03,09:00,10:30,Mathematics,Unit 1 Assessment,Eigenvalues; Vector spaces; Differential equations,Exam Hall 1,,yes,Quiz
fa_comp_2027,2027-03-17,14:00,15:30,Computer Lab,Programming Checkpoint 1,Recursion; Hash maps; File I/O,Computer Lab 1,A1|A2,no,Lab Exam
```

---

## 8. No-Class / Closure CSV (`noclass`)

Defines single-day or multi-day closures and exam blocks.

- **Required columns**: `startDate` (aliases `start`, `date`), `title` (aliases `name`, `holidayName`)
- **Optional columns**: `id`, `endDate` (alias `end`; defaults to `startDate`), `notes` (`note`, `reason`), `type` (`level`, `category`)

### Closure Levels & Precedence
Supported `type` values:
- `university` *(default, highest priority)*
- `college` *(medium priority)*
- `exam` *(also matches `exams`, `assessment`; lowest priority)*

When multiple no-class feeds or entries cover the same calendar date, precedence is strictly **`university > college > exam`**. Regular lectures, practicals, and seminars are hidden on no-class dates (toggleable per session via **Show scheduled classes**), while personal events and FA assessments stay visible.

```csv
id,startDate,endDate,title,type,notes
nc_spring_2027,2027-03-22,2027-03-26,Spring Mid-Term Recess,university,Campus closed for mid-semester break
nc_founders_2027,2027-04-14,2027-04-14,Founders Day,college,Regular teaching suspended
nc_midterm_2027,2027-04-26,2027-04-30,Midterm Assessment Block,exam,Written evaluations in morning slots
```

---

## 9. Announcements CSV (`announcement`)

Populates **Planner → Announcements** silently during sync checks. Pinned notices appear at the top (and surface on Today), followed by newest `date`. Expired notices (`expires` strictly before today) are hidden automatically.

- **Required columns**: `id`, `date`, `title`, `body` (aliases `message`, `content`)
- **Optional columns**: `posted_by` (aliases `postedBy`, `author`, `sender`; defaults to `"Department"`), `attachment_urls` (aliases `attachments`, `links`; up to 5 `|`-separated `https://` links), `attachmentLabels` (aliases `attachment_labels`, `link_labels`; optional `|`-separated custom display names in matching order, max 40 chars each; blank or missing entries fall back to an automatic name from the host and cleaned path), `pinned` (alias `pin`; `yes`/`true`/`1`/`y`/`pinned`), `expires` (aliases `expiry`, `expiresOn`, `expiryDate`; `YYYY-MM-DD`), `batch` (alias `batches`)

```csv
id,date,title,body,posted_by,attachment_urls,attachmentLabels,pinned,expires,batch
ann_2027_01,2027-01-25,Computer Lab Badges Ready,Collect your lab access badges from Room 102 between 10:00 and 15:00.,Class A Coordinator,https://example.org/classtrack/2027/lab-guide.pdf,Lab Badge Guide,yes,2027-06-01,A
ann_2027_02,2027-02-04,Extended Library Hours,Central library stays open until 22:00 Monday through Saturday.,Academic Office,https://example.org/classtrack/2027/library-hours,,no,2027-06-30,
```

---

## 10. Assignments CSV (`assignment`)

Populates **Assignments** silently while preserving each student's local completion state (`isDone`).

- **Required columns**: `id`, `subject` (alias `course`), `class_date` (aliases `classDate`, `date`), `text` (aliases `task`, `description`)
- **Optional columns**: `teacher` (aliases `faculty`, `professor`), `deadline` (alias `dueDate`; `YYYY-MM-DD`), `posted_by` (aliases `postedBy`, `author`; falls back to `teacher` then `"Faculty"`), `attachment_urls` (aliases `attachments`, `links`; up to 5 `|`-separated `https://` links), `attachment_labels` (aliases `attachmentLabels`, `link_labels`; optional `|`-separated custom display names in matching order, max 40 chars each; blank or missing entries fall back to an automatic name), `batch` (alias `batches`)

```csv
id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,attachment_labels,batch
asg_2027_1,Mathematics,2027-02-01,Solve linear transformation exercises 1-6.,Prof. K. Rao,2027-02-12,Prof. K. Rao,https://example.org/classtrack/2027/math-sheet1.pdf,Linear Algebra Sheet 1,
asg_2027_2,Computer Lab,2027-02-08,Submit shell script automation report before Wednesday lab.,Dr. R. Sen,2027-02-15,Lab Instructors,https://example.org/classtrack/2027/lab1.pdf|https://example.org/classtrack/2027/rubric,Lab Sheet|,A1
```

---

## 11. Batch CSV (`batch`, Offline Multi-File Import)

Used either as `batch,...` rows inside `manifest` or as a standalone batch CSV file during **Import CSV**:

- **Required columns**: `code` (aliases `batchCode`, `batch`)
- **Optional columns**: `program_id` (aliases `programId`, `program`; defaults to `*`), `letter` (alias `group`; defaults to the first letter of `code`), `roll_from` (aliases `rollFrom`, `from`, `startRoll`), `roll_to` (aliases `rollTo`, `to`, `endRoll`)

> Tip: For auto-detection as a `Batches` CSV during offline multi-file import, include at least one of `letter`, `roll_from`, or `roll_to` in the header alongside `code`.

```csv
program_id,code,letter,roll_from,roll_to
cs-2027,A1,A,1,30
cs-2027,A2,A,31,60
cs-2027,B1,B,61,90
cs-2027,B2,B,91,120
```

---

## 12. Attachments and downloads

No CSV column changes are needed—existing `attachment_urls` / `attachment_labels` links automatically show a **Download** button next to **Open** when eligible:

- **Eligible links (`https://` only)**:
  - Google Drive files: `drive.google.com/file/d/<id>/...`, `open?id=<id>`, or `uc?id=<id>`.
  - Google Docs, Sheets, and Slides: automatically exported and saved as `.pdf`.
  - Direct file URLs ending in `pdf`, `doc`, `docx`, `ppt`, `pptx`, `xls`, `xlsx`, `jpg`, `jpeg`, `png`, `webp`, or `txt`.
  - Everything else (Telegram links, Drive folders, normal websites, unknown paths) stays **Open** only.
- **Sharing requirement**: Teachers must share Google Drive, Docs, Sheets, and Slides files as **"Anyone with the link: Viewer"**. Private files return an HTML sign-in page, which ClassTrack rejects with a plain message.
- **50 MB limit & large-file caveat**: Downloads stop above **50 MB** and direct students to use **Open**. Some large Google Drive files return an HTML virus-scan warning page instead of the file; ClassTrack treats HTML responses as a failure and recommends **Open**.
- **Privacy & storage**: Downloads contact only the `https://` attachment links in the feed (allowing redirects only to `drive.google.com`, `docs.google.com`, `*.googleusercontent.com`, or the original host). Files stay on the student's phone inside the app's private `attachments` directory and can be deleted anytime from **Settings → Advanced → Downloaded files** or the row's 3-dot menu.

