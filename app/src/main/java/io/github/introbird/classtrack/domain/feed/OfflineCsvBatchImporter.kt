package io.github.introbird.classtrack.domain.feed

data class OfflineStagedCsvFile(
    val id: String,
    val fileName: String,
    val csvContent: String,
    val byteSize: Int,
    val detectedType: CsvDetectedType,
    val selectedType: CsvDetectedType = detectedType,
    val inspection: CsvInspectionSummary
) {
    val isValid: Boolean
        get() = selectedType != CsvDetectedType.UNKNOWN && inspection.error == null
}

data class BatchCsvParseResult(
    val batches: List<ManifestBatch>,
    val errors: List<String>
)

object OfflineCsvBatchImporter {

    fun parseBatchCsv(csvContent: String): BatchCsvParseResult {
        val clean = ManifestParser.stripBom(csvContent)
        val lines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (lines.isEmpty()) {
            return BatchCsvParseResult(emptyList(), listOf("Batch CSV is empty."))
        }

        val firstCols = ManifestParser.parseCsvLine(lines[0])
        val firstLower = firstCols.firstOrNull()?.trim()?.lowercase().orEmpty()
        if (firstLower == "batch" || firstLower == "type") {
            val manifest = ManifestParser.parse(csvContent)
            return BatchCsvParseResult(manifest.batches, manifest.errors)
        }

        val headers = FeedTimetableParser.buildHeaderMap(firstCols)
        val programIdx = headers["programid"] ?: headers["program"]
        val codeIdx = headers["code"] ?: headers["batchcode"] ?: headers["batch"]
        val letterIdx = headers["letter"] ?: headers["group"]
        val rollFromIdx = headers["rollfrom"] ?: headers["from"] ?: headers["startroll"]
        val rollToIdx = headers["rollto"] ?: headers["to"] ?: headers["endroll"]

        if (codeIdx == null) {
            return BatchCsvParseResult(
                emptyList(),
                listOf("Missing batch code column (code or batchCode).")
            )
        }

        val batches = mutableListOf<ManifestBatch>()
        val errors = mutableListOf<String>()

        for (i in 1 until lines.size) {
            val cols = ManifestParser.parseCsvLine(lines[i])
            if (cols.isEmpty() || (cols.size == 1 && cols[0].isBlank())) continue

            fun col(idx: Int?): String? {
                if (idx == null || idx >= cols.size) return null
                return cols[idx].trim().ifEmpty { null }
            }

            val code = col(codeIdx)?.uppercase().orEmpty()
            val letter = col(letterIdx)?.uppercase()?.firstOrNull() ?: code.firstOrNull { it.isLetter() }
            if (code.isBlank() || letter == null) {
                errors.add("Line ${i + 1}: batch code requires at least one letter.")
                continue
            }
            val programId = col(programIdx) ?: "*"
            val rollFrom = col(rollFromIdx)?.toIntOrNull()
            val rollTo = col(rollToIdx)?.toIntOrNull()
            batches.add(
                ManifestBatch(
                    programId = programId,
                    batchCode = code,
                    letter = letter,
                    rollFrom = rollFrom,
                    rollTo = rollTo
                )
            )
        }
        return BatchCsvParseResult(batches, errors)
    }

    fun stageFile(
        id: String,
        fileName: String,
        csvContent: String,
        byteSize: Int = csvContent.toByteArray(Charsets.UTF_8).size
    ): OfflineStagedCsvFile {
        val inspection = FeedLinkTester.inspectCsvContent(csvContent, fileNameHint = fileName)
        return OfflineStagedCsvFile(
            id = id,
            fileName = fileName,
            csvContent = csvContent,
            byteSize = byteSize,
            detectedType = inspection.detectedType,
            selectedType = inspection.detectedType,
            inspection = inspection
        )
    }

    fun overrideFileType(file: OfflineStagedCsvFile, newType: CsvDetectedType): OfflineStagedCsvFile {
        val inspection = FeedLinkTester.inspectCsvContent(
            csvContent = file.csvContent,
            forcedType = newType,
            fileNameHint = file.fileName
        )
        return file.copy(
            selectedType = newType,
            inspection = inspection
        )
    }
}

data class FeedFormatTemplate(
    val id: String,
    val title: String,
    val summary: String,
    val csvSnippet: String
)

