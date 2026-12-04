package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CaptureStatus
import com.example.data.model.DiagnosticLevel
import com.example.ui.components.AppCard
import com.example.ui.components.FigmaPageHeader
import com.example.ui.components.SectionHeader
import com.example.ui.components.whitelistDryRunDiagnosticsItems
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.FigmaBrown
import com.example.ui.theme.FigmaCanvas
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
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.StatusActiveContainer
import com.example.ui.util.DateTimeFormatterUtil
import com.example.ui.viewmodel.DeveloperDiagnosticsUiState
import com.example.ui.viewmodel.DiagnosticLogFilter

@Composable
fun DiagnosticsScreen(
    uiState: DeveloperDiagnosticsUiState,
    onOpenNotificationSettings: () -> Unit,
    onRequestRebind: () -> Unit,
    onRefresh: () -> Unit,
    onSelectLogFilter: (DiagnosticLogFilter) -> Unit,
    onExportDiagnostics: () -> Unit,
    onClearLogs: () -> Unit,
    onConsumeExportMessage: () -> Unit,
    onResetDryRunStats: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    DeveloperDiagnosticsContent(
        uiState = uiState,
        onBack = null,
        onOpenNotificationSettings = onOpenNotificationSettings,
        onRequestRebind = onRequestRebind,
        onRefresh = onRefresh,
        onSelectLogFilter = onSelectLogFilter,
        onExportDiagnostics = onExportDiagnostics,
        onClearLogs = onClearLogs,
        onConsumeExportMessage = onConsumeExportMessage,
        onResetDryRunStats = onResetDryRunStats,
        modifier = modifier
    )
}

