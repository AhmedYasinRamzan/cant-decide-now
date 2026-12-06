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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.ListenerStatus
import com.example.data.model.TestResultState
import com.example.data.model.VerificationTestItem
import com.example.ui.components.FigmaPageHeader
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LiquidGlassVariant
import com.example.ui.components.PillTone
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    listenerStatus: ListenerStatus,
    checklist: List<VerificationTestItem>,
    diagnosticEventCount: Int,
    uniqueStoredCount: Int,
    hasCapturedData: Boolean,
    discoveredGroupCount: Int = 0,
    selectedGroupCount: Int = 0,
    academicItemCount: Int = 0,
    onOpenGroupManagement: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestRebind: () -> Unit,
    onOpenDeveloperDiagnostics: () -> Unit,
    onOpenSimulationLab: () -> Unit = {},
    onOpenTestingChecklist: () -> Unit,
    onClearAll: () -> Unit,
    onClearAllAcademicData: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    var showClearAcademicConfirm by remember { mutableStateOf(false) }
    var showOxygenGuide by remember { mutableStateOf(false) }
    val passedCount = checklist.count { it.state == TestResultState.PASSED }

    val isProtectedAndActive = listenerStatus.isPermissionGranted && listenerStatus.isServiceConnected

    if (showClearConfirm) {
        ModalBottomSheet(
            onDismissRequest = { showClearConfirm = false },
            containerColor = FigmaSurface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = RoseContainer,
                    modifier = Modifier.size(47.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = FigmaRed,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.action_clear_confirm_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = FigmaBrown,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.action_clear_confirm_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = FigmaMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FigmaRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_clear_all_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Button(
                    onClick = { showClearConfirm = false },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FigmaSoft,
                        contentColor = FigmaBrown
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cancel_clear_all_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }

    if (showClearAcademicConfirm) {
        ModalBottomSheet(
            onDismissRequest = { showClearAcademicConfirm = false },
            containerColor = FigmaSurface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = RoseContainer,
                    modifier = Modifier.size(47.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = FigmaRed,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = "Clear all academic data?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = FigmaBrown,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "This permanently deletes all extracted and manual academic tasks, notices, and linked source records. This cannot be undone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FigmaMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        showClearAcademicConfirm = false
                        onClearAllAcademicData()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FigmaRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_clear_academic_button")
                ) {
                    Text(
                        text = "Delete all academic data",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Button(
                    onClick = { showClearAcademicConfirm = false },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FigmaSoft,
                        contentColor = FigmaBrown
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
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
                .testTag("settings_list"),
            contentPadding = PaddingValues(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.md, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "settings_header") {
                FigmaPageHeader(
                    eyebrow = stringResource(R.string.app_name),
                    title = stringResource(R.string.nav_settings)
                )
            }

            item(key = "settings_hero_status") {
                LiquidGlassSurface(
                    variant = LiquidGlassVariant.SMOKED_DARK,
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(17.dp),
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.09f),
                            modifier = Modifier.size(43.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = if (isProtectedAndActive) FigmaGreen else FigmaOrange,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPill(
                                label = when {
                                    isProtectedAndActive -> "Protected & active"
                                    listenerStatus.isPermissionGranted -> "Access granted · Rebind needed"
                                    else -> "Permission needed"
                                },
                                tone = when {
                                    isProtectedAndActive -> PillTone.GREEN
                                    listenerStatus.isPermissionGranted -> PillTone.ORANGE
                                    else -> PillTone.RED
                                }
                            )
                            Text(
                                text = if (isProtectedAndActive) "Monitoring is ready" else "Listener needs attention",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = when {
                                    isProtectedAndActive -> "Notification access is enabled and your listener is connected."
                                    listenerStatus.isPermissionGranted -> "Permission is granted. Tap Request Rebind below if the OS unbound the service."
                                    else -> "Enable Android Notification Access so incoming WhatsApp notices are captured locally."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = Color(0xFFCFC6BA)
                            )
                        }
                    }
                }
            }

            item(key = "monitoring_header") {
                Spacer(modifier = Modifier.height(2.dp))
                SectionHeader(title = "Monitoring")
            }

            item(key = "monitoring_group") {
                SettingsGroupCard {
                    FigmaSettingsRow(
                        icon = Icons.Filled.Group,
                        title = stringResource(R.string.settings_groups_title),
                        detail = if (discoveredGroupCount == 0) {
                            stringResource(R.string.settings_groups_subtitle)
                        } else {
                            "$selectedGroupCount selected · $discoveredGroupCount discovered"
                        },
                        badgeLabel = "$selectedGroupCount/$discoveredGroupCount",
                        badgeTone = if (selectedGroupCount > 0) PillTone.GREEN else PillTone.ORANGE,
                        onClick = onOpenGroupManagement,
                        testTag = "settings_groups_card"
                    )
                    HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                    FigmaSettingsRow(
                        icon = Icons.Filled.Notifications,
                        title = "Notification access",
                        detail = if (listenerStatus.isPermissionGranted) "Permission granted" else "Tap to enable access",
                        badgeLabel = if (listenerStatus.isPermissionGranted) "On" else "Off",
                        badgeTone = if (listenerStatus.isPermissionGranted) PillTone.GREEN else PillTone.RED,
                        onClick = onOpenNotificationSettings,
                        testTag = "open_notification_settings_button"
                    )
                    HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                    FigmaSettingsRow(
                        icon = Icons.Filled.MonitorHeart,
                        title = stringResource(R.string.permission_rebind_button),
                        detail = if (listenerStatus.isServiceConnected) {
                            "Listener bound to OS"
                        } else {
                            "Tap to rebind notification service"
                        },
                        badgeLabel = if (listenerStatus.isServiceConnected) "Connected" else "Offline",
                        badgeTone = if (listenerStatus.isServiceConnected) PillTone.GREEN else PillTone.ORANGE,
                        enabled = listenerStatus.isPermissionGranted,
                        onClick = onRequestRebind,
                        testTag = "settings_rebind_button"
                    )
                    HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                    FigmaSettingsRow(
                        icon = Icons.Outlined.AdminPanelSettings,
                        title = stringResource(R.string.permission_open_app_info_button),
                        detail = "Allow restricted settings on Android 13/14",
                        onClick = onOpenAppInfo,
                        testTag = "open_restricted_app_info_button"
                    )
                    HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                    FigmaSettingsRow(
                        icon = Icons.Filled.BatterySaver,
                        title = "Background & OxygenOS guide",
                        detail = if (showOxygenGuide) "Tap to collapse reliability steps" else "Unrestricted battery & auto-launch tips",
                        onClick = { showOxygenGuide = !showOxygenGuide },
                        testTag = "open_battery_settings_button"
                    )
                    if (showOxygenGuide) {
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.diagnostics_oxygen_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = FigmaMuted
                            )
                            Surface(
                                onClick = onOpenAppInfo,
                                shape = RoundedCornerShape(10.dp),
                                color = FigmaSoft,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        tint = FigmaBrown,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.diagnostics_battery_button),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = FigmaBrown
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "developer_header") {
                Spacer(modifier = Modifier.height(2.dp))
                SectionHeader(title = "Developer")
            }

            item(key = "developer_group") {
                SettingsGroupCard {
                    FigmaSettingsRow(
                        icon = Icons.Filled.Code,
                        title = stringResource(R.string.settings_developer_diagnostics_title),
                        detail = "System health, statistics and logs",
                        badgeLabel = "$diagnosticEventCount logs",
                        badgeTone = PillTone.NEUTRAL,
                        onClick = onOpenDeveloperDiagnostics,
                        testTag = "settings_developer_diagnostics_card"
                    )
                    if (BuildConfig.DEBUG) {
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        FigmaSettingsRow(
                            icon = Icons.Filled.Science,
                            title = "Simulation Lab",
                            detail = "Isolated sandbox scenarios, WhatsApp .txt import & JSON export",
                            badgeLabel = "Sandbox",
                            badgeTone = PillTone.ORANGE,
                            onClick = onOpenSimulationLab,
                            testTag = "settings_simulation_lab_card"
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                    FigmaSettingsRow(
                        icon = Icons.AutoMirrored.Outlined.FactCheck,
                        title = stringResource(R.string.settings_verification_title),
                        detail = stringResource(R.string.settings_verification_subtitle),
                        badgeLabel = "$passedCount/${checklist.size}",
                        badgeTone = if (passedCount == checklist.size) PillTone.GREEN else PillTone.ORANGE,
                        onClick = onOpenTestingChecklist,
                        testTag = "settings_checklist_card"
                    )
                }
            }

            item(key = "privacy_header") {
                Spacer(modifier = Modifier.height(2.dp))
                SectionHeader(title = "Privacy & data")
            }

            item(key = "privacy_group") {
                SettingsGroupCard {
                    FigmaSettingsRow(
                        icon = Icons.Outlined.Lock,
                        title = "Privacy",
                        detail = stringResource(R.string.settings_privacy_body),
                        showChevron = false,
                        onClick = {}
                    )
                    HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                    FigmaSettingsRow(
                        icon = Icons.Outlined.Storage,
                        title = "Data management",
                        detail = "$uniqueStoredCount unique captures stored locally · ${stringResource(R.string.capture_scope_notice)}",
                        showChevron = false,
                        onClick = {}
                    )
                    HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                    FigmaSettingsRow(
                        icon = Icons.Filled.DeleteSweep,
                        title = "Clear captured WhatsApp data",
                        detail = "Remove captured messages & logs (keeps academic tasks & source traceability)",
                        danger = true,
                        enabled = hasCapturedData,
                        onClick = { showClearConfirm = true },
                        testTag = "clear_all_button"
                    )
                    HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                    FigmaSettingsRow(
                        icon = Icons.Filled.DeleteSweep,
                        title = "Clear all academic data",
                        detail = "Permanently delete all $academicItemCount academic items & linked sources",
                        danger = true,
                        enabled = academicItemCount > 0,
                        onClick = { showClearAcademicConfirm = true },
                        testTag = "clear_all_academic_button"
                    )
                }
            }

            item(key = "about_header") {
                Spacer(modifier = Modifier.height(2.dp))
                SectionHeader(title = "About")
            }

            item(key = "about_group") {
                SettingsGroupCard {
                    FigmaSettingsRow(
                        icon = Icons.Outlined.Info,
                        title = "About ${stringResource(R.string.app_name)}",
                        detail = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        showChevron = false,
                        onClick = {}
                    )
                }
            }

            item(key = "settings_footer") {
                Text(
                    text = "Made for focused university life.\nYour messages stay on this device.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = Color(0xFF9D958C),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = AppSpacing.lg)
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    content: @Composable () -> Unit
) {
    LiquidGlassSurface(
        variant = LiquidGlassVariant.FROSTED_CARD,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun FigmaSettingsRow(
    icon: ImageVector,
    title: String,
    detail: String?,
    onClick: () -> Unit,
    badgeLabel: String? = null,
    badgeTone: PillTone = PillTone.GREEN,
    danger: Boolean = false,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    testTag: String? = null
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 13.dp, vertical = 11.dp)
        .let { if (testTag != null) it.testTag(testTag) else it }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (danger) RoseContainer else FigmaSoft,
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when {
                        danger && enabled -> FigmaRed
                        danger -> FigmaRed.copy(alpha = 0.45f)
                        enabled -> FigmaBrown
                        else -> FigmaMuted.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = when {
                    danger && enabled -> FigmaRed
                    danger -> FigmaRed.copy(alpha = 0.5f)
                    enabled -> FigmaBrown
                    else -> FigmaMuted.copy(alpha = 0.55f)
                }
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = FigmaMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (badgeLabel != null) {
            StatusPill(label = badgeLabel, tone = badgeTone)
        }

        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color(0xFFA69E94),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
