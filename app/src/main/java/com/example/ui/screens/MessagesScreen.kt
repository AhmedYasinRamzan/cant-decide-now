package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AcademicCategory
import com.example.ui.components.AppCard
import com.example.ui.components.FigmaMessageCard
import com.example.ui.components.FigmaPageHeader
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LiquidGlassVariant
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.FigmaBrown
import com.example.ui.theme.FigmaGreen
import com.example.ui.theme.FigmaLine
import com.example.ui.theme.FigmaMuted
import com.example.ui.theme.FigmaOrange
import com.example.ui.theme.FigmaRed
import com.example.ui.theme.FigmaSoft
import com.example.ui.theme.FigmaSurface
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.StatusActiveContainer
import com.example.ui.theme.FigmaGreenText
import com.example.ui.viewmodel.DashboardUiState
import com.example.ui.viewmodel.NotificationFilter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessagesScreen(
    uiState: DashboardUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (NotificationFilter) -> Unit,
    onAcademicCategorySelected: (AcademicCategory?) -> Unit,
    onSubjectSelected: (String?) -> Unit,
    onAddSubject: (String) -> Unit,
    onRemoveSubject: (String) -> Unit,
    onNotificationClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddSubjectDialog by remember { mutableStateOf(false) }
    var draftSubjectName by remember { mutableStateOf("") }

    val detectedGroupSuggestions = remember(uiState.allNotifications, uiState.subjects) {
        uiState.allNotifications
            .filter { it.isGroupConversation }
            .map { it.groupOrConversationName.trim() }
            .filter { name ->
                name.isNotEmpty() && uiState.subjects.none { it.equals(name, ignoreCase = true) }
            }
            .distinct()
            .take(6)
    }

    if (showAddSubjectDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddSubjectDialog = false
                draftSubjectName = ""
            },
            shape = MaterialTheme.shapes.large,
            containerColor = FigmaSurface,
            titleContentColor = FigmaBrown,
            title = { Text(text = stringResource(R.string.subjects_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                    OutlinedTextField(
                        value = draftSubjectName,
                        onValueChange = { draftSubjectName = it },
                        singleLine = true,
                        placeholder = { Text(text = stringResource(R.string.subjects_dialog_hint)) },
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FigmaRed,
                            unfocusedBorderColor = FigmaLine,
                            cursorColor = FigmaRed
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subject_name_input")
                    )

                    if (detectedGroupSuggestions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            Text(
                                text = stringResource(R.string.subjects_suggested_label).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = FigmaMuted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                detectedGroupSuggestions.forEach { suggestion ->
                                    Surface(
                                        onClick = {
                                            onAddSubject(suggestion)
                                            showAddSubjectDialog = false
                                            draftSubjectName = ""
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = StatusActiveContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = null,
                                                tint = FigmaGreenText,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = suggestion,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = FigmaGreenText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = draftSubjectName.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddSubject(trimmed)
                            showAddSubjectDialog = false
                            draftSubjectName = ""
                        }
                    },
                    enabled = draftSubjectName.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_add_subject_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_add),
                        color = if (draftSubjectName.trim().isNotEmpty()) FigmaRed else FigmaMuted
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddSubjectDialog = false
                        draftSubjectName = ""
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = FigmaBrown
                    )
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("messages_list"),
            contentPadding = PaddingValues(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.md, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "messages_header") {
                FigmaPageHeader(
                    eyebrow = "${uiState.stats.totalNotificationsCaptured} notifications captured",
                    title = stringResource(R.string.nav_messages),
                    trailingContent = {
                        LiquidGlassSurface(
                            onClick = { showAddSubjectDialog = true },
                            variant = LiquidGlassVariant.LIQUID_CHROME,
                            shape = RoundedCornerShape(16.dp),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("add_subject_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.subjects_add_button),
                                    tint = FigmaRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.subjects_add_button),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = FigmaBrown
                                )
                            }
                        }
                    }
                )
            }

            item(key = "search_bar") {
                FigmaSearchField(
                    query = uiState.searchQuery,
                    onQueryChange = onSearchQueryChange
                )
            }

            item(key = "filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    val isPureAll = uiState.selectedFilter == NotificationFilter.ALL &&
                        uiState.selectedAcademicCategory == null
                    FigmaFilterChip(
                        label = stringResource(R.string.filter_all),
                        selected = isPureAll,
                        onClick = {
                            onFilterSelected(NotificationFilter.ALL)
                            onAcademicCategorySelected(null)
                        },
                        testTag = "filter_all_chip"
                    )
                    FigmaFilterChip(
                        label = stringResource(R.string.filter_groups_only),
                        selected = uiState.selectedFilter == NotificationFilter.GROUPS_ONLY,
                        onClick = { onFilterSelected(NotificationFilter.GROUPS_ONLY) },
                        testTag = "filter_groups_chip"
                    )
                    FigmaFilterChip(
                        label = stringResource(R.string.filter_multi_only),
                        selected = uiState.selectedFilter == NotificationFilter.BUNDLED_ONLY,
                        onClick = { onFilterSelected(NotificationFilter.BUNDLED_ONLY) },
                        testTag = "filter_bundled_chip"
                    )
                    FigmaFilterChip(
                        label = stringResource(R.string.filter_hidden_only),
                        selected = uiState.selectedFilter == NotificationFilter.HIDDEN_PREVIEW,
                        onClick = { onFilterSelected(NotificationFilter.HIDDEN_PREVIEW) },
                        testTag = "filter_hidden_chip"
                    )
                    FigmaFilterChip(
                        label = "Assignments",
                        selected = uiState.selectedAcademicCategory == AcademicCategory.ASSIGNMENT,
                        onClick = { onAcademicCategorySelected(AcademicCategory.ASSIGNMENT) },
                        testTag = "filter_assignments_chip"
                    )
                    FigmaFilterChip(
                        label = "Quizzes",
                        selected = uiState.selectedAcademicCategory == AcademicCategory.QUIZ,
                        onClick = { onAcademicCategorySelected(AcademicCategory.QUIZ) },
                        testTag = "filter_quizzes_chip"
                    )
                    FigmaFilterChip(
                        label = "Exams",
                        selected = uiState.selectedAcademicCategory == AcademicCategory.EXAM,
                        onClick = { onAcademicCategorySelected(AcademicCategory.EXAM) },
                        testTag = "filter_exams_chip"
                    )
                    FigmaFilterChip(
                        label = "Presentations",
                        selected = uiState.selectedAcademicCategory == AcademicCategory.PRESENTATION,
                        onClick = { onAcademicCategorySelected(AcademicCategory.PRESENTATION) },
                        testTag = "filter_presentations_chip"
                    )
                }
            }

            if (uiState.subjects.isNotEmpty()) {
                item(key = "subjects_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val allSubSelected = uiState.selectedSubject == null
                        Surface(
                            onClick = { onSubjectSelected(null) },
                            shape = RoundedCornerShape(30.dp),
                            color = if (allSubSelected) FigmaBrown else FigmaSurface,
                            border = if (allSubSelected) null else BorderStroke(1.dp, FigmaLine),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("subject_all_chip")
                        ) {
                            Text(
                                text = "All subjects (${uiState.allNotifications.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (allSubSelected) Color.White else FigmaBrown,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }

                        uiState.subjects.forEach { subject ->
                            val isSelected = uiState.selectedSubject.equals(subject, ignoreCase = true)
                            val term = subject.trim().lowercase()
                            val matchCount = uiState.allNotifications.count { msg ->
                                msg.groupOrConversationName.lowercase().contains(term) ||
                                    msg.senderName.lowercase().contains(term) ||
                                    msg.messageText.lowercase().contains(term)
                            }
                            Surface(
                                onClick = { onSubjectSelected(subject) },
                                shape = RoundedCornerShape(30.dp),
                                color = if (isSelected) RoseContainer else FigmaSurface,
                                border = BorderStroke(1.dp, if (isSelected) FigmaRed else FigmaLine),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("subject_chip_$subject")
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "$subject · $matchCount",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = if (isSelected) FigmaRed else FigmaBrown
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove $subject",
                                        tint = FigmaMuted,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable { onRemoveSubject(subject) }
                                            .testTag("remove_subject_$subject")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "results_label") {
                val count = uiState.filteredNotifications.size
                val isLive = uiState.listenerStatus.isPermissionGranted &&
                    uiState.listenerStatus.isServiceConnected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (count == 1) "1 message" else "$count messages",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = FigmaMuted
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isLive) FigmaGreen else FigmaOrange)
                        )
                        Text(
                            text = if (isLive) "Capture live" else "Listener offline",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = FigmaMuted
                        )
                    }
                }
            }

            if (uiState.filteredNotifications.isEmpty()) {
                item(key = "messages_empty_state") {
                    EmptyMessagesState(isFiltered = uiState.allNotifications.isNotEmpty())
                }
            } else {
                items(
                    items = uiState.filteredNotifications,
                    key = { it.id }
                ) { item ->
                    FigmaMessageCard(
                        entity = item,
                        onClick = { onNotificationClick(item.id) }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }
        }
    }
}

@Composable
private fun FigmaSearchField(
    query: String,
    onQueryChange: (String) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(15.dp),
        color = FigmaSurface,
        border = BorderStroke(1.dp, FigmaLine),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = FigmaMuted,
                modifier = Modifier.size(19.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF9F978E),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = FigmaBrown),
                    cursorBrush = SolidColor(FigmaRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_notifications_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier
                        .size(24.dp)
                        .testTag("clear_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = "Clear search",
                        tint = FigmaMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FigmaFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bg by animateColorAsState(
        targetValue = if (selected) FigmaRed else FigmaSurface,
        animationSpec = tween(180),
        label = "chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else FigmaBrown,
        animationSpec = tween(180),
        label = "chip_fg"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(30.dp),
        color = bg,
        border = if (selected) null else BorderStroke(1.dp, FigmaLine),
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun EmptyMessagesState(isFiltered: Boolean) {
    AppCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.xl, horizontal = AppSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Surface(
                shape = CircleShape,
                color = FigmaSoft,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isFiltered) Icons.Filled.Search else Icons.Outlined.Inbox,
                        contentDescription = null,
                        tint = FigmaMuted,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Text(
                text = stringResource(
                    if (isFiltered) R.string.empty_filtered_title else R.string.empty_captures_title
                ),
                style = MaterialTheme.typography.titleMedium,
                color = FigmaBrown
            )
            Text(
                text = stringResource(
                    if (isFiltered) R.string.empty_filtered_body else R.string.empty_captures_body
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = FigmaMuted
            )
        }
    }
}
