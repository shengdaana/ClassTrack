package io.github.introbird.classtrack.ui.common

import io.github.introbird.classtrack.data.model.TimetableEvent

private val TRAILING_POSTING_REGEX = Regex("\\s+posting$", RegexOption.IGNORE_CASE)

fun TimetableEvent.displaySubject(isPosting: Boolean): String {
    if (!isPosting) return subject
    return subject.trim().replace(TRAILING_POSTING_REGEX, "").ifEmpty { subject }
}

fun TimetableEvent.examBadgeLabel(): String {
    return examKind?.trim()?.take(12)?.takeIf { it.isNotEmpty() }
        ?: tag?.trim()?.take(12)?.takeIf { it.isNotEmpty() }
        ?: "Exam"
}