object FeedSetupTemplates {

    val allTemplates: List<FeedFormatTemplate> = listOf(
        FeedFormatTemplate(
            id = "manifest",
            title = "Manifest (master index)",
            summary = "Lists your class, optional roll/batch rows, and HTTPS links to each CSV tab.",
            csvSnippet = """
                type,col1,col2,col3,col4,col5
                program,cs_sem4,B.Sc. CS Semester 4,available,,
                batch,cs_sem4,A1,A,1,30
                batch,cs_sem4,A2,A,31,60
                pattern,cs_sem4,1,https://example.org/pattern.csv,Core
                changes,*,1,https://example.org/changes.csv,Weekly
                noclass,*,1,https://example.org/holidays.csv,
                announcement,*,1,https://example.org/announcements.csv,
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "pattern",
            title = "Pattern (recurring classes)",
            summary = "Expands weekly or every-N-week classes between startDate and endDate.",
            csvSnippet = """
                id,weekday,startTime,endTime,subject,topic,faculty,venue,eventType,batch,startDate,endDate,everyNWeeks,weeksOn,skipDates
                algo-mon,MON|WED,09:00,10:00,Algorithms,Graphs,Dr. Lee,Room 201,LECTURE,,2026-08-03,2026-11-27,1,1,2026-10-02
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "rotation",
            title = "Rotation (labs & blocks)",
            summary = "Expands batch date ranges into recurring PRACTICAL blocks.",
            csvSnippet = """
                id,startDate,endDate,batch,department,startTime,endTime,days,venue
                rot-lab-a1,2026-08-03,2026-08-29,A1,Physics Lab,09:15,12:00,MON|TUE|WED|THU|FRI|SAT,Lab 2
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "changes",
            title = "Changes (swaps, cancellations, extras)",
            summary = "Overlays cancel / replace / add without overwriting your base timetable.",
            csvSnippet = """
                id,date,startTime,endTime,action,subject,topic,venue,batch,note
                chg-1,2026-09-10,09:00,10:00,replace,Guest Seminar,AI Ethics,Main Hall,,Prof. Rao visiting
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "timetable",
            title = "Timetable (date-by-date slots)",
            summary = "Individual dated classes, fests, or one-off campus events.",
            csvSnippet = """
                id,date,startTime,endTime,subject,topic,faculty,venue,eventType,batch,tag
                slot-1,2026-09-14,10:00,11:00,Data Structures,Trees,Prof. Sen,LH 1,LECTURE,,
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "fa",
            title = "Assessments (FA & tests)",
            summary = "Tests and exams. Set replaces=yes to cover overlapping regular lectures.",
            csvSnippet = """
                id,date,startTime,endTime,subject,title,syllabus,venue,batch,replaces
                fa-1,2026-09-25,09:00,10:30,Algorithms,Unit Quiz 1,Sorting & Trees,Exam Hall,,yes
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "noclass",
            title = "No-class days (holidays & blocks)",
            summary = "Suspends classes across date ranges (type: university, college, or exam).",
            csvSnippet = """
                id,startDate,endDate,title,type,notes
                hol-1,2026-10-02,2026-10-02,National Holiday,university,Campus closed
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "announcement",
            title = "Announcements",
            summary = "Pushes notices to Planner and pinned notices to Today.",
            csvSnippet = """
                id,date,title,body,postedBy,pinned,expires,batch
                ann-1,2026-09-01,Welcome Week,Bring ID cards on Monday.,Class Rep,yes,2026-09-15,
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "assignment",
            title = "Assignments",
            summary = "Adds class tasks with deadlines and attachment links.",
            csvSnippet = """
                id,subject,classDate,text,teacher,deadline,postedBy,batch
                asg-1,Algorithms,2026-09-03,Submit lab sheet 2,Dr. Lee,2026-09-10,Dr. Lee,A1
            """.trimIndent()
        ),
        FeedFormatTemplate(
            id = "batch",
            title = "Batches (offline roll table)",
            summary = "Maps roll numbers to batch codes for offline CSV imports.",
            csvSnippet = """
                program_id,code,letter,roll_from,roll_to
                custom-csv,A1,A,1,30
                custom-csv,A2,A,31,60
            """.trimIndent()
        )
    )
}
