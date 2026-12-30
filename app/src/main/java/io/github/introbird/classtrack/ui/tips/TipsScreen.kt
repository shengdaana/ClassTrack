package io.github.introbird.classtrack.ui.tips

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.domain.tips.TipActionTarget
import io.github.introbird.classtrack.domain.tips.TipsCatalog
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun TipsScreen(
    animationsEnabled: Boolean,
    onTipAction: (TipActionTarget) -> Unit,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val theme = LocalAppTheme.current
    var expandedId by remember { mutableStateOf<String?>(TipsCatalog.allTips.firstOrNull()?.id) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("tips_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(theme.surfaceBg)
                    .clickable { onNavigateBack() }
                    .testTag("btn_tips_back"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = theme.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.tips_screen_title),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary
                )
                Text(
                    text = stringResource(R.string.tips_screen_subtitle),
                    fontSize = 12.5.sp,
                    color = theme.textSecondary
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(TipsCatalog.allTips, key = { it.id }) { tip ->
                val isExpanded = expandedId == tip.id
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = theme.surfaceBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tip_card_${tip.id}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .clickable { expandedId = if (isExpanded) null else tip.id }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lightbulb,
                                contentDescription = null,
                                tint = theme.holidayAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tip.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.textPrimary
                                )
                                Text(
                                    text = tip.shortSummary,
                                    fontSize = 12.5.sp,
                                    color = theme.textSecondary
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse tip" else "Expand tip",
                                tint = theme.textSecondary
                            )
                        }

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = if (animationsEnabled) androidx.compose.animation.expandVertically() else EnterTransition.None,
                            exit = if (animationsEnabled) androidx.compose.animation.shrinkVertically() else ExitTransition.None
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 48.dp, end = 16.dp, bottom = 14.dp)
                            ) {
                                Text(
                                    text = tip.body,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    color = theme.textPrimary
                                )
                                if (tip.actionTarget != TipActionTarget.NONE && tip.actionLabel != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    TextButton(
                                        onClick = { onTipAction(tip.actionTarget) },
                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_tip_action_${tip.id}")
                                    ) {
                                        Text(
                                            text = tip.actionLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = theme.lectureAccent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
