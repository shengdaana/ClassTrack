package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun HolidayBanner(
    holiday: AcademicHoliday,
    modifier: Modifier = Modifier,
    showScheduledOnNoClassDays: Boolean = false,
    onToggleShowScheduledClasses: (() -> Unit)? = null
) {
    val theme = LocalAppTheme.current
    val holidayAccent = theme.holidayAccent
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(holidayAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f))
            .padding(16.dp)
            .testTag("holiday_banner_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(holidayAccent.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.EventBusy,
                        contentDescription = "Holiday",
                        tint = holidayAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = holiday.holidayName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textPrimary
                    )
                    Text(
                        text = if (holiday.holidayType == HolidayType.UNIVERSITY) {
                            "No-class day" + (holiday.notes?.let { " · $it" } ?: "")
                        } else {
                            "${holiday.holidayType.name} HOLIDAY" + (holiday.notes?.let { " • $it" } ?: "")
                        },
                        fontSize = 12.sp,
                        color = textSecondary
                    )
                }
            }

            if (holiday.holidayType == HolidayType.UNIVERSITY && onToggleShowScheduledClasses != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(theme.surfaceBg)
                            .clickable { onToggleShowScheduledClasses() }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("btn_toggle_noclass_classes"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showScheduledOnNoClassDays) {
                                "Hide scheduled classes"
                            } else {
                                "Show scheduled classes"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textPrimary
                        )
                    }
                }
            }
        }
    }
}
