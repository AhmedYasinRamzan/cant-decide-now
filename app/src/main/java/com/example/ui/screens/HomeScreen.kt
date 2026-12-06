package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AcademicItemEntity
import com.example.data.model.AcademicCategory
import com.example.data.model.AcademicClassifier
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.ListenerStatus
import com.example.data.model.TestResultState
import com.example.data.model.VerificationTestItem
import com.example.ui.components.AppCard
import com.example.ui.components.FigmaMessageCard
import com.example.ui.components.FigmaPageHeader
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LiquidGlassVariant
import com.example.ui.components.PermissionSetupCard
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
import com.example.ui.viewmodel.DashboardUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: DashboardUiState,
    checklist: List<VerificationTestItem>,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestRebind: () -> Unit,
    onViewAllMessages: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenGroups: () -> Unit = {},
    onOpenDiagnostics: () -> Unit,
    onOpenChecklist: () -> Unit,
    onNotificationClick: (Long) -> Unit,
    academicItems: List<AcademicItemEntity> = emptyList(),
    onOpenAcademicItem: (Long) -> Unit = {},
    onToggleAcademicItemCompleted: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val recentMessages = uiState.allNotifications.take(3)
    val passedChecks = checklist.count { it.state == TestResultState.PASSED }
    val dateLabel = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
    }
    val todayIso = remember { LocalDate.now().toString() }
    val activeActionableTasks = remember(academicItems) {
        academicItems.filter { it.isActionableTask && it.statusEnum() == AcademicItemStatus.ACTIVE }
    }
    val overdueCount = remember(activeActionableTasks, todayIso) {
        activeActionableTasks.count { !it.dueDateLocal.isNullOrBlank() && it.dueDateLocal < todayIso }
    }
    val needsReviewCount = remember(academicItems) {
        academicItems.count { it.needsReview && it.statusEnum() != AcademicItemStatus.DISMISSED }
    }
    val upNextTasks = remember(activeActionableTasks) {
        activeActionableTasks.take(4)
    }
    val recentAcademicInfo = remember(academicItems) {
        academicItems.filter { !it.isActionableTask || it.statusEnum() == AcademicItemStatus.CANCELLED }.take(2)
    }
    val assignmentCount = remember(academicItems, uiState.allNotifications) {
        if (academicItems.isNotEmpty()) {
            academicItems.count { it.itemTypeEnum() == AcademicItemType.ASSIGNMENT || it.itemTypeEnum() == AcademicItemType.PROJECT }
        } else {
            uiState.allNotifications.count { AcademicClassifier.classify(it) == AcademicCategory.ASSIGNMENT }
        }
    }
    val quizCount = remember(academicItems, uiState.allNotifications) {
        if (academicItems.isNotEmpty()) {
            academicItems.count { it.itemTypeEnum() == AcademicItemType.QUIZ }
        } else {
            uiState.allNotifications.count { AcademicClassifier.classify(it) == AcademicCategory.QUIZ }
        }
    }
    val examCount = remember(academicItems, uiState.allNotifications) {
        if (academicItems.isNotEmpty()) {
            academicItems.count { it.itemTypeEnum() == AcademicItemType.EXAM || it.itemTypeEnum() == AcademicItemType.PRESENTATION }
        } else {
            uiState.allNotifications.count { AcademicClassifier.classify(it) == AcademicCategory.EXAM }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("home_list"),
            contentPadding = PaddingValues(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.md, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            item(key = "home_header") {
                FigmaPageHeader(
                    eyebrow = dateLabel,
                    title = stringResource(R.string.app_name),
                    trailingContent = {
                        Surface(
                            onClick = {
                                when {
                                    !uiState.listenerStatus.isPermissionGranted -> onOpenNotificationSettings()
                                    !uiState.listenerStatus.isServiceConnected -> onRequestRebind()
                                    else -> onOpenDiagnostics()
                                }
                            },
                            shape = CircleShape,
                            color = FigmaBrown,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .size(41.dp)
                                .testTag("home_header_status_badge")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "UG",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                )
            }

            item(key = "monitor_hero_card") {
                MonitorHeroCard(
                    listenerStatus = uiState.listenerStatus,
                    lastCapturedAt = uiState.stats.lastCapturedAt,
                    uniqueCount = uiState.uniqueMessagesCount,
                    onClick = {
                        when {
                            !uiState.listenerStatus.isPermissionGranted -> onOpenNotificationSettings()
                            !uiState.listenerStatus.isServiceConnected -> onRequestRebind()
                            else -> onOpenDiagnostics()
                        }
                    }
                )
            }

            if (!uiState.listenerStatus.isPermissionGranted) {
                item(key = "permission_setup") {
                    PermissionSetupCard(
                        onOpenSettings = onOpenNotificationSettings,
                        onOpenAppInfo = onOpenAppInfo
                    )
                }
            }

            item(key = "stats_grid") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FigmaHomeStatCard(
                        label = "Captured",
                        value = uiState.uniqueMessagesCount.toString(),
                        caption = "${uiState.stats.totalNotificationsCaptured} events · ${uiState.stats.duplicatesFiltered} dupes",
                        captionColor = FigmaGreenText,
                        arcColor = FigmaGreen.copy(alpha = 0.14f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metric_unique_messages")
                    )
                    FigmaHomeStatCard(
                        label = "Today",
                        value = uiState.todayCapturedCount.toString(),
                        caption = "${uiState.stats.removalsTracked} cleared",
                        captionColor = FigmaRed,
                        arcColor = FigmaOrange.copy(alpha = 0.15f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metric_today_captured")
                    )
                }
            }

            item(key = "academic_overview") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.home_academic_overview_title),
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = onOpenTasks
                    )
                    LiquidGlassSurface(
                        variant = LiquidGlassVariant.FROSTED_CARD,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(vertical = 14.dp)
                        ) {
                            OverviewStripItem(
                                icon = Icons.AutoMirrored.Outlined.Assignment,
                                iconBg = RoseContainer,
                                iconTint = FigmaRed,
                                count = assignmentCount,
                                label = "Assignments",
                                onClick = onOpenTasks,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(FigmaLine)
                            )
                            OverviewStripItem(
                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                iconBg = GoldContainer,
                                iconTint = FigmaOrangeText,
                                count = quizCount,
                                label = "Quizzes",
                                onClick = onOpenTasks,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(FigmaLine)
                            )
                            OverviewStripItem(
                                icon = Icons.Outlined.School,
                                iconBg = FigmaSoft,
                                iconTint = FigmaBrown,
                                count = examCount,
                                label = "Exams",
                                onClick = onOpenTasks,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (upNextTasks.isNotEmpty()) {
                item(key = "home_up_next_header") {
                    SectionHeader(
                        title = "Up next (${activeActionableTasks.size} active · $overdueCount overdue · $needsReviewCount review)",
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = onOpenTasks
                    )
                }
                item(key = "home_up_next_list") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.testTag("home_up_next_list")
                    ) {
                        upNextTasks.forEach { task ->
                            PersistedAcademicItemCard(
                                item = task,
                                isOverdue = !task.dueDateLocal.isNullOrBlank() && task.dueDateLocal < todayIso,
                                onToggle = { onToggleAcademicItemCompleted(task.id) },
                                onOpenDetail = { onOpenAcademicItem(task.id) }
                            )
                        }
                    }
                }
            }

            if (recentAcademicInfo.isNotEmpty()) {
                item(key = "home_academic_info_header") {
                    SectionHeader(
                        title = "Academic notices & updates",
                        actionLabel = stringResource(R.string.home_see_all),
                        onActionClick = onOpenTasks
                    )
                }
                item(key = "home_academic_info_list") {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        recentAcademicInfo.forEach { notice ->
                            PersistedAcademicItemCard(
                                item = notice,
                                isOverdue = false,
                                onToggle = {},
                                onOpenDetail = { onOpenAcademicItem(notice.id) }
                            )
                        }
                    }
                }
            }

            item(key = "recent_header") {
                SectionHeader(
                    title = stringResource(R.string.home_recent_title),
                    actionLabel = if (uiState.allNotifications.isNotEmpty()) {
                        stringResource(R.string.home_view_all)
                    } else {
                        null
                    },
                    onActionClick = onViewAllMessages
                )
            }

            if (recentMessages.isEmpty()) {
                item(key = "home_empty_recent") {
                    AppCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = RoseContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Inbox,
                                        contentDescription = null,
                                        tint = FigmaRed,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.empty_captures_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = FigmaBrown
                            )
                            Text(
                                text = stringResource(R.string.empty_captures_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = FigmaMuted
                            )
                        }
                    }
                }
            } else {
                item(key = "recent_messages_list") {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        recentMessages.forEach { message ->
                            FigmaMessageCard(
                                entity = message,
                                compact = true,
                                onClick = { onNotificationClick(message.id) }
                            )
                        }
                    }
                }
            }

            item(key = "groups_quick_row") {
                val hasSelected = uiState.selectedGroupCount > 0
                LiquidGlassSurface(
                    onClick = onOpenGroups,
                    variant = LiquidGlassVariant.FROSTED_CARD,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("home_groups_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasSelected) StatusActiveContainer else RoseContainer,
                            modifier = Modifier.size(33.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Group,
                                    contentDescription = null,
                                    tint = if (hasSelected) FigmaGreenText else FigmaRed,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_groups_title),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = FigmaBrown
                            )
                            Text(
                                text = if (uiState.discoveredGroupCount == 0) {
                                    "Groups appear here as WhatsApp messages arrive"
                                } else {
                                    "${uiState.selectedGroupCount} selected · ${uiState.discoveredGroupCount} discovered"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = FigmaMuted
                            )
                        }
                        StatusPill(
                            label = if (hasSelected) "${uiState.selectedGroupCount} active" else "Select",
                            tone = if (hasSelected) PillTone.GREEN else PillTone.ORANGE
                        )
                    }
                }
            }

            item(key = "system_health_row") {
                val healthy = uiState.listenerStatus.isPermissionGranted &&
                    uiState.listenerStatus.isServiceConnected
                LiquidGlassSurface(
                    onClick = onOpenDiagnostics,
                    variant = LiquidGlassVariant.FROSTED_CARD,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("home_system_health_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (healthy) StatusActiveContainer else GoldContainer,
                            modifier = Modifier.size(33.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.MonitorHeart,
                                    contentDescription = null,
                                    tint = if (healthy) FigmaGreenText else FigmaOrangeText,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "System health",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = FigmaBrown
                            )
                            Text(
                                text = if (healthy) {
                                    "All services operating normally"
                                } else {
                                    "Tap to inspect diagnostics & binding"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = FigmaMuted
                            )
                        }
                        StatusPill(
                            label = if (healthy) "Healthy" else "Needs check",
                            tone = if (healthy) PillTone.GREEN else PillTone.ORANGE
                        )
                    }
                }
            }

            item(key = "checklist_quick_card") {
                LiquidGlassSurface(
                    onClick = onOpenChecklist,
                    variant = LiquidGlassVariant.FROSTED_CARD,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("home_checklist_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = FigmaSoft,
                            modifier = Modifier.size(33.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.FactCheck,
                                    contentDescription = null,
                                    tint = FigmaBrown,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_checklist_title),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = FigmaBrown
                            )
                            Text(
                                text = stringResource(R.string.home_checklist_subtitle),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = FigmaMuted
                            )
                        }
                        StatusPill(
                            label = "$passedChecks/${checklist.size}",
                            tone = if (passedChecks == checklist.size) PillTone.GREEN else PillTone.NEUTRAL
                        )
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
private fun MonitorHeroCard(
    listenerStatus: ListenerStatus,
    lastCapturedAt: Long?,
    uniqueCount: Int,
    onClick: () -> Unit
) {
    val isGranted = listenerStatus.isPermissionGranted
    val isConnected = listenerStatus.isServiceConnected

    val eyebrow = when {
        !isGranted -> "Permission required"
        !isConnected -> "Access granted · Disconnected"
        else -> "Monitoring active"
    }
    val headline = when {
        !isGranted -> "Enable Notification Access"
        !isConnected -> "Tap to rebind listener"
        uniqueCount == 0 -> "Ready for incoming messages"
        else -> "$uniqueCount unique messages captured"
    }
    val dotColor = when {
        !isGranted -> FigmaRed
        !isConnected -> FigmaOrange
        else -> FigmaGreen
    }
    val footLabel = when {
        !isGranted -> "Access disabled"
        !isConnected -> "Listener disconnected"
        else -> "Listener connected"
    }
    val lastCaptureLabel = if (lastCapturedAt != null) {
        DateTimeFormatterUtil.formatShort(lastCapturedAt)
    } else {
        "Never"
    }

    LiquidGlassSurface(
        onClick = onClick,
        variant = LiquidGlassVariant.SMOKED_DARK,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_monitor_card")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Box(modifier = Modifier.size(45.dp)) {
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = FigmaOrange,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .border(2.dp, FigmaBrown, CircleShape)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = Color(0xFFD8D1C6),
                        maxLines = 1
                    )
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color(0xFFA69E94)
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 16.dp, bottom = 13.dp),
                thickness = 1.dp,
                color = Color.White.copy(alpha = 0.11f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = footLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                        color = Color(0xFFCDC5B8)
                    )
                }
                Text(
                    text = "Last capture: $lastCaptureLabel",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun FigmaHomeStatCard(
    label: String,
    value: String,
    caption: String,
    captionColor: Color,
    arcColor: Color,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier.height(106.dp),
        variant = LiquidGlassVariant.FROSTED_CARD,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 3.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = arcColor,
                    radius = 25.dp.toPx(),
                    center = Offset(size.width - 8.dp.toPx(), size.height - 6.dp.toPx()),
                    style = Stroke(width = 11.dp.toPx())
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 15.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = FigmaMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = value,
                        style = MaterialTheme.typography.headlineMedium,
                        color = FigmaBrown
                    )
                }
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = captionColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OverviewStripItem(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    count: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(11.dp),
            color = iconBg,
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
            color = FigmaBrown
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = FigmaMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
