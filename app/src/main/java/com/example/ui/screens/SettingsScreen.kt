package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ListenerStatus
import com.example.data.model.TestResultState
import com.example.data.model.VerificationTestItem
import com.example.ui.components.AppCard
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeHeader
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.BrandButtercream
import com.example.ui.theme.BrandForest
import com.example.ui.theme.BrandRose

@Composable
fun SettingsScreen(
    listenerStatus: ListenerStatus,
    checklist: List<VerificationTestItem>,
    hasCapturedData: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestRebind: () -> Unit,
    onOpenTestingChecklist: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    val passedCount = checklist.count { it.state == TestResultState.PASSED }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text(text = stringResource(R.string.action_clear_confirm_title)) },
            text = { Text(text = stringResource(R.string.action_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                    modifier = Modifier.testTag("confirm_clear_all_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = BrandRose,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.testTag("cancel_clear_all_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = BrandForest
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
                .testTag("settings_list"),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            item(key = "large_header") {
                AppleLargeHeader(
                    title = stringResource(R.string.nav_settings)
                )
            }

            item(key = "permissions_header") {
                SectionHeader(title = stringResource(R.string.settings_permissions_title))
            }

            item(key = "permissions_section") {
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    Column {
                        SettingsStatusRow(
                            label = "Notification Access",
                            value = if (listenerStatus.isPermissionGranted) "Granted" else "Not Granted",
                            isPositive = listenerStatus.isPermissionGranted
                        )
                        AppleInsetDivider(startIndent = true)
                        SettingsStatusRow(
                            label = "Listener Binding",
                            value = if (listenerStatus.isServiceConnected) "Connected" else "Disconnected",
                            isPositive = listenerStatus.isServiceConnected
                        )
                        AppleInsetDivider(startIndent = true)
                        SettingsActionRow(
                            icon = Icons.Filled.Settings,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = BrandRose,
                            label = stringResource(R.string.permission_setup_button),
                            onClick = onOpenNotificationSettings,
                            testTag = "open_notification_settings_button"
                        )
                        AppleInsetDivider(startIndent = true)
                        SettingsActionRow(
                            icon = Icons.Outlined.AdminPanelSettings,
                            iconBg = BrandButtercream,
                            iconTint = BrandForest,
                            label = stringResource(R.string.permission_open_app_info_button),
                            onClick = onOpenAppInfo,
                            testTag = "open_restricted_app_info_button"
                        )
                        AppleInsetDivider(startIndent = true)
                        SettingsActionRow(
                            icon = Icons.Filled.Refresh,
                            iconBg = MaterialTheme.colorScheme.surfaceVariant,
                            iconTint = if (listenerStatus.isPermissionGranted) BrandForest
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            label = stringResource(R.string.permission_rebind_button),
                            enabled = listenerStatus.isPermissionGranted,
                            showChevron = false,
                            onClick = onRequestRebind,
                            testTag = "settings_rebind_button"
                        )
                    }
                }
            }

            item(key = "oxygen_header") {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                SectionHeader(title = stringResource(R.string.diagnostics_oxygen_title))
            }

            item(key = "oxygen_os_reliability") {
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Text(
                            text = stringResource(R.string.diagnostics_oxygen_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(AppSpacing.lg)
                        )
                        AppleInsetDivider(startIndent = true)
                        SettingsActionRow(
                            icon = Icons.Filled.BatterySaver,
                            iconBg = BrandButtercream,
                            iconTint = BrandForest,
                            label = stringResource(R.string.diagnostics_battery_button),
                            onClick = onOpenAppInfo,
                            testTag = "open_battery_settings_button"
                        )
                    }
                }
            }

            item(key = "verification_header") {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                SectionHeader(title = stringResource(R.string.home_checklist_title))
            }

            item(key = "verification_checklist_entry") {
                Card(
                    onClick = onOpenTestingChecklist,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_checklist_card"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = BrandButtercream,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.FactCheck,
                                    contentDescription = null,
                                    tint = BrandForest,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_verification_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_verification_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = BrandButtercream
                        ) {
                            Text(
                                text = "$passedCount/${checklist.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandForest,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.settings_verification_title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "privacy_header") {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                SectionHeader(title = stringResource(R.string.settings_privacy_title))
            }

            item(key = "privacy_and_data") {
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.lg),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = BrandForest,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_privacy_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AppleInsetDivider(startIndent = false)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = hasCapturedData) { showClearConfirm = true }
                                .padding(horizontal = AppSpacing.lg, vertical = 14.dp)
                                .testTag("clear_all_button"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = null,
                                tint = if (hasCapturedData) BrandRose
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_clear_all_button),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (hasCapturedData) BrandRose
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }

            item(key = "privacy_footer") {
                Text(
                    text = stringResource(R.string.capture_scope_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = AppSpacing.sm)
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }
        }
    }
}

@Composable
private fun SettingsStatusRow(
    label: String,
    value: String,
    isPositive: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isPositive) BrandButtercream else MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = if (isPositive) BrandForest else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    showChevron: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = AppSpacing.lg, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = iconBg,
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f)
        )
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
