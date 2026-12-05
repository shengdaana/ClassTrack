package io.github.introbird.classtrack.domain.timetable

object SubjectShortNames {

    private val KNOWN_SHORT_NAMES: Map<String, String> = mapOf(
        "microbiology" to "MICRO",
        "pathology" to "PATHO",
        "pharmacology" to "PHARMA",
        "forensic medicine" to "FORENSIC",
        "community medicine" to "COM MED",
        "general medicine" to "MEDICINE",
        "general surgery" to "SURGERY",
        "obstetrics & gynaecology" to "OBG",
        "obstetrics & gynecology" to "OBG",
        "obstetrics and gynaecology" to "OBG",
        "obstetrics and gynecology" to "OBG",
        "aetcom" to "AETCOM",
        "ent posting" to "ENT",
        "ophthalmology posting" to "OPHTH",
        "paediatrics posting" to "PAED",
        "pediatrics posting" to "PAED",
        "medicine-1 posting" to "MED-1",
        "medicine-2 posting" to "MED-2",
        "surgery-1 posting" to "SURG-1",
        "surgery-2 posting" to "SURG-2",
        "obg-1 posting" to "OBG-1",
        "obg-2 posting" to "OBG-2",
        "community medicine posting" to "COM MED"
    )

    fun shortName(subject: String): String {
        val trimmed = subject.trim()
        if (trimmed.isEmpty()) return ""
        val key = trimmed.lowercase()
        KNOWN_SHORT_NAMES[key]?.let { return it }

        val firstWord = trimmed.split(Regex("\\s+")).firstOrNull().orEmpty()
        return firstWord.uppercase().take(7)
    }
}
