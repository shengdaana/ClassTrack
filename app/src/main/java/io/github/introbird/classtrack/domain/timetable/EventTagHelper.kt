package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.TimetableEvent
import java.util.Locale

enum class EventTag(
    val wireName: String,
    val displayLabel: String
) {
    FEST("fest", "Fest"),
    COMPETITION("competition", "Competition"),
    MUSIC("music", "Music"),
    DANCE("dance", "Dance"),
    SPORTS("sports", "Sports"),
    CULTURAL("cultural", "Cultural");

    companion object {
        fun fromWireName(raw: String?): EventTag? {
            val clean = raw?.trim()?.lowercase(Locale.ENGLISH) ?: return null
            if (clean.isEmpty()) return null
            return entries.firstOrNull { it.wireName == clean }
        }
    }
}

object EventTagHelper {

    private val musicRegex = Regex("\\b(music|concert|choir|band|singing|recital|orchestra|acoustic)\\b")
    private val danceRegex = Regex("\\b(dance|dancing|choreography|nritya|flashmob)\\b")
    private val sportsRegex = Regex("\\b(sports|sport|cricket|football|soccer|badminton|basketball|volleyball|athletic|athletics|marathon|tournament|match|chess|tennis)\\b")
    private val competitionRegex = Regex("\\b(competition|contest|quiz|hackathon|debate|olympiad|championship)\\b")
    private val culturalRegex = Regex("\\b(cultural|drama|theatre|theater|skit|ethnic|talent|annual day|nukkad)\\b")
    private val festRegex = Regex("\\b(fest|festival|carnival|gala|fresher|freshers|convocation|farewell|celebration|inauguration)\\b")

    fun parseExplicitTag(rawTag: String?): EventTag? = EventTag.fromWireName(rawTag)

    fun guessTag(subject: String?, topic: String?): EventTag? {
        val combined = buildString {
            if (!subject.isNullOrBlank()) append(subject.trim().lowercase(Locale.ENGLISH))
            if (!topic.isNullOrBlank()) {
                if (isNotEmpty()) append(' ')
                append(topic.trim().lowercase(Locale.ENGLISH))
            }
        }
        if (combined.isBlank()) return null

        return when {
            musicRegex.containsMatchIn(combined) -> EventTag.MUSIC
            danceRegex.containsMatchIn(combined) -> EventTag.DANCE
            sportsRegex.containsMatchIn(combined) -> EventTag.SPORTS
            competitionRegex.containsMatchIn(combined) -> EventTag.COMPETITION
            culturalRegex.containsMatchIn(combined) -> EventTag.CULTURAL
            festRegex.containsMatchIn(combined) -> EventTag.FEST
            else -> null
        }
    }

    fun resolveTag(
        subject: String?,
        topic: String? = null,
        explicitTag: String? = null
    ): EventTag? {
        return parseExplicitTag(explicitTag) ?: guessTag(subject, topic)
    }

    fun resolveTag(event: TimetableEvent): EventTag? {
        return resolveTag(
            subject = event.subject,
            topic = event.topic,
            explicitTag = event.tag
        )
    }

    fun isTaggedEvent(event: TimetableEvent): Boolean {
        return !event.isCancelled && resolveTag(event) != null
    }
}