@Composable
fun DeveloperDiagnosticsScreen(
    uiState: DeveloperDiagnosticsUiState,
    onOpenNotificationSettings: () -> Unit,
    onRequestRebind: () -> Unit,
    onRefresh: () -> Unit,
    onSelectLogFilter: (DiagnosticLogFilter) -> Unit,
    onExportDiagnostics: () -> Unit,
    onClearLogs: () -> Unit,
    onConsumeExportMessage: () -> Unit,
    onBack: () -> Unit,
    onResetDryRunStats: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = FigmaCanvas,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        DeveloperDiagnosticsContent(
            uiState = uiState,
            onBack = onBack,
            onOpenNotificationSettings = onOpenNotificationSettings,
            onRequestRebind = onRequestRebind,
            onRefresh = onRefresh,
            onSelectLogFilter = onSelectLogFilter,
            onExportDiagnostics = onExportDiagnostics,
            onClearLogs = onClearLogs,
            onConsumeExportMessage = onConsumeExportMessage,
            onResetDryRunStats = onResetDryRunStats,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun DeveloperDiagnosticsContent(
    uiState: DeveloperDiagnosticsUiState,
    onBack: (() -> Unit)?,
    onOpenNotificationSettings: () -> Unit,
    onRequestRebind: () -> Unit,
    onRefresh: () -> Unit,
    onSelectLogFilter: (DiagnosticLogFilter) -> Unit,
    onExportDiagnostics: () -> Unit,
    onClearLogs: () -> Unit,
    onConsumeExportMessage: () -> Unit,
    onResetDryRunStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearLogsDialog by remember { mutableStateOf(false) }

    if (showClearLogsDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogsDialog = false },
            shape = MaterialTheme.shapes.large,
            containerColor = FigmaSurface,
            titleContentColor = FigmaBrown,
            textContentColor = FigmaMuted,
            title = { Text(text = stringResource(R.string.diagnostics_clear_logs_confirm_title)) },
            text = { Text(text = stringResource(R.string.diagnostics_clear_logs_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearLogsDialog = false
                        onClearLogs()
                    },
                    modifier = Modifier.testTag("confirm_clear_logs_button")
                ) {
                    Text(
                        text = stringResource(R.string.diagnostics_clear_logs),
                        color = FigmaRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearLogsDialog = false },
                    modifier = Modifier.testTag("cancel_clear_logs_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = FigmaBrown
                    )
                }
            }
        )
    }

    val listenerStatus = uiState.listenerStatus
    val dbHealthy = uiState.databaseStatus.startsWith("Healthy")
    val allSystemsOperational = listenerStatus.isPermissionGranted &&
        listenerStatus.isServiceConnected &&
        dbHealthy

    val healthyCount = (uiState.statusCounts[CaptureStatus.NEW] ?: 0) +
        (uiState.statusCounts[CaptureStatus.UPDATED] ?: 0) +
        (uiState.statusCounts[CaptureStatus.MULTI_MESSAGE] ?: 0)
    val noticeCount = (uiState.statusCounts[CaptureStatus.SUMMARY_ONLY] ?: 0) +
        (uiState.statusCounts[CaptureStatus.TRUNCATED] ?: 0) +
        (uiState.statusCounts[CaptureStatus.HIDDEN_PREVIEW] ?: 0) +
        (uiState.statusCounts[CaptureStatus.SYSTEM_STATUS] ?: 0)
    val errorCount = (uiState.statusCounts[CaptureStatus.EMPTY] ?: 0) +
        (uiState.statusCounts[CaptureStatus.UNSUPPORTED_FORMAT] ?: 0)
    val totalStatuses = (healthyCount + noticeCount + errorCount).coerceAtLeast(1)
    val successRate = ((healthyCount * 100f) / totalStatuses).let {
        if (healthyCount + noticeCount + errorCount == 0) "100%" else "%.1f%%".format(it)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("diagnostics_list"),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "diag_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    if (onBack != null) {
                        Surface(
                            onClick = onBack,
                            shape = RoundedCornerShape(13.dp),
                            color = FigmaSurface,
                            border = BorderStroke(1.dp, FigmaLine),
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("dev_diagnostics_back_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                                    contentDescription = stringResource(R.string.detail_back),
                                    tint = FigmaBrown,
                                    modifier = Modifier
                                        .padding(start = 5.dp)
                                        .size(18.dp)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        FigmaPageHeader(
                            eyebrow = "Developer tools",
                            title = stringResource(R.string.nav_diagnostics),
                            trailingContent = {
                                Surface(
                                    onClick = onRefresh,
                                    shape = RoundedCornerShape(13.dp),
                                    color = FigmaSurface,
                                    border = BorderStroke(1.dp, FigmaLine),
                                    modifier = Modifier
                                        .size(42.dp)
                                        .testTag(if (onBack != null) "diag_top_refresh_button" else "diag_header_refresh_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = stringResource(R.string.diagnostics_refresh),
                                            tint = FigmaBrown,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }

            item(key = "diag_hero_card") {
                val heroAccent = when {
                    allSystemsOperational -> FigmaGreen
                    listenerStatus.isPermissionGranted -> FigmaOrange
                    else -> FigmaRed
                }
                Surface(
                    shape = RoundedCornerShape(21.dp),
                    color = FigmaBrown,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(53.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(1.dp, heroAccent.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MonitorHeart,
                                    contentDescription = null,
                                    tint = heroAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(heroAccent)
                                    .border(2.dp, FigmaBrown, CircleShape)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "System health",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = heroAccent
                            )
                            Text(
                                text = when {
                                    allSystemsOperational -> "All systems operational"
                                    !listenerStatus.isPermissionGranted -> "Notification access disabled"
                                    !listenerStatus.isServiceConnected -> "Listener awaiting rebind"
                                    else -> "Database check needed"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                                color = Color.White
                            )
                            Text(
                                text = if (uiState.lastRefreshedAt != null) {
                                    "Last checked ${DateTimeFormatterUtil.formatShort(uiState.lastRefreshedAt)}"
                                } else {
                                    "Live Room & service telemetry"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = Color(0xFFBDB4A8)
                            )
                        }
                    }
                }
            }

            // A. System Health
            item(key = "system_health_header") {
                SectionHeader(title = stringResource(R.string.diagnostics_service_title))
            }

            item(key = "system_health_table") {
                Surface(
                    shape = RoundedCornerShape(17.dp),
                    color = FigmaSurface,
                    border = BorderStroke(1.dp, FigmaLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 13.dp)) {
                        DiagTableRow(
                            label = "Notification access",
                            value = if (listenerStatus.isPermissionGranted) "Granted" else "Not granted",
                            tone = if (listenerStatus.isPermissionGranted) DiagTone.GOOD else DiagTone.ALERT
                        )
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        DiagTableRow(
                            label = "Listener connection",
                            value = if (listenerStatus.isServiceConnected) "Connected" else "Disconnected",
                            tone = if (listenerStatus.isServiceConnected) DiagTone.GOOD else DiagTone.WARN
                        )
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        DiagTableRow(
                            label = "Database",
                            value = uiState.databaseStatus,
                            tone = if (dbHealthy) DiagTone.GOOD else DiagTone.NEUTRAL
                        )
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        DiagTableRow(
                            label = "Last successful capture",
                            value = if (uiState.stats.lastCapturedAt != null) {
                                DateTimeFormatterUtil.formatFull(uiState.stats.lastCapturedAt)
                            } else {
                                "Never"
                            }
                        )
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        DiagTableRow(
                            label = "Application",
                            value = "${uiState.appVersionName} (${uiState.appVersionCode})"
                        )
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        DiagTableRow(
                            label = "Environment",
                            value = "Android ${uiState.androidVersion} (API ${uiState.sdkInt}) · ${uiState.manufacturer} ${uiState.model}".trim()
                        )
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        DiagTableRow(
                            label = "Active shade items",
                            value = listenerStatus.activeWhatsAppNotifications.toString()
                        )
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        DiagTableRow(
                            label = "Last connected",
                            value = DateTimeFormatterUtil.formatShort(listenerStatus.connectedAt)
                        )
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        DiagTableRow(
                            label = "Last disconnected",
                            value = DateTimeFormatterUtil.formatShort(listenerStatus.disconnectedAt),
                            isLast = true
                        )

                        if (!listenerStatus.isPermissionGranted || !listenerStatus.isServiceConnected) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (!listenerStatus.isPermissionGranted) RoseContainer else GoldContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (!listenerStatus.isPermissionGranted) {
                                            R.string.diagnostics_troubleshooting_access_missing
                                        } else {
                                            R.string.diagnostics_troubleshooting_disconnected
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (!listenerStatus.isPermissionGranted) FigmaRed else FigmaOrangeText,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 13.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenNotificationSettings,
                                shape = RoundedCornerShape(13.dp),
                                border = BorderStroke(1.dp, FigmaLine),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("diag_notification_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = null,
                                    tint = FigmaBrown,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Access Settings",
                                    color = FigmaBrown,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = onRequestRebind,
                                enabled = listenerStatus.isPermissionGranted,
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FigmaRed,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("diag_rebind_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.permission_rebind_button),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // B. Capture Statistics & Breakdown
            item(key = "stats_header") {
                SectionHeader(title = stringResource(R.string.diagnostics_stats_title))
            }

            item(key = "diag_stats_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FigmaDiagStatBox(
                            label = "Total captured",
                            value = uiState.stats.totalNotificationsCaptured.toString(),
                            caption = "${uiState.uniqueStoredCount} unique stored",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("diag_stat_total_captured")
                        )
                        FigmaDiagStatBox(
                            label = "Duplicates filtered",
                            value = uiState.stats.duplicatesFiltered.toString(),
                            caption = "Deduplicated cleanly",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("diag_stat_duplicates")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FigmaDiagStatBox(
                            label = "Updates processed",
                            value = uiState.stats.updatesProcessed.toString(),
                            caption = "In-place notification updates",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("diag_stat_updates")
                        )
                        FigmaDiagStatBox(
                            label = "Removals tracked",
                            value = uiState.stats.removalsTracked.toString(),
                            caption = "Dismissed / cleared",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("diag_stat_removals")
                        )
                    }
                }
            }

            item(key = "breakdown_summary") {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = FigmaSurface,
                    border = BorderStroke(1.dp, FigmaLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Capture status breakdown (${uiState.uniqueStoredCount} stored)",
                                style = MaterialTheme.typography.labelLarge,
                                color = FigmaBrown
                            )
                            Text(
                                text = "$successRate complete",
                                style = MaterialTheme.typography.labelLarge,
                                color = FigmaGreenText
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            val wGreen = healthyCount.toFloat().coerceAtLeast(if (uiState.uniqueStoredCount == 0) 1f else 0.05f)
                            val wOrange = noticeCount.toFloat().coerceAtLeast(0.03f)
                            val wRed = errorCount.toFloat().coerceAtLeast(0.02f)
                            Box(
                                modifier = Modifier
                                    .weight(wGreen)
                                    .fillMaxHeight()
                                    .background(FigmaGreen)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(wOrange)
                                    .fillMaxHeight()
                                    .background(FigmaOrange)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(wRed)
                                    .fillMaxHeight()
                                    .background(FigmaRed)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            BreakdownLegendDot("Captured $healthyCount", FigmaGreen)
                            BreakdownLegendDot("Partial/Summary $noticeCount", FigmaOrange)
                            BreakdownLegendDot("Empty/Failed $errorCount", FigmaRed)
                        }
                    }
                }
            }

            item(key = "status_table_card") {
                Surface(
                    shape = RoundedCornerShape(17.dp),
                    color = FigmaSurface,
                    border = BorderStroke(1.dp, FigmaLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 13.dp)) {
                        CaptureStatus.entries.forEachIndexed { index, status ->
                            val count = uiState.statusCounts[status] ?: 0
                            StatusBreakdownRow(status = status, count = count)
                            if (index < CaptureStatus.entries.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                            }
                        }
                    }
                }
            }

            // B2. Stage 2A Whitelist Dry-Run Verification
            whitelistDryRunDiagnosticsItems(
                summary = uiState.whitelistDryRunSummary,
                onResetDryRun = onResetDryRunStats
            )

            // C. Recent Events / Filtered Log Viewer
            item(key = "logs_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent events (${uiState.filteredLogs.size}/${uiState.allLogs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = FigmaBrown
                        )
                        TextButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("diag_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = FigmaRed,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.diagnostics_refresh),
                                color = FigmaRed,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        DiagnosticLogFilter.entries.forEach { filter ->
                            val selected = uiState.selectedLogFilter == filter
                            val countForLevel = when (filter) {
                                DiagnosticLogFilter.ALL -> uiState.allLogs.size
                                DiagnosticLogFilter.INFO -> uiState.allLogs.count { it.level == DiagnosticLevel.INFO.name }
                                DiagnosticLogFilter.WARN -> uiState.allLogs.count { it.level == DiagnosticLevel.WARN.name }
                                DiagnosticLogFilter.ERROR -> uiState.allLogs.count { it.level == DiagnosticLevel.ERROR.name }
                            }
                            Surface(
                                onClick = { onSelectLogFilter(filter) },
                                shape = RoundedCornerShape(30.dp),
                                color = if (selected) FigmaRed else FigmaSurface,
                                border = if (selected) null else BorderStroke(1.dp, FigmaLine),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("log_filter_${filter.name.lowercase()}")
                            ) {
                                Text(
                                    text = "${filter.label} ($countForLevel)",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (selected) Color.White else FigmaBrown,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.filteredLogs.isEmpty()) {
                item(key = "empty_logs") {
                    AppCard {
                        Text(
                            text = stringResource(R.string.diagnostics_empty_logs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = FigmaMuted
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = uiState.filteredLogs,
                    key = { _, item -> item.id }
                ) { index, log ->
                    val shape = when {
                        uiState.filteredLogs.size == 1 -> RoundedCornerShape(17.dp)
                        index == 0 -> RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp)
                        index == uiState.filteredLogs.lastIndex -> RoundedCornerShape(bottomStart = 17.dp, bottomEnd = 17.dp)
                        else -> RoundedCornerShape(0.dp)
                    }
                    val (levelBg, levelFg) = when (log.level) {
                        DiagnosticLevel.ERROR.name -> RoseContainer to FigmaRed
                        DiagnosticLevel.WARN.name -> GoldContainer to FigmaOrangeText
                        else -> StatusActiveContainer to FigmaGreenText
                    }
                    Surface(
                        shape = shape,
                        color = FigmaSurface,
                        border = BorderStroke(0.5.dp, FigmaLine),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diag_log_item_${log.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = DateTimeFormatterUtil.formatLogTime(log.timestamp),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp
                                ),
                                color = Color(0xFF9B938A),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = levelBg,
                                modifier = Modifier.width(42.dp)
                            ) {
                                Text(
                                    text = log.level,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = levelFg,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 3.dp, horizontal = 2.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = log.tag,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = FigmaBrown
                                )
                                Text(
                                    text = log.message,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    ),
                                    color = FigmaMuted
                                )
                            }
                        }
                    }
                }
            }

            // D. Actions (Export ZIP, Refresh, Clear Diagnostic Logs)
            item(key = "actions_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Actions")

                    if (uiState.lastExportMessage != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp),
                            color = if (uiState.lastExportMessage.startsWith("Export failed")) {
                                RoseContainer
                            } else {
                                StatusActiveContainer
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = uiState.lastExportMessage,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (uiState.lastExportMessage.startsWith("Export failed")) {
                                        FigmaRed
                                    } else {
                                        FigmaGreenText
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onConsumeExportMessage) {
                                    Text("Dismiss", color = FigmaBrown)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { if (!uiState.isExporting) onExportDiagnostics() },
                            shape = RoundedCornerShape(13.dp),
                            color = FigmaSurface,
                            border = BorderStroke(1.dp, FigmaLine),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("export_diagnostics_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (uiState.isExporting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = FigmaBrown
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Exporting…",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = FigmaBrown
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Archive,
                                        contentDescription = null,
                                        tint = FigmaBrown,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Export diagnostics",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = FigmaBrown,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onRefresh,
                            shape = RoundedCornerShape(13.dp),
                            color = FigmaSurface,
                            border = BorderStroke(1.dp, FigmaLine),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = FigmaBrown,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.diagnostics_refresh),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = FigmaBrown
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = { if (uiState.allLogs.isNotEmpty()) showClearLogsDialog = true },
                        shape = RoundedCornerShape(13.dp),
                        color = Color(0x0DA32100),
                        border = BorderStroke(1.dp, Color(0x21A32100)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("clear_logs_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = FigmaRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Clear diagnostic logs",
                                style = MaterialTheme.typography.labelLarge,
                                color = FigmaRed
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = Color(0xFF958D84),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Personal message content is excluded from diagnostic logs & ZIP exports.",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color(0xFF958D84)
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

private enum class DiagTone { NEUTRAL, GOOD, WARN, ALERT }

@Composable
private fun DiagTableRow(
    label: String,
    value: String,
    tone: DiagTone = DiagTone.NEUTRAL,
    isLast: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (isLast) 12.dp else 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = FigmaMuted,
            modifier = Modifier.padding(end = 10.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (tone != DiagTone.NEUTRAL) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            when (tone) {
                                DiagTone.GOOD -> FigmaGreen
                                DiagTone.WARN -> FigmaOrange
                                DiagTone.ALERT -> FigmaRed
                                DiagTone.NEUTRAL -> FigmaMuted
                            }
                        )
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = when (tone) {
                    DiagTone.GOOD -> FigmaGreenText
                    DiagTone.WARN -> FigmaOrangeText
                    DiagTone.ALERT -> FigmaRed
                    DiagTone.NEUTRAL -> FigmaBrown
                },
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FigmaDiagStatBox(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(15.dp),
        color = FigmaSurface,
        border = BorderStroke(1.dp, FigmaLine)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = FigmaMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 21.sp),
                color = FigmaBrown
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = Color(0xFF9B9389),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BreakdownLegendDot(
    label: String,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = FigmaMuted
        )
    }
}

@Composable
private fun StatusBreakdownRow(
    status: CaptureStatus,
    count: Int
) {
    val dotColor = when (status) {
        CaptureStatus.NEW,
        CaptureStatus.UPDATED,
        CaptureStatus.MULTI_MESSAGE -> FigmaGreen
        CaptureStatus.TRUNCATED,
        CaptureStatus.HIDDEN_PREVIEW,
        CaptureStatus.SUMMARY_ONLY,
        CaptureStatus.SYSTEM_STATUS -> FigmaOrange
        CaptureStatus.EMPTY,
        CaptureStatus.UNSUPPORTED_FORMAT -> FigmaRed
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .testTag("status_count_${status.name}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = FigmaBrown
                )
                Text(
                    text = status.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp
                    ),
                    color = FigmaMuted
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = if (count > 0) StatusActiveContainer else FigmaSoft
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = if (count > 0) FigmaGreenText else FigmaMuted,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}
