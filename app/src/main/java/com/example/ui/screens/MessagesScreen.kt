package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Book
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AppCard
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleMessageRow
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.BrandButtercream
import com.example.ui.theme.BrandForest
import com.example.ui.theme.BrandGold
import com.example.ui.theme.BrandRose
import com.example.ui.viewmodel.DashboardUiState
import com.example.ui.viewmodel.NotificationFilter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessagesScreen(
    uiState: DashboardUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (NotificationFilter) -> Unit,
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
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(text = stringResource(R.string.subjects_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                    OutlinedTextField(
                        value = draftSubjectName,
                        onValueChange = { draftSubjectName = it },
                        singleLine = true,
                        placeholder = {
                            Text(text = stringResource(R.string.subjects_dialog_hint))
                        },
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandRose,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            cursorColor = BrandRose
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                        color = BrandButtercream
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = null,
                                                tint = BrandForest,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = suggestion,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = BrandForest,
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
                        color = if (draftSubjectName.trim().isNotEmpty()) BrandRose
                        else MaterialTheme.colorScheme.onSurfaceVariant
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
                        color = BrandForest
                    )
                }
            }
        )
    }

    val headerLabel = if (uiState.filteredNotifications.isNotEmpty()) {
        stringResource(R.string.messages_recent_count_plus, uiState.filteredNotifications.size)
    } else {
        stringResource(R.string.messages_recent_zero)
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
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            item(key = "header_and_search_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = headerLabel,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            lineHeight = 22.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.52f)
                    )

                    CompactSearchPill(
                        query = uiState.searchQuery,
                        onQueryChange = onSearchQueryChange,
                        modifier = Modifier.weight(0.48f)
                    )
                }
            }

            item(key = "subjects_section") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.subjects_section_title).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            onClick = { showAddSubjectDialog = true },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("add_subject_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = BrandRose,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.subjects_add_button),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = BrandRose,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (uiState.subjects.isEmpty()) {
                        Surface(
                            onClick = { showAddSubjectDialog = true },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.md, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = BrandButtercream,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Book,
                                            contentDescription = null,
                                            tint = BrandForest,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.subjects_empty_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val allSelected = uiState.selectedSubject == null
                            Surface(
                                onClick = { onSubjectSelected(null) },
                                shape = RoundedCornerShape(50),
                                color = if (allSelected) BrandForest else MaterialTheme.colorScheme.surface,
                                border = if (allSelected) null else BorderStroke(
                                    0.75.dp,
                                    MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("subject_all_chip")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.subjects_all)} (${uiState.allNotifications.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (allSelected) BrandButtercream
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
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
                                    shape = RoundedCornerShape(50),
                                    color = if (isSelected) BrandButtercream else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.dp else 0.75.dp,
                                        color = if (isSelected) BrandGold else MaterialTheme.colorScheme.outline
                                    ),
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
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = BrandForest,
                                            maxLines = 1
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove $subject",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onRemoveSubject(subject) }
                                                .testTag("remove_subject_$subject")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "segmented_filters") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SegmentedFilterPill(
                            label = stringResource(R.string.filter_all),
                            selected = uiState.selectedFilter == NotificationFilter.ALL,
                            onClick = { onFilterSelected(NotificationFilter.ALL) },
                            tag = "filter_all_chip",
                            modifier = Modifier.weight(1f)
                        )
                        SegmentedFilterPill(
                            label = stringResource(R.string.filter_groups_only),
                            selected = uiState.selectedFilter == NotificationFilter.GROUPS_ONLY,
                            onClick = { onFilterSelected(NotificationFilter.GROUPS_ONLY) },
                            tag = "filter_groups_chip",
                            modifier = Modifier.weight(1f)
                        )
                        SegmentedFilterPill(
                            label = stringResource(R.string.filter_multi_only),
                            selected = uiState.selectedFilter == NotificationFilter.BUNDLED_ONLY,
                            onClick = { onFilterSelected(NotificationFilter.BUNDLED_ONLY) },
                            tag = "filter_bundled_chip",
                            modifier = Modifier.weight(1f)
                        )
                        SegmentedFilterPill(
                            label = stringResource(R.string.filter_hidden_only),
                            selected = uiState.selectedFilter == NotificationFilter.HIDDEN_PREVIEW,
                            onClick = { onFilterSelected(NotificationFilter.HIDDEN_PREVIEW) },
                            tag = "filter_hidden_chip",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (uiState.filteredNotifications.isEmpty()) {
                item(key = "messages_empty_state") {
                    EmptyMessagesState(isFiltered = uiState.allNotifications.isNotEmpty())
                }
            } else {
                val itemsList = uiState.filteredNotifications
                itemsIndexed(
                    items = itemsList,
                    key = { _, item -> item.id }
                ) { index, item ->
                    val shape = when {
                        itemsList.size == 1 -> MaterialTheme.shapes.large
                        index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                        index == itemsList.lastIndex -> RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
                        else -> RoundedCornerShape(0.dp)
                    }
                    Column {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = shape,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            AppleMessageRow(
                                entity = item,
                                onClick = { onNotificationClick(item.id) }
                            )
                        }
                        if (index < itemsList.lastIndex) {
                            Surface(color = MaterialTheme.colorScheme.surface) {
                                AppleInsetDivider(startIndent = true)
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }
        }
    }
}

@Composable
private fun CompactSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder_compact),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(BrandRose),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_notifications_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier
                        .size(20.dp)
                        .testTag("clear_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentedFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        animationSpec = tween(180),
        label = "segment_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) BrandForest else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "segment_fg"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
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
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Inbox,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = stringResource(
                    if (isFiltered) R.string.empty_filtered_title else R.string.empty_captures_title
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(
                    if (isFiltered) R.string.empty_filtered_body else R.string.empty_captures_body
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
