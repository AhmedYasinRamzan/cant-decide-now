package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AcademicItemEntity
import com.example.data.local.AcademicLinkedSourceRow
import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicPriority
import com.example.data.model.DueDateKind
import com.example.ui.components.PillTone
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.FigmaBrown
import com.example.ui.theme.FigmaGreen
import com.example.ui.theme.FigmaGreenText
import com.example.ui.theme.FigmaLine
import com.example.ui.theme.FigmaMuted
import com.example.ui.theme.FigmaOrange
import com.example.ui.theme.FigmaOrangeText
import com.example.ui.theme.FigmaRed
import com.example.ui.theme.FigmaSoft
import com.example.ui.theme.FigmaSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.StatusActiveContainer
import com.example.ui.util.DateTimeFormatterUtil
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AcademicItemDetailScreen(
    item: AcademicItemEntity?,
    sources: List<AcademicLinkedSourceRow>,
    onBack: () -> Unit,
    onToggleCompleted: (Long) -> Unit,
    onMarkReviewed: (Long) -> Unit,
    onUpdateManual: (
        itemId: Long,
        title: String?,
        details: String?,
        updateDetails: Boolean,
        itemType: AcademicItemType?,
        dueDateLocal: String?,
        dueTimeLocal: String?,
        dueDateKind: DueDateKind?,
        updateDueDate: Boolean,
        priority: AcademicPriority?,
        status: AcademicItemStatus?,
        courseOrGroupName: String?
    ) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (item == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Academic item not found",
                    style = MaterialTheme.typography.titleMedium,
                    color = FigmaBrown
                )
                OutlinedButton(onClick = onBack) {
                    Text("Go back", color = FigmaBrown)
                }
            }
        }
        return
    }

    val itemType = item.itemTypeEnum()
    val status = item.statusEnum()
    val priority = item.priorityEnum()
    val isCompleted = status == AcademicItemStatus.COMPLETED

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete academic item?") },
            text = {
                Text("This permanently deletes \"${item.title}\" and cleans up any unreferenced source records.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(item.id)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FigmaRed, contentColor = Color.White),
                    modifier = Modifier.testTag("academic_detail_confirm_delete")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = FigmaBrown)
                }
            }
        )
    }

    if (showEditDialog) {
        EditAcademicItemDialog(
            item = item,
            onDismiss = { showEditDialog = false },
            onSave = { newTitle, newDetails, newType, newDate, newTime, newKind, newPriority, newStatus, newCourse ->
                onUpdateManual(
                    item.id,
                    newTitle,
                    newDetails,
                    true,
                    newType,
                    newDate,
                    newTime,
                    newKind,
                    true,
                    newPriority,
                    newStatus,
                    newCourse
                )
                showEditDialog = false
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
                .testTag("academic_detail_list"),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "detail_top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("academic_detail_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = FigmaBrown
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.courseOrGroupName,
                            style = MaterialTheme.typography.labelSmall,
                            color = FigmaMuted
                        )
                        Text(
                            text = itemType.singularLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = FigmaBrown
                        )
                    }
                    IconButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.testTag("academic_detail_edit_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = FigmaBrown)
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("academic_detail_delete_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = FigmaRed)
                    }
                }
            }

            if (item.needsReview) {
                item(key = "detail_review_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = GoldContainer,
                        border = BorderStroke(1.dp, FigmaOrange.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("academic_detail_review_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = FigmaOrangeText,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Needs manual review",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = FigmaBrown
                                )
                                Text(
                                    text = formatReviewReason(item.reviewReason),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = FigmaMuted
                                )
                            }
                            Button(
                                onClick = { onMarkReviewed(item.id) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaBrown, contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("academic_detail_confirm_review")
                            ) {
                                Text("Confirm", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            item(key = "detail_main_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = FigmaSurface,
                    border = BorderStroke(1.dp, FigmaLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPill(
                                label = itemType.singularLabel,
                                tone = if (item.isActionableTask) PillTone.RED else PillTone.NEUTRAL
                            )
                            StatusPill(
                                label = status.name.lowercase().replaceFirstChar { it.uppercase() },
                                tone = when (status) {
                                    AcademicItemStatus.COMPLETED -> PillTone.GREEN
                                    AcademicItemStatus.CANCELLED -> PillTone.RED
                                    else -> PillTone.ORANGE
                                }
                            )
                            StatusPill(
                                label = "${priority.name.lowercase().replaceFirstChar { it.uppercase() }} priority",
                                tone = if (priority == AcademicPriority.HIGH) PillTone.RED else PillTone.NEUTRAL
                            )
                            if (item.isUserEdited) {
                                StatusPill(label = "Edited", tone = PillTone.GREEN)
                            }
                            if (item.originTypeEnum() == AcademicItemOrigin.USER_MANUAL) {
                                StatusPill(label = "Manual", tone = PillTone.NEUTRAL)
                            }
                        }

                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = FigmaBrown
                        )

                        // Due date & optional explicit time
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccessTime,
                                contentDescription = null,
                                tint = FigmaRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = formatDueDisplay(item),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = FigmaBrown
                            )
                        }

                        if (!item.details.isNullOrBlank()) {
                            HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                            Text(
                                text = item.details,
                                style = MaterialTheme.typography.bodyMedium,
                                color = FigmaBrown
                            )
                        }

                        if (item.isActionableTask) {
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = { onToggleCompleted(item.id) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isCompleted) FigmaSoft else FigmaGreen,
                                    contentColor = if (isCompleted) FigmaBrown else Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("academic_detail_toggle_complete")
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(if (isCompleted) "Reopen task" else "Mark completed")
                            }
                        }
                    }
                }
            }

            item(key = "detail_sources_header") {
                SectionHeader(
                    title = "Source traceability (${sources.size})",
                    modifier = Modifier.testTag("academic_detail_sources_section")
                )
            }

            if (sources.isEmpty()) {
                item(key = "detail_no_sources") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = FigmaSurface,
                        border = BorderStroke(1.dp, FigmaLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (item.originTypeEnum() == AcademicItemOrigin.USER_MANUAL) {
                                "Manually created item — no WhatsApp source message linked."
                            } else {
                                "No linked source records."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = FigmaMuted,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(items = sources, key = { it.linkId }) { src ->
                    SourceTraceCard(source = src)
                }
            }

            item(key = "detail_bottom_spacer") {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }
        }
    }
}

