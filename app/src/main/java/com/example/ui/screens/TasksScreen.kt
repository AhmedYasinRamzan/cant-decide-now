package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Announcement
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CoPresent
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AcademicItemEntity
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicPriority
import com.example.ui.components.FigmaPageHeader
import com.example.ui.components.LiquidGlassSegmentedTrack
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LiquidGlassVariant
import com.example.ui.components.LiquidSegmentPill
import com.example.ui.components.PillTone
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.FigmaBrown
import com.example.ui.theme.FigmaGreen
import com.example.ui.theme.FigmaGreenText
import com.example.ui.theme.FigmaLine
import com.example.ui.theme.FigmaMuted
import com.example.ui.theme.FigmaOrangeText
import com.example.ui.theme.FigmaRed
import com.example.ui.theme.FigmaSegmentedTrack
import com.example.ui.theme.FigmaSoft
import com.example.ui.theme.FigmaSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.StatusActiveContainer
import java.time.LocalDate
import java.time.LocalTime

private enum class TaskTabFilter(val label: String, val tag: String) {
    UPCOMING("Upcoming", "tasks_tab_upcoming"),
    OVERDUE("Overdue", "tasks_tab_overdue"),
    REVIEW("Review", "tasks_tab_review"),
    COMPLETED("Completed", "tasks_tab_completed"),
    INFO("Info", "tasks_tab_info")
}

private val actionableTypes = listOf(
    AcademicItemType.ASSIGNMENT,
    AcademicItemType.QUIZ,
    AcademicItemType.EXAM,
    AcademicItemType.PRESENTATION,
    AcademicItemType.PROJECT
)

