package io.github.introbird.classtrack.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun HyperPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedContainerColor: Color? = null,
    selectedContentColor: Color? = null,
    unselectedContainerColor: Color? = null,
    badgeCount: Int = 0,
    testTag: String? = null
) {
    val theme = LocalAppTheme.current
    val activeBg = selectedContainerColor ?: theme.primaryBtnBg
    val activeFg = selectedContentColor ?: theme.primaryBtnFg
    val inactiveBg = unselectedContainerColor ?: theme.surfaceVariantBg
    val inactiveFg = theme.textPrimary

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(if (selected) activeBg else inactiveBg)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) activeFg else inactiveFg,
                maxLines = 1
            )
            if (badgeCount > 0) {
                val badgeBg = if (selected) activeFg.copy(alpha = 0.2f) else theme.examAccent
                val badgeFg = if (selected) activeFg else theme.onCategoryAccent
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun <T> HyperPillChips(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    selectedContainerColor: Color? = null,
    selectedContentColor: Color? = null,
    unselectedContainerColor: Color? = null,
    badgeFor: ((T) -> Int)? = null,
    tagFor: ((T) -> String)? = null
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier)

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            HyperPillChip(
                label = labelFor(item),
                selected = item == selectedItem,
                onClick = { onSelect(item) },
                selectedContainerColor = selectedContainerColor,
                selectedContentColor = selectedContentColor,
                unselectedContainerColor = unselectedContainerColor,
                badgeCount = badgeFor?.invoke(item) ?: 0,
                testTag = tagFor?.invoke(item)
            )
        }
    }
}