@Composable
private fun SourceTraceCard(source: AcademicLinkedSourceRow) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = FigmaSurface,
        border = BorderStroke(1.dp, FigmaLine),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("academic_source_${source.linkId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Forum,
                        contentDescription = null,
                        tint = FigmaMuted,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${source.groupName} · ${source.senderName}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = FigmaBrown
                    )
                }
                StatusPill(
                    label = source.relationType.replace('_', ' '),
                    tone = PillTone.NEUTRAL
                )
            }
            Text(
                text = DateTimeFormatterUtil.formatFull(source.messageTimestamp),
                style = MaterialTheme.typography.labelSmall,
                color = FigmaMuted
            )
            Text(
                text = source.messageText,
                style = MaterialTheme.typography.bodySmall,
                color = FigmaBrown
            )
            if (source.isTruncatedSource) {
                Text(
                    text = "Source notification may have been truncated by WhatsApp/Android.",
                    style = MaterialTheme.typography.labelSmall,
                    color = FigmaOrangeText
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditAcademicItemDialog(
    item: AcademicItemEntity,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        details: String?,
        type: AcademicItemType,
        dueDateLocal: String?,
        dueTimeLocal: String?,
        dueDateKind: DueDateKind,
        priority: AcademicPriority,
        status: AcademicItemStatus,
        courseOrGroup: String
    ) -> Unit
) {
    var title by remember { mutableStateOf(item.title) }
    var course by remember { mutableStateOf(item.courseOrGroupName) }
    var details by remember { mutableStateOf(item.details.orEmpty()) }
    var dueDate by remember { mutableStateOf(item.dueDateLocal.orEmpty()) }
    var dueTime by remember { mutableStateOf(item.dueTimeLocal.orEmpty()) }
    var selectedType by remember { mutableStateOf(item.itemTypeEnum()) }
    var selectedPriority by remember { mutableStateOf(item.priorityEnum()) }
    var selectedStatus by remember { mutableStateOf(item.statusEnum()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit academic item") },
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
                        modifier = Modifier.fillMaxWidth()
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
                        label = { Text("Instructions / Notes") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dueDate,
                            onValueChange = { dueDate = it },
                            label = { Text("Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueTime,
                            onValueChange = { dueTime = it },
                            label = { Text("Time (HH:mm)") },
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
                item {
                    Text("Status", style = MaterialTheme.typography.labelMedium, color = FigmaMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AcademicItemStatus.entries.forEach { s ->
                            FilterChip(
                                selected = selectedStatus == s,
                                onClick = { selectedStatus = s },
                                label = { Text(s.name, fontSize = 11.sp) }
                            )
                        }
                    }
                }
                if (validationError != null) {
                    item {
                        Text(validationError.orEmpty(), color = FigmaRed, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    if (cleanTitle.isEmpty()) {
                        validationError = "Title cannot be empty."
                        return@Button
                    }
                    val cleanDate = dueDate.trim().ifEmpty { null }
                    val cleanTime = dueTime.trim().ifEmpty { null }
                    if (cleanDate != null && runCatching { LocalDate.parse(cleanDate) }.isFailure) {
                        validationError = "Date must be YYYY-MM-DD (e.g. 2026-12-20)."
                        return@Button
                    }
                    if (cleanTime != null && runCatching { LocalTime.parse(cleanTime) }.isFailure) {
                        validationError = "Time must be 24-hour HH:mm (e.g. 23:59)."
                        return@Button
                    }
                    val kind = when {
                        cleanDate != null && cleanTime != null -> DueDateKind.DATE_AND_TIME
                        cleanDate != null -> DueDateKind.DATE_ONLY
                        else -> DueDateKind.NONE
                    }
                    onSave(
                        cleanTitle,
                        details.trim().ifEmpty { null },
                        selectedType,
                        cleanDate,
                        if (cleanDate != null) cleanTime else null,
                        kind,
                        selectedPriority,
                        selectedStatus,
                        course.trim().ifEmpty { "Manual" }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = FigmaRed, contentColor = Color.White)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FigmaBrown)
            }
        }
    )
}

internal fun formatDueDisplay(item: AcademicItemEntity): String {
    val date = item.dueDateLocal
    val time = item.dueTimeLocal
    return when {
        date != null && time != null -> "Due $date at $time"
        date != null && !item.dueTextRaw.isNullOrBlank() && item.needsReview ->
            "Due $date (${item.dueTextRaw} — verify time)"
        date != null -> "Due $date (no explicit time)"
        !item.dueTextRaw.isNullOrBlank() -> "Due phrase: ${item.dueTextRaw}"
        else -> "No due date detected"
    }
}

internal fun formatReviewReason(reason: String?): String = when (reason) {
    "MISSING_DUE_DATE" -> "No explicit due date was found in the message."
    "AMBIGUOUS_WEEKDAY" -> "Weekday or time wording (such as 'midnight') is ambiguous — please verify."
    "AMBIGUOUS_RELATIVE_DATE" -> "Relative date wording needs confirmation."
    "TRUNCATED_SOURCE_MESSAGE" -> "Source WhatsApp notification may have been truncated."
    "AMBIGUOUS_UPDATE_TARGET" -> "Follow-up deadline update could not be matched to a single task."
    "UNCERTAIN_CLASSIFICATION" -> "Category or wording was uncertain."
    "UPDATED_FROM_FOLLOWUP" -> "Updated automatically from a follow-up message."
    else -> "Please verify extracted date, time, and details."
}
