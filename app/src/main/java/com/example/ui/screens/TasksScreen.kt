package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CoPresent
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AcademicCategory
import com.example.data.model.AcademicTaskItem
import com.example.ui.components.FigmaPageHeader
import com.example.ui.components.SectionHeader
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
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.StatusActiveContainer
import com.example.ui.util.DateTimeFormatterUtil

private enum class TaskTabFilter {
    UPCOMING,
    COMPLETED
}

@Composable
fun TasksScreen(
    tasks: List<AcademicTaskItem>,
    onToggleCompleted: (Long) -> Unit,
    onOpenTaskMessage: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(TaskTabFilter.UPCOMING) }

    val upcomingTasks = remember(tasks) { tasks.filter { !it.isCompleted } }
    val completedTasks = remember(tasks) { tasks.filter { it.isCompleted } }
    val visibleTasks = if (selectedTab == TaskTabFilter.UPCOMING) upcomingTasks else completedTasks

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("tasks_list"),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "tasks_header") {
                FigmaPageHeader(
                    eyebrow = "${upcomingTasks.size} responsibilities detected",
                    title = "Academic tasks"
                )
            }

            item(key = "tasks_segmented") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FigmaSegmentedTrack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TaskSegmentButton(
                            label = "Upcoming",
                            count = upcomingTasks.size,
                            selected = selectedTab == TaskTabFilter.UPCOMING,
                            onClick = { selectedTab = TaskTabFilter.UPCOMING },
                            testTag = "tasks_tab_upcoming",
                            modifier = Modifier.weight(1f)
                        )
                        TaskSegmentButton(
                            label = "Completed",
                            count = completedTasks.size,
                            selected = selectedTab == TaskTabFilter.COMPLETED,
                            onClick = { selectedTab = TaskTabFilter.COMPLETED },
                            testTag = "tasks_tab_completed",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (selectedTab == TaskTabFilter.UPCOMING && upcomingTasks.isNotEmpty()) {
                val topUrgent = upcomingTasks.firstOrNull { it.isUrgent } ?: upcomingTasks.first()
                item(key = "deadline_callout") {
                    Surface(
                        onClick = { onOpenTaskMessage(topUrgent.notificationId) },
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
                                    text = "Latest detected notice",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = FigmaRed.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = "${topUrgent.category.singularLabel} · ${topUrgent.courseOrGroup}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = FigmaRed,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
                    title = if (selectedTab == TaskTabFilter.UPCOMING) {
                        "Detected from groups"
                    } else {
                        "Finished"
                    }
                )
            }

            if (visibleTasks.isEmpty()) {
                item(key = "tasks_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp, horizontal = AppSpacing.md),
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
                            text = if (selectedTab == TaskTabFilter.COMPLETED) {
                                "Nothing completed yet"
                            } else {
                                "No academic tasks detected yet"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = FigmaBrown
                        )
                        Text(
                            text = if (selectedTab == TaskTabFilter.COMPLETED) {
                                "Completed assignments, quizzes, and exam notices will appear here."
                            } else {
                                "Assignment, quiz, exam, and presentation notices captured from WhatsApp groups appear here automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = FigmaMuted
                        )
                    }
                }
            } else {
                items(items = visibleTasks, key = { it.notificationId }) { task ->
                    AcademicTaskCard(
                        task = task,
                        onToggle = { onToggleCompleted(task.notificationId) },
                        onOpenMessage = { onOpenTaskMessage(task.notificationId) }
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
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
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
private fun AcademicTaskCard(
    task: AcademicTaskItem,
    onToggle: () -> Unit,
    onOpenMessage: () -> Unit
) {
    val categoryIcon = when (task.category) {
        AcademicCategory.ASSIGNMENT -> Icons.AutoMirrored.Outlined.Assignment
        AcademicCategory.QUIZ -> Icons.AutoMirrored.Outlined.HelpOutline
        AcademicCategory.EXAM -> Icons.Outlined.School
        AcademicCategory.PRESENTATION -> Icons.Outlined.CoPresent
        AcademicCategory.OTHER -> Icons.AutoMirrored.Outlined.Assignment
    }

    Surface(
        onClick = onOpenMessage,
        shape = RoundedCornerShape(17.dp),
        color = FigmaSurface,
        border = BorderStroke(1.dp, FigmaLine),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (task.isCompleted) 0.65f else 1f)
            .testTag("task_card_${task.notificationId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggle)
                    .testTag("task_toggle_${task.notificationId}"),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                        .background(
                            color = if (task.isCompleted) FigmaGreen else Color.Transparent,
                            shape = RoundedCornerShape(7.dp)
                        )
                        .border(
                            width = 1.5.dp,
                            color = if (task.isCompleted) FigmaGreen else Color(0xFFC6BEB4),
                            shape = RoundedCornerShape(7.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.isCompleted) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Completed",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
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
                            tint = FigmaRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = task.category.singularLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = FigmaRed
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (task.priorityLabel == "High") RoseContainer else FigmaSoft
                    ) {
                        Text(
                            text = task.priorityLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (task.priorityLabel == "High") FigmaRed else FigmaMuted,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = FigmaBrown,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "${task.courseOrGroup} · ${task.senderName}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = FigmaMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessTime,
                        contentDescription = null,
                        tint = if (task.isUrgent) FigmaRed else FigmaOrangeText,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = DateTimeFormatterUtil.formatShort(task.timestamp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (task.isUrgent) FigmaRed else FigmaOrangeText
                    )
                }
            }
        }
    }
}
