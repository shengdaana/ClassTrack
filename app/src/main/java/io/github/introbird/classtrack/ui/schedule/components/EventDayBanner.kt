package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.EventTag
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun accentForEventTag(tag: EventTag, theme: AppThemeSpec): Color = when (tag) {
    EventTag.FEST -> theme.holidayAccent
    EventTag.COMPETITION -> theme.examAccent
    EventTag.MUSIC -> theme.seminarAccent
    EventTag.DANCE -> theme.personalAccent
    EventTag.SPORTS -> theme.practicalAccent
    EventTag.CULTURAL -> theme.lectureAccent
}

@Composable
fun EventTagPill(
    tag: EventTag,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = SubjectVisualHelper.iconForTag(tag),
            contentDescription = tag.displayLabel,
            tint = textColor,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = tag.displayLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
fun EventDayBanner(
    taggedEvents: List<TimetableEvent>,
    modifier: Modifier = Modifier,
    theme: AppThemeSpec = LocalAppTheme.current
) {
    val activeTagged = remember(taggedEvents) {
        taggedEvents.filter { !it.isCancelled && EventTagHelper.resolveTag(it) != null }
    }
    if (activeTagged.isEmpty()) return

    val primaryEvent = activeTagged.first()
    val primaryTag = EventTagHelper.resolveTag(primaryEvent) ?: return
    val accent = accentForEventTag(primaryTag, theme)
    val startBg = lerp(theme.surfaceBg, accent, if (theme.isDark) 0.24f else 0.14f)
    val endBg = lerp(theme.surfaceBg, accent, if (theme.isDark) 0.12f else 0.06f)

    val titleText = if (activeTagged.size == 1) {
        "${primaryTag.displayLabel} · ${primaryEvent.subject}"
    } else {
        "${primaryTag.displayLabel} day · ${activeTagged.size} events"
    }
    val subtitleText = activeTagged.joinToString(" · ") { it.subject }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(startBg, endBg)))
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("event_day_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (theme.isDark) 0.26f else 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SubjectVisualHelper.iconForTag(primaryTag),
                    contentDescription = primaryTag.displayLabel,
                    tint = accent,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    fontSize = 12.5.sp,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private data class ConfettiSpec(
    val xFraction: Float,
    val yOffset: Float,
    val speedMultiplier: Float,
    val driftAmplitude: Float,
    val baseRadius: Float,
    val initialAngle: Float,
    val colorIndex: Int,
    val isStreamer: Boolean
)

@Composable
fun EventDayEffectsOverlay(
    primaryTag: EventTag,
    triggerKey: String,
    modifier: Modifier = Modifier,
    theme: AppThemeSpec = LocalAppTheme.current
) {
    val progress = remember(triggerKey) { Animatable(0f) }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1750, easing = LinearOutSlowInEasing)
        )
    }

    val p = progress.value
    if (p >= 0.999f) return

    val palette = remember(primaryTag, theme) {
        listOf(
            accentForEventTag(primaryTag, theme),
            theme.seminarAccent,
            theme.practicalAccent,
            theme.holidayAccent,
            theme.personalAccent,
            theme.lectureAccent
        )
    }

    val particles = remember(triggerKey) {
        List(26) { idx ->
            val frac = ((idx * 37 + 13) % 100) / 100f
            ConfettiSpec(
                xFraction = 0.06f + frac * 0.88f,
                yOffset = ((idx * 19) % 7) * 0.04f,
                speedMultiplier = 0.72f + ((idx * 29) % 5) * 0.14f,
                driftAmplitude = (if (idx % 2 == 0) 1f else -1f) * (12f + (idx % 4) * 8f),
                baseRadius = 4f + (idx % 4) * 2f,
                initialAngle = (idx * 41) % 360f,
                colorIndex = idx % 6,
                isStreamer = idx % 3 == 0
            )
        }
    }

    // Pure visual Canvas overlay with zero pointer modifiers so scrolling and taps are never blocked
    Canvas(modifier = modifier.fillMaxSize()) {
        val alphaFade = when {
            p < 0.15f -> p / 0.15f
            p > 0.75f -> ((1f - p) / 0.25f).coerceIn(0f, 1f)
            else -> 1f
        }
        val travelHeight = size.height * 0.65f

        particles.forEach { spec ->
            val localP = ((p - spec.yOffset).coerceAtLeast(0f) * spec.speedMultiplier).coerceIn(0f, 1f)
            if (localP <= 0f) return@forEach

            val cx = spec.xFraction * size.width +
                sin(localP * 2f * PI.toFloat()) * spec.driftAmplitude.dp.toPx()
            val cy = -12.dp.toPx() + localP * travelHeight
            val drawColor = palette[spec.colorIndex].copy(alpha = 0.72f * alphaFade)

            if (spec.isStreamer) {
                val angle = spec.initialAngle + localP * 240f
                val w = (spec.baseRadius * 2.1f).dp.toPx()
                val h = (spec.baseRadius * 0.9f).dp.toPx()
                rotate(degrees = angle, pivot = Offset(cx, cy)) {
                    drawRect(
                        color = drawColor,
                        topLeft = Offset(cx - w / 2f, cy - h / 2f),
                        size = Size(w, h)
                    )
                }
            } else {
                val swayY = cos(localP * 3f * PI.toFloat()) * 2.dp.toPx()
                drawCircle(
                    color = drawColor,
                    radius = spec.baseRadius.dp.toPx(),
                    center = Offset(cx, cy + swayY)
                )
            }
        }
    }
}
