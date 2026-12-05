# ClassTrack CSV Timetable Format Guide

> **Authoritative Reference**: The complete specification for all ClassTrack feed and offline CSV formats (`manifest`, `timetable`, `pattern`, `rotation`, `changes`, `fa`, `noclass`, `announcement`, `assignment`, and `batch`) lives in [`docs/FEED_FORMATS.md`](./FEED_FORMATS.md). Ready-to-use 2027 example files are in [`samples/`](../samples/).

This quick-reference covers standalone offline `timetable` CSV imports via **Import CSV**.

---

## Quick Timetable Column Summary

Header names are normalized (case-insensitive, with spaces, underscores `_`, and hyphens `-` stripped). UTF-8 BOM (`\uFEFF`) and `#` comment lines are handled automatically.

- **Required columns**: `date` (`YYYY-MM-DD`), `startTime` (`HH:mm`), `endTime` (`HH:mm`), `subject`
- **Optional columns**: `id`, `topic`, `faculty`, `venue`, `eventType` (`LECTURE`, `PRACTICAL`, `SEMINAR`, `EXAM`, `HOLIDAY`, `PERSONAL`), `seriesId`, `color` (`#RRGGBB`), `batch`, `tag` (`fest`, `competition`, `music`, `dance`, `sports`, `cultural`)

```csv
date,startTime,endTime,subject,topic,faculty,venue,eventType,seriesId,color,batch,tag
2027-02-01,09:00,10:00,Algorithms,Graph Traversal,Prof. K. Rao,Room 204,LECTURE,alg|MON|09:00,#1976D2,,
2027-02-01,14:00,16:00,Systems Lab,Shell Exercise,Dr. R. Sen,Systems Lab 1,PRACTICAL,sys_lab|MON|14:00,#00897B,A1,
2027-02-19,18:00,21:00,Spring Music Evening,Acoustic Showcase,,Main Lawn,PERSONAL,,#7C4DFF,,music
```

---

## Multi-File & Online Feed Hosting

ClassTrack accepts multiple files at once in the **Import CSV** picker (auto-detecting all 10 CSV formats with optional type override chips and 2 MB per-file validation), or a hosted `https://` `manifest` link entered during onboarding or under **Settings → Schedule updates & source**.

For full column aliases, `pattern` and `rotation` expansion rules, `changes` overlay behavior (`replace` / `cancel` / `add`), no-class precedence (`university > college > exam`), safety bounds (2 MB / 5,000 events / 800 days), and templates, see [`docs/FEED_FORMATS.md`](./FEED_FORMATS.md).
