package io.github.introbird.classtrack.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun HyperDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmLabel: String?,
    onConfirm: () -> Unit = {},
    modifier: Modifier = Modifier,
    dismissLabel: String? = "Cancel",
    onDismissAction: (() -> Unit)? = null,
    isDestructive: Boolean = false,
    confirmEnabled: Boolean = true,
    confirmTestTag: String? = null,
    dismissTestTag: String? = null,
    body: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalAppTheme.current
    val containerBg = theme.surfaceBg
    val titleColor = theme.textPrimary
    val quietTextColor = theme.textSecondary
    val primaryPillBg = if (isDestructive) MaterialTheme.colorScheme.error else theme.primaryBtnBg
    val primaryPillFg = if (isDestructive) MaterialTheme.colorScheme.onError else theme.primaryBtnFg

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            color = containerBg,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor
                )

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = body
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (dismissLabel != null) {
                        TextButton(
                            onClick = { (onDismissAction ?: onDismissRequest)() },
                            colors = ButtonDefaults.textButtonColors(contentColor = quietTextColor),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .then(if (dismissTestTag != null) Modifier.testTag(dismissTestTag) else Modifier)
                        ) {
                            Text(
                                text = dismissLabel,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (confirmLabel != null) {
                        Button(
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryPillBg,
                                contentColor = primaryPillFg,
                                disabledContainerColor = primaryPillBg.copy(alpha = 0.35f),
                                disabledContentColor = primaryPillFg.copy(alpha = 0.6f)
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .then(if (confirmTestTag != null) Modifier.testTag(confirmTestTag) else Modifier)
                        ) {
                            Text(
                                text = confirmLabel,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