@Composable
fun TasksScreen(
    academicItems: List<AcademicItemEntity>,
    onToggleCompleted: (Long) -> Unit,
    onOpenAcademicItem: (Long) -> Unit,
    onCreateManualTask: (
        title: String,
        itemType: AcademicItemType,
        courseOrGroupName: String,
        details: String?,
        dueDateLocal: String?,
        dueTimeLocal: String?,
        priority: AcademicPriority
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(TaskTabFilter.UPCOMING) }
    var selectedTypeFilter by remember { mutableStateOf<AcademicItemType?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val todayIso = remember { LocalDate.now().toString() }

    val overdueItems = remember(academicItems, todayIso) {
        academicItems.filter { item ->
            item.isActionableTask &&
                item.statusEnum() == AcademicItemStatus.ACTIVE &&
                !item.dueDateLocal.isNullOrBlank() &&
                item.dueDateLocal < todayIso
        }
    }
    val upcomingItems = remember(academicItems, todayIso) {
        academicItems.filter { item ->
            item.isActionableTask &&
                item.statusEnum() == AcademicItemStatus.ACTIVE &&
                (item.dueDateLocal.isNullOrBlank() || item.dueDateLocal >= todayIso)
        }
    }
    val reviewItems = remember(academicItems) {
        academicItems.filter { item ->
            item.needsReview && item.statusEnum() != AcademicItemStatus.DISMISSED
        }
    }
    val completedItems = remember(academicItems) {
        academicItems.filter { item ->
            item.statusEnum() == AcademicItemStatus.COMPLETED
        }
    }
    val infoItems = remember(academicItems) {
        academicItems.filter { item ->
            !item.isActionableTask || item.statusEnum() == AcademicItemStatus.CANCELLED
        }
    }

    val tabItems = when (selectedTab) {
        TaskTabFilter.UPCOMING -> upcomingItems
        TaskTabFilter.OVERDUE -> overdueItems
        TaskTabFilter.REVIEW -> reviewItems
        TaskTabFilter.COMPLETED -> completedItems
        TaskTabFilter.INFO -> infoItems
    }

    val visibleItems = remember(tabItems, selectedTypeFilter, selectedTab) {
        if (selectedTypeFilter == null || selectedTab == TaskTabFilter.INFO) {
            tabItems
        } else {
            tabItems.filter { it.itemTypeEnum() == selectedTypeFilter }
        }
    }

    if (showAddDialog) {
        CreateManualTaskDialog(
            onDismiss = { showAddDialog = false },
            onCreate = { title, type, course, details, date, time, priority ->
                onCreateManualTask(title, type, course, details, date, time, priority)
                showAddDialog = false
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
                .testTag("tasks_list"),
            contentPadding = PaddingValues(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.md, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "tasks_header") {
                FigmaPageHeader(
                    eyebrow = "${upcomingItems.size} upcoming · ${overdueItems.size} overdue · ${reviewItems.size} to review",
                    title = "Academic tasks",
                    trailingContent = {
                        Surface(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = FigmaRed,
                            modifier = Modifier.testTag("tasks_add_manual_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Add task",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Add",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }
                )
            }

            item(key = "tasks_segmented") {
                LiquidGlassSegmentedTrack {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val counts = mapOf(
                            TaskTabFilter.UPCOMING to upcomingItems.size,
                            TaskTabFilter.OVERDUE to overdueItems.size,
                            TaskTabFilter.REVIEW to reviewItems.size,
                            TaskTabFilter.COMPLETED to completedItems.size,
                            TaskTabFilter.INFO to infoItems.size
                        )
                        TaskTabFilter.entries.forEach { tab ->
                            LiquidSegmentPill(
                                label = tab.label,
                                count = counts[tab] ?: 0,
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                testTag = tab.tag
                            )
                        }
                    }
                }
            }

            if (selectedTab != TaskTabFilter.INFO) {
                item(key = "tasks_category_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedTypeFilter == null,
                            onClick = { selectedTypeFilter = null },
                            label = { Text("All", fontSize = 11.sp) }
                        )
                        actionableTypes.forEach { type ->
                            FilterChip(
                                selected = selectedTypeFilter == type,
                                onClick = {
                                    selectedTypeFilter = if (selectedTypeFilter == type) null else type
                                },
                                label = { Text(type.pluralLabel, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }

            if (selectedTab == TaskTabFilter.UPCOMING && overdueItems.isNotEmpty()) {
                item(key = "overdue_callout") {
                    Surface(
                        onClick = { selectedTab = TaskTabFilter.OVERDUE },
                        shape = RoundedCornerShape(15.dp),
                        color = Color(0x12A32100),
                        border = BorderStroke(1.dp, Color(0x1AA32100)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Attention needed",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = FigmaRed.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = "${overdueItems.size} overdue task(s) — tap to review",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = FigmaRed
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.AccessTime,
                                contentDescription = null,
                                tint = FigmaRed,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            item(key = "tasks_section_header") {
                SectionHeader(
                    title = when (selectedTab) {
                        TaskTabFilter.UPCOMING -> "Upcoming tasks"
                        TaskTabFilter.OVERDUE -> "Overdue tasks"
                        TaskTabFilter.REVIEW -> "Needs manual review"
                        TaskTabFilter.COMPLETED -> "Completed tasks"
                        TaskTabFilter.INFO -> "Academic announcements & updates"
                    }
                )
            }

            if (visibleItems.isEmpty()) {
                item(key = "tasks_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp, horizontal = AppSpacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = StatusActiveContainer,
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = FigmaGreenText,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Text(
                            text = when (selectedTab) {
                                TaskTabFilter.COMPLETED -> "Nothing completed yet"
                                TaskTabFilter.OVERDUE -> "No overdue tasks"
                                TaskTabFilter.REVIEW -> "Nothing waiting for review"
                                TaskTabFilter.INFO -> "No academic notices yet"
                                TaskTabFilter.UPCOMING -> "No upcoming academic tasks"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = FigmaBrown
                        )
                        Text(
                            text = when (selectedTab) {
                                TaskTabFilter.COMPLETED -> "Tasks you check off will appear here."
                                TaskTabFilter.OVERDUE -> "You're caught up on past deadlines."
                                TaskTabFilter.REVIEW -> "Items with ambiguous dates, truncated sources, or follow-up updates appear here."
                                TaskTabFilter.INFO -> "Announcements, resources, cancellations, and deadline changes appear here."
                                TaskTabFilter.UPCOMING -> "Assignments, quizzes, exams, presentations, and projects extracted from selected WhatsApp groups appear here automatically — or tap + Add."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = FigmaMuted
                        )
                    }
                }
            } else {
                items(items = visibleItems, key = { it.id }) { item ->
                    PersistedAcademicItemCard(
                        item = item,
                        isOverdue = !item.dueDateLocal.isNullOrBlank() &&
                            item.dueDateLocal < todayIso &&
                            item.statusEnum() == AcademicItemStatus.ACTIVE,
                        onToggle = { onToggleCompleted(item.id) },
                        onOpenDetail = { onOpenAcademicItem(item.id) }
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
private fun TaskSegmentButton(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) FigmaSurface else Color.Transparent,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)
        ) {
            Text(
                text = "$label  $count",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (selected) FigmaBrown else FigmaMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun PersistedAcademicItemCard(
    item: AcademicItemEntity,
    isOverdue: Boolean,
    onToggle: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val itemType = item.itemTypeEnum()
    val status = item.statusEnum()
    val priority = item.priorityEnum()
    val isCompleted = status == AcademicItemStatus.COMPLETED
    val isCancelled = status == AcademicItemStatus.CANCELLED

    val categoryIcon: ImageVector = when (itemType) {
        AcademicItemType.ASSIGNMENT -> Icons.AutoMirrored.Outlined.Assignment
        AcademicItemType.QUIZ -> Icons.AutoMirrored.Outlined.HelpOutline
        AcademicItemType.EXAM -> Icons.Outlined.School
        AcademicItemType.PRESENTATION -> Icons.Outlined.CoPresent
        AcademicItemType.PROJECT -> Icons.Outlined.Folder
        AcademicItemType.ANNOUNCEMENT -> Icons.AutoMirrored.Outlined.Announcement
        AcademicItemType.RESOURCE -> Icons.Outlined.Link
        AcademicItemType.CANCELLATION -> Icons.Outlined.Cancel
        AcademicItemType.DEADLINE_CHANGE -> Icons.Outlined.Schedule
    }

    LiquidGlassSurface(
        onClick = onOpenDetail,
        variant = LiquidGlassVariant.FROSTED_CARD,
        shape = RoundedCornerShape(20.dp),
        borderOverride = if (isOverdue) FigmaRed.copy(alpha = 0.55f) else null,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isCompleted || isCancelled) 0.68f else 1f)
            .testTag("academic_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (item.isActionableTask && !isCancelled) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onToggle)
                        .testTag("academic_toggle_${item.id}"),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(22.dp)
                            .background(
                                color = if (isCompleted) FigmaGreen else Color.Transparent,
                                shape = RoundedCornerShape(7.dp)
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (isCompleted) FigmaGreen else Color(0xFFC6BEB4),
                                shape = RoundedCornerShape(7.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCompleted) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Completed",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = categoryIcon,
                            contentDescription = null,
                            tint = if (item.isActionableTask) FigmaRed else FigmaBrown,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = itemType.singularLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (item.isActionableTask) FigmaRed else FigmaBrown
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isCancelled) {
                            StatusPill(label = "Cancelled", tone = PillTone.RED)
                        } else if (item.needsReview) {
                            StatusPill(label = "Review", tone = PillTone.ORANGE)
                        } else if (priority == AcademicPriority.HIGH) {
                            StatusPill(label = "High", tone = PillTone.RED)
                        }
                    }
                }

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (isCompleted || isCancelled) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = FigmaBrown,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = item.courseOrGroupName,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = FigmaMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessTime,
                        contentDescription = null,
                        tint = if (isOverdue) FigmaRed else FigmaOrangeText,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = formatDueDisplay(item),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (isOverdue) FigmaRed else FigmaOrangeText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateManualTaskDialog(
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        type: AcademicItemType,
        courseOrGroup: String,
        details: String?,
        dueDateLocal: String?,
        dueTimeLocal: String?,
        priority: AcademicPriority
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("Manual") }
    var details by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var dueTime by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(AcademicItemType.ASSIGNMENT) }
    var selectedPriority by remember { mutableStateOf(AcademicPriority.MEDIUM) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add academic task") },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_task_title_input")
                    )
                }
                item {
                    OutlinedTextField(
                        value = course,
                        onValueChange = { course = it },
                        label = { Text("Course / Group") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text("Notes (optional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dueDate,
                            onValueChange = { dueDate = it },
                            label = { Text("YYYY-MM-DD") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueTime,
                            onValueChange = { dueTime = it },
                            label = { Text("HH:mm") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = FigmaMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AcademicItemType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = type },
                                label = { Text(type.singularLabel, fontSize = 11.sp) }
                            )
                        }
                    }
                }
                item {
                    Text("Priority", style = MaterialTheme.typography.labelMedium, color = FigmaMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AcademicPriority.entries.forEach { p ->
                            FilterChip(
                                selected = selectedPriority == p,
                                onClick = { selectedPriority = p },
                                label = { Text(p.name, fontSize = 11.sp) }
                            )
                        }
                    }
                }
                if (error != null) {
                    item {
                        Text(error.orEmpty(), color = FigmaRed, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    if (cleanTitle.isEmpty()) {
                        error = "Title is required."
                        return@Button
                    }
                    val cleanDate = dueDate.trim().ifEmpty { null }
                    val cleanTime = dueTime.trim().ifEmpty { null }
                    if (cleanDate != null && runCatching { LocalDate.parse(cleanDate) }.isFailure) {
                        error = "Date must be YYYY-MM-DD."
                        return@Button
                    }
                    if (cleanTime != null && runCatching { LocalTime.parse(cleanTime) }.isFailure) {
                        error = "Time must be 24-hour HH:mm."
                        return@Button
                    }
                    onCreate(
                        cleanTitle,
                        selectedType,
                        course.trim().ifEmpty { "Manual" },
                        details.trim().ifEmpty { null },
                        cleanDate,
                        if (cleanDate != null) cleanTime else null,
                        selectedPriority
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = FigmaRed, contentColor = Color.White),
                modifier = Modifier.testTag("manual_task_save_button")
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FigmaBrown)
            }
        }
    )
}
