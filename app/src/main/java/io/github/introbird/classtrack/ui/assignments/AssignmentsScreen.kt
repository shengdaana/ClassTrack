package io.github.introbird.classtrack.ui.assignments

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.ui.schedule.AssignmentDateGroup
import io.github.introbird.classtrack.ui.schedule.AssignmentFilter
import io.github.introbird.classtrack.ui.schedule.SubjectAssignmentSummary

@Composable
fun AssignmentsScreen(
    subjects: List<SubjectAssignmentSummary>,
    selectedSubjectKey: String?,
    selectedSubjectName: String?,
    selectedFilter: AssignmentFilter,
    dateGroups: List<AssignmentDateGroup>,
    onSelectSubject: (SubjectAssignmentSummary) -> Unit,
    onBackFromSubject: () -> Unit,
    onSelectFilter: (AssignmentFilter) -> Unit,
    onToggleDone: (AssignmentItem) -> Unit,
    onAssignmentClick: (AssignmentItem) -> Unit,
    modifier: Modifier = Modifier,
    onClearDoneForSubject: (String) -> Unit = {},
    assignmentPostedByMap: Map<String, String> = emptyMap(),
    clearableDoneCount: Int? = null,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    isCurrentTab: Boolean = true,
    showTipOfTheDay: Boolean = false,
    onOpenTips: () -> Unit = {},
    onDismissTipOfTheDay: () -> Unit = {}
) {
    BackHandler(enabled = isCurrentTab && selectedSubjectKey != null) {
        onBackFromSubject()
    }

    if (selectedSubjectKey == null) {
        AssignmentsSubjectListView(
            subjects = subjects,
            onSubjectClick = onSelectSubject,
            modifier = modifier,
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            onOpenSettings = onOpenSettings,
            isCurrentTab = isCurrentTab,
            showTipOfTheDay = showTipOfTheDay,
            onOpenTips = onOpenTips,
            onDismissTipOfTheDay = onDismissTipOfTheDay
        )
    } else {
        val subjectSummary = subjects.find { it.subjectKey == selectedSubjectKey }
        val displayTitle = selectedSubjectName
            ?: subjectSummary?.displaySubject
            ?: selectedSubjectKey
        SubjectAssignmentsView(
            subjectName = displayTitle,
            selectedFilter = selectedFilter,
            dateGroups = dateGroups,
            onBack = onBackFromSubject,
            onSelectFilter = onSelectFilter,
            onToggleDone = onToggleDone,
            onAssignmentClick = onAssignmentClick,
            modifier = modifier,
            doneCount = clearableDoneCount ?: (subjectSummary?.doneCount ?: 0),
            onClearDone = { onClearDoneForSubject(selectedSubjectKey) },
            assignmentPostedByMap = assignmentPostedByMap,
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            onOpenSettings = onOpenSettings,
            isCurrentTab = isCurrentTab
        )
    }
}
