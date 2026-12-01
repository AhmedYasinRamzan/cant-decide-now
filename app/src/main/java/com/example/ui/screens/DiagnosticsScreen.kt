package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DiagnosticLogEntity
import com.example.data.model.DiagnosticLevel
import com.example.data.model.ListenerStatus
import com.example.ui.components.AppCard
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeHeader
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.BrandButtercream
import com.example.ui.theme.BrandForest
import com.example.ui.theme.BrandGold
import com.example.ui.theme.BrandRose
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.util.DateTimeFormatterUtil

@Composable
fun DiagnosticsScreen(
    listenerStatus: ListenerStatus,
    logs: List<DiagnosticLogEntity>,
    onOpenNotificationSettings: () -> Unit,
    onRequestRebind: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            item(key = "large_header") {
                AppleLargeHeader(
                    title = stringResource(R.string.nav_diagnostics)
                )
            }

            item(key = "service_health_header") {
                SectionHeader(title = stringResource(R.string.diagnostics_service_title))
            }

            item(key = "service_health") {
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    Column {
                        DiagRow(
                            label = "Notification Access",
                            value = if (listenerStatus.isPermissionGranted) "Granted" else "Not Granted",
                            statusKind = if (listenerStatus.isPermissionGranted) DiagStatus.POSITIVE else DiagStatus.ALERT
                        )
                        AppleInsetDivider(startIndent = true)
                        DiagRow(
                            label = "Listener Binding",
                            value = if (listenerStatus.isServiceConnected) "Connected" else "Disconnected",
                            statusKind = if (listenerStatus.isServiceConnected) DiagStatus.POSITIVE else DiagStatus.WARN
                        )
                        AppleInsetDivider(startIndent = true)
                        DiagRow("Capture Scope", "Incoming com.whatsapp only")
                        AppleInsetDivider(startIndent = true)
                        DiagRow("Active Shade Items", listenerStatus.activeWhatsAppNotifications.toString())
                        AppleInsetDivider(startIndent = true)
                        DiagRow("Last Connected", DateTimeFormatterUtil.formatShort(listenerStatus.connectedAt))
                        AppleInsetDivider(startIndent = true)
                        DiagRow("Last Disconnected", DateTimeFormatterUtil.formatShort(listenerStatus.disconnectedAt))

                        if (!listenerStatus.isPermissionGranted || !listenerStatus.isServiceConnected) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                                shape = MaterialTheme.shapes.small,
                                color = BrandButtercream.copy(alpha = 0.65f)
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
                                    color = BrandForest,
                                    modifier = Modifier.padding(AppSpacing.md)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            OutlinedButton(
                                onClick = onOpenNotificationSettings,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("diag_notification_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = null,
                                    tint = BrandForest,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Access Settings",
                                    color = BrandForest
                                )
                            }

                            Button(
                                onClick = onRequestRebind,
                                enabled = listenerStatus.isPermissionGranted,
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BrandRose,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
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
                                Text(stringResource(R.string.permission_rebind_button))
                            }
                        }
                    }
                }
            }

            item(key = "logs_header") {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(R.string.diagnostics_logs_title).uppercase()} (${logs.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (logs.isNotEmpty()) {
                        TextButton(
                            onClick = onClearLogs,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = BrandRose,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.diagnostics_clear_logs),
                                color = BrandRose
                            )
                        }
                    }
                }
            }

            if (logs.isEmpty()) {
                item(key = "empty_logs") {
                    AppCard {
                        Text(
                            text = stringResource(R.string.diagnostics_empty_logs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(items = logs, key = { it.id }) { log ->
                    val (badgeBg, badgeFg) = when (log.level) {
                        DiagnosticLevel.ERROR.name -> MaterialTheme.colorScheme.primaryContainer to BrandRose
                        DiagnosticLevel.WARN.name -> BrandButtercream to BrandForest
                        else -> MaterialTheme.colorScheme.tertiaryContainer to BrandForest
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    ) {
                        Column(
                            modifier = Modifier.padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = badgeBg
                                ) {
                                    Text(
                                        text = "${log.level} · ${log.tag}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = badgeFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = DateTimeFormatterUtil.formatLogTime(log.timestamp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = log.message,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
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

private enum class DiagStatus { NEUTRAL, POSITIVE, WARN, ALERT }

@Composable
private fun DiagRow(
    label: String,
    value: String,
    statusKind: DiagStatus = DiagStatus.NEUTRAL
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        when (statusKind) {
            DiagStatus.POSITIVE -> Surface(shape = RoundedCornerShape(50), color = BrandButtercream) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandForest,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            DiagStatus.WARN -> Surface(shape = RoundedCornerShape(50), color = BrandGold.copy(alpha = 0.28f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandForest,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            DiagStatus.ALERT -> Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandRose,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            DiagStatus.NEUTRAL -> Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
