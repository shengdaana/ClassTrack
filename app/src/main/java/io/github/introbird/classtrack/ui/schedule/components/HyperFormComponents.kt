package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun HyperTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    containerColor: Color,
    textColor: Color,
    secondaryTextColor: Color,
    modifier: Modifier = Modifier,
    label: String? = null,
    fontSize: TextUnit = 15.sp,
    singleLine: Boolean = true,
    isError: Boolean = false,
    errorMessage: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = secondaryTextColor,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
            )
        }
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    fontSize = fontSize,
                    color = secondaryTextColor.copy(alpha = 0.7f)
                )
            },
            textStyle = TextStyle(
                fontSize = fontSize,
                color = textColor
            ),
            singleLine = singleLine,
            isError = isError,
            shape = RoundedCornerShape(16.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = containerColor,
                unfocusedContainerColor = containerColor,
                disabledContainerColor = containerColor,
                errorContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                focusedTextColor = textColor,
                unfocusedTextColor = textColor
            ),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth()
        )
        if (isError && !errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp)
            )
        }
    }
}

@Composable
fun HyperPickerField(
    label: String,
    value: String,
    icon: ImageVector,
    containerColor: Color,
    textColor: Color,
    secondaryTextColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = secondaryTextColor,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isError) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                    else containerColor
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else secondaryTextColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (isError) MaterialTheme.colorScheme.error else textColor,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HyperCategoryChips(
    selectedType: EventType,
    onSelectType: (EventType) -> Unit,
    unselectedContainerColor: Color,
    unselectedTextColor: Color,
    secondaryTextColor: Color,
    modifier: Modifier = Modifier,
    availableTypes: List<EventType> = EventType.entries.filter { it != EventType.PERSONAL }
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Category",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = secondaryTextColor,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            availableTypes.forEach { type ->
                val isSelected = type == selectedType
                val label = type.name.lowercase().replaceFirstChar { it.uppercase() }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else unselectedContainerColor
                        )
                        .clickable { onSelectType(type) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("chip_event_type_${type.name}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else unselectedTextColor
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HyperColorChips(
    selectedColorHex: String?,
    onSelectColorHex: (String?) -> Unit,
    unselectedContainerColor: Color,
    textColor: Color,
    secondaryTextColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Color",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = secondaryTextColor,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val theme = LocalAppTheme.current
            val paletteHexes = listOf(
                "#E68A00",
                "#1976D2",
                "#E64A19",
                "#00897B",
                "#7B1FA2",
                "#2E7D32",
                "#C2185B",
                "#00ACC1"
            )
            paletteHexes.forEachIndexed { index, hex ->
                val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                val swatchColor = theme.swatchBaseColor(index)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .then(
                            if (isSelected) Modifier.border(2.5.dp, textColor, CircleShape)
                            else Modifier
                        )
                        .clickable {
                            onSelectColorHex(if (isSelected) null else hex)
                        }
                        .testTag("color_swatch_${hex.removePrefix("#")}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected color",
                            tint = theme.lightTextTarget,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selectedColorHex.isNullOrBlank()) MaterialTheme.colorScheme.primary else unselectedContainerColor)
                    .clickable { onSelectColorHex(null) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("color_swatch_auto"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Auto",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selectedColorHex.isNullOrBlank()) MaterialTheme.colorScheme.onPrimary else secondaryTextColor
                )
            }
        }
    }
}
