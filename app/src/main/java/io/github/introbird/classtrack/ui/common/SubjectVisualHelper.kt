package io.github.introbird.classtrack.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PregnantWoman
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.EventTag
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

object SubjectVisualHelper {

    fun iconForTag(tag: EventTag): ImageVector = when (tag) {
        EventTag.FEST -> Icons.Filled.Celebration
        EventTag.COMPETITION -> Icons.Filled.EmojiEvents
        EventTag.MUSIC -> Icons.Filled.MusicNote
        EventTag.DANCE -> Icons.Filled.TheaterComedy
        EventTag.SPORTS -> Icons.Filled.SportsScore
        EventTag.CULTURAL -> Icons.Filled.Palette
    }

    fun iconOrNullForEvent(event: TimetableEvent): ImageVector? {
        return iconOrNullForSubject(
            subject = event.subject,
            topic = event.topic,
            explicitTag = null
        )
    }

    fun iconForEvent(event: TimetableEvent): ImageVector {
        return iconForSubject(
            subject = event.subject,
            eventType = event.eventType,
            topic = event.topic,
            explicitTag = null
        )
    }

    fun iconOrNullForSubject(
        subject: String,
        topic: String? = null,
        explicitTag: String? = null
    ): ImageVector? {
        EventTagHelper.resolveTag(
            subject = subject,
            topic = topic,
            explicitTag = explicitTag
        )?.let { tag ->
            return iconForTag(tag)
        }

        val combined = listOfNotNull(subject, topic)
            .joinToString(" ")
            .trim()
            .lowercase()

        return when {
            containsAny(combined, "anatomy", "osteo", "histology", "embryo", "dissection") ->
                Icons.Filled.AccessibilityNew
            containsAny(combined, "physiology", "cardio", "ecg", "respirat", "neurophys") ->
                Icons.Filled.Favorite
            containsAny(combined, "microbiology", "bacterio", "virolog", "parasit", "immunolog", "micro", "biotech") ->
                Icons.Filled.Biotech
            containsAny(combined, "biochem", "chemistry", "organic", "inorganic", "lab") ->
                Icons.Filled.Science
            containsAny(combined, "pharmacol", "drug", "therapeutics", "pharma") ->
                Icons.Filled.Medication
            containsAny(combined, "pathology", "patho", "hematol", "histopath", "autopsy") ->
                Icons.Filled.LocalHospital
            containsAny(combined, "forensic", "fmt", "toxicol", "jurisprudence", "law") ->
                Icons.Filled.Balance
            containsAny(combined, "community", "psm", "epidemiol", "public health", "spm", "preventive") ->
                Icons.Filled.Groups
            containsAny(combined, "aetcom", "ethics", "communication", "mentor") ->
                Icons.Filled.HealthAndSafety
            containsAny(combined, "pediatric", "paediatric", "paeds", "neonat") ->
                Icons.Filled.ChildCare
            containsAny(combined, "obg", "obstetric", "gynaec", "gynec", "matern") ->
                Icons.Filled.PregnantWoman
            containsAny(combined, "ophthalm", "eye", "vision", "retina") ->
                Icons.Filled.Visibility
            containsAny(combined, "ent", "otorhino", "audiolog", "hearing") ->
                Icons.Filled.Hearing
            containsAny(combined, "psychiat", "psychol", "mental", "behavioral") ->
                Icons.Filled.Psychology
            containsAny(combined, "surgery", "ortho", "anesthesia", "anaesthesia", "radiolog", "dermatol", "medicine", "posting", "ward", "clinic") ->
                Icons.Filled.MedicalServices
            containsAny(combined, "computer", "coding", "programming", "software", "algorithm", "data struct", "ai", "ml") ->
                Icons.Filled.Computer
            containsAny(combined, "math", "calculus", "algebra", "statistics", "biostat", "economics", "finance", "accounting") ->
                Icons.Filled.Calculate
            containsAny(combined, "physics", "mechanics", "thermodyn", "electronics", "circuit", "engineering") ->
                Icons.Filled.Science
            containsAny(combined, "history", "literature", "english", "language", "humanities", "philosophy", "writing") ->
                Icons.Filled.HistoryEdu
            else -> null
        }
    }

    fun fallbackInitialForSubject(subject: String): String {
        val clean = subject.trim()
        val firstLetterOrDigit = clean.firstOrNull { it.isLetterOrDigit() }
            ?: clean.firstOrNull()
            ?: return "?"
        return firstLetterOrDigit.uppercaseChar().toString()
    }

    fun iconForSubject(
        subject: String,
        eventType: EventType = EventType.LECTURE,
        topic: String? = null,
        explicitTag: String? = null
    ): ImageVector {
        return iconOrNullForSubject(
            subject = subject,
            topic = topic,
            explicitTag = explicitTag
        ) ?: when (eventType) {
            EventType.EXAM -> Icons.Filled.Quiz
            EventType.PRACTICAL -> Icons.Filled.Biotech
            EventType.SEMINAR -> Icons.Filled.MenuBook
            EventType.HOLIDAY -> Icons.Filled.EventBusy
            EventType.PERSONAL -> Icons.Filled.Event
            EventType.LECTURE -> Icons.Filled.School
        }
    }

    private fun containsAny(haystack: String, vararg keywords: String): Boolean {
        return keywords.any { kw -> haystack.contains(kw) }
    }
}

@Composable
fun SubjectGradientBanner(
    event: TimetableEvent,
    modifier: Modifier = Modifier,
    theme: AppThemeSpec = LocalAppTheme.current,
    iconSize: Dp = 64.dp,
    softTintOnly: Boolean = false
) {
    val style = remember(event, theme) { EventColorHelper.getColorStyle(event, theme) }
    val icon = remember(event.subject, event.topic, event.eventType) {
        SubjectVisualHelper.iconForEvent(event)
    }

    val startColor: Color
    val endColor: Color
    val ringColor: Color
    val watermarkColor: Color
    if (softTintOnly) {
        startColor = lerp(style.containerColor, style.baseColor, if (theme.isDark) 0.14f else 0.08f)
        endColor = style.containerColor
        ringColor = style.titleColor.copy(alpha = 0.08f)
        watermarkColor = style.titleColor.copy(alpha = 0.09f)
    } else {
        startColor = lerp(style.containerColor, style.baseColor, if (theme.isDark) 0.34f else 0.22f)
        endColor = style.containerColor
        ringColor = style.titleColor.copy(alpha = 0.14f)
        watermarkColor = style.titleColor.copy(alpha = 0.18f)
    }

    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(startColor, endColor)
            )
        )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = ringColor,
                radius = size.minDimension * 0.65f,
                center = Offset(x = size.width * 0.88f, y = size.height * 0.25f)
            )
            drawCircle(
                color = ringColor.copy(alpha = ringColor.alpha * 0.6f),
                radius = size.minDimension * 0.36f,
                center = Offset(x = size.width * 0.14f, y = size.height * 0.92f)
            )
        }

        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = watermarkColor,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
                .size(iconSize)
        )
    }
}
