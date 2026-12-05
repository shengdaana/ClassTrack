package io.github.introbird.classtrack.ui.common

import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

object HyperThemeDefaults {

    @Composable
    fun switchColors(
        accent: Color? = null
    ): SwitchColors {
        val theme = LocalAppTheme.current
        return SwitchDefaults.colors(
            checkedThumbColor = theme.switchCheckedThumb,
            checkedTrackColor = accent ?: theme.switchCheckedTrack,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = theme.switchUncheckedThumb,
            uncheckedTrackColor = theme.switchUncheckedTrack,
            uncheckedBorderColor = Color.Transparent
        )
    }

    @Composable
    fun checkboxColors(
        accent: Color? = null
    ): CheckboxColors {
        val theme = LocalAppTheme.current
        return CheckboxDefaults.colors(
            checkedColor = accent ?: theme.checkboxCheckedBg,
            checkmarkColor = theme.checkboxCheckmarkColor,
            uncheckedColor = theme.textSecondary
        )
    }

    @Composable
    fun filterChipColors(
        selectedContainer: Color? = null,
        selectedLabel: Color? = null
    ): SelectableChipColors {
        val theme = LocalAppTheme.current
        return FilterChipDefaults.filterChipColors(
            containerColor = theme.surfaceVariantBg,
            labelColor = theme.textPrimary,
            selectedContainerColor = selectedContainer ?: theme.primaryBtnBg,
            selectedLabelColor = selectedLabel ?: theme.primaryBtnFg
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun datePickerColors(): DatePickerColors {
        val theme = LocalAppTheme.current
        return DatePickerDefaults.colors(
            containerColor = theme.surfaceBg,
            titleContentColor = theme.textSecondary,
            headlineContentColor = theme.textPrimary,
            weekdayContentColor = theme.textSecondary,
            subheadContentColor = theme.textPrimary,
            navigationContentColor = theme.textPrimary,
            yearContentColor = theme.textPrimary,
            currentYearContentColor = theme.linkAccentColor,
            selectedYearContentColor = theme.selectedDayPillFg,
            selectedYearContainerColor = theme.selectedDayPillBg,
            dayContentColor = theme.textPrimary,
            selectedDayContentColor = theme.selectedDayPillFg,
            selectedDayContainerColor = theme.selectedDayPillBg,
            todayContentColor = theme.todayRingColor,
            todayDateBorderColor = theme.todayRingColor
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun timePickerColors(): TimePickerColors {
        val theme = LocalAppTheme.current
        return TimePickerDefaults.colors(
            clockDialColor = theme.surfaceVariantBg,
            clockDialSelectedContentColor = theme.primaryBtnFg,
            clockDialUnselectedContentColor = theme.textPrimary,
            selectorColor = theme.primaryBtnBg,
            containerColor = theme.surfaceBg,
            periodSelectorBorderColor = Color.Transparent,
            periodSelectorSelectedContainerColor = theme.primaryBtnBg,
            periodSelectorUnselectedContainerColor = theme.surfaceVariantBg,
            periodSelectorSelectedContentColor = theme.primaryBtnFg,
            periodSelectorUnselectedContentColor = theme.textPrimary,
            timeSelectorSelectedContainerColor = theme.primaryBtnBg,
            timeSelectorUnselectedContainerColor = theme.surfaceVariantBg,
            timeSelectorSelectedContentColor = theme.primaryBtnFg,
            timeSelectorUnselectedContentColor = theme.textPrimary
        )
    }
}
