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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.DiscoveredGroupEntity
import com.example.data.model.ListenerStatus
import com.example.ui.components.AppCard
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

@Composable
fun GroupManagementScreen(
    discoveredGroups: List<DiscoveredGroupEntity>,
    listenerStatus: ListenerStatus,
    onToggleGroupSelection: (groupId: Long, selected: Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onRequestRebind: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedGroups = remember(discoveredGroups) {
        discoveredGroups.filter { it.isSelected }
    }
    val unselectedGroups = remember(discoveredGroups) {
        discoveredGroups.filterNot { it.isSelected }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("groups_list"),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "groups_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("groups_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.detail_back),
                            tint = FigmaBrown
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.groups_eyebrow),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = FigmaMuted
                        )
                        Text(
                            text = stringResource(R.string.groups_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = FigmaBrown,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item(key = "groups_discovery_status_card") {
                DiscoveryStatusHeroCard(
                    listenerStatus = listenerStatus,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onRequestRebind = onRequestRebind
                )
            }

            item(key = "groups_counts_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GroupCountStatCard(
                        label = stringResource(R.string.groups_stat_selected),
                        count = selectedGroups.size,
                        accentColor = FigmaGreenText,
                        containerColor = StatusActiveContainer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("groups_count_selected")
                    )
                    GroupCountStatCard(
                        label = stringResource(R.string.groups_stat_discovered),
                        count = discoveredGroups.size,
                        accentColor = FigmaBrown,
                        containerColor = FigmaSoft,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("groups_count_discovered")
                    )
                    GroupCountStatCard(
                        label = stringResource(R.string.groups_stat_unselected),
                        count = unselectedGroups.size,
                        accentColor = FigmaOrangeText,
                        containerColor = GoldContainer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("groups_count_unselected")
                    )
                }
            }

            item(key = "groups_limitation_note") {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = FigmaSoft,
                    border = BorderStroke(1.dp, FigmaLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = FigmaBrown,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(17.dp)
                        )
                        Text(
                            text = stringResource(R.string.groups_discovery_note),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = FigmaMuted
                        )
                    }
                }
            }

            if (discoveredGroups.isEmpty()) {
                item(key = "groups_empty_state") {
                    AppCard(modifier = Modifier.testTag("groups_empty_state")) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = RoseContainer,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Groups,
                                        contentDescription = null,
                                        tint = FigmaRed,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.groups_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = FigmaBrown
                            )
                            Text(
                                text = stringResource(R.string.groups_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = FigmaMuted
                            )
                        }
                    }
                }
            } else {
                if (selectedGroups.isNotEmpty()) {
                    item(key = "selected_groups_header") {
                        SectionHeader(
                            title = stringResource(R.string.groups_section_selected, selectedGroups.size)
                        )
                    }
                    items(items = selectedGroups, key = { "selected_${it.id}" }) { group ->
                        DiscoveredGroupRowCard(
                            group = group,
                            onToggle = { selected -> onToggleGroupSelection(group.id, selected) }
                        )
                    }
                }

                if (unselectedGroups.isNotEmpty()) {
                    item(key = "unselected_groups_header") {
                        Spacer(modifier = Modifier.height(2.dp))
                        SectionHeader(
                            title = stringResource(R.string.groups_section_unselected, unselectedGroups.size)
                        )
                    }
                    items(items = unselectedGroups, key = { "unselected_${it.id}" }) { group ->
                        DiscoveredGroupRowCard(
                            group = group,
                            onToggle = { selected -> onToggleGroupSelection(group.id, selected) }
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
private fun DiscoveryStatusHeroCard(
    listenerStatus: ListenerStatus,
    onOpenNotificationSettings: () -> Unit,
    onRequestRebind: () -> Unit
) {
    val isGranted = listenerStatus.isPermissionGranted
    val isConnected = listenerStatus.isServiceConnected

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = FigmaBrown,
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("groups_discovery_status_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = Color.White.copy(alpha = 0.1f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isGranted) Icons.Filled.Group else Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = when {
                                !isGranted -> FigmaOrange
                                isConnected -> FigmaGreen
                                else -> FigmaOrange
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    StatusPill(
                        label = when {
                            !isGranted -> stringResource(R.string.groups_status_permission_needed)
                            !isConnected -> stringResource(R.string.groups_status_rebind_needed)
                            else -> stringResource(R.string.groups_status_active)
                        },
                        tone = when {
                            !isGranted -> PillTone.RED
                            !isConnected -> PillTone.ORANGE
                            else -> PillTone.GREEN
                        }
                    )
                    Text(
                        text = when {
                            !isGranted -> stringResource(R.string.groups_hero_title_no_permission)
                            !isConnected -> stringResource(R.string.groups_hero_title_disconnected)
                            else -> stringResource(R.string.groups_hero_title_active)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = when {
                            !isGranted -> stringResource(R.string.groups_hero_body_no_permission)
                            !isConnected -> stringResource(R.string.groups_hero_body_disconnected)
                            else -> stringResource(R.string.groups_hero_body_active)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = Color(0xFFD5CDC2)
                    )
                }
            }

            if (!isGranted) {
                Button(
                    onClick = onOpenNotificationSettings,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FigmaRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("groups_open_settings_button")
                ) {
                    Text(
                        text = stringResource(R.string.permission_setup_button),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            } else if (!isConnected) {
                Button(
                    onClick = onRequestRebind,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FigmaOrange,
                        contentColor = FigmaBrown
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("groups_rebind_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.permission_rebind_button),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupCountStatCard(
    label: String,
    count: Int,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = FigmaSurface,
        border = BorderStroke(1.dp, FigmaLine)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = containerColor
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                color = FigmaBrown
            )
        }
    }
}

@Composable
private fun DiscoveredGroupRowCard(
    group: DiscoveredGroupEntity,
    onToggle: (Boolean) -> Unit
) {
    val seenLabel = if (group.seenNotificationCount == 1) {
        "1 notification seen"
    } else {
        "${group.seenNotificationCount} notifications seen"
    }

    Surface(
        shape = RoundedCornerShape(17.dp),
        color = FigmaSurface,
        border = BorderStroke(1.dp, if (group.isSelected) FigmaGreen.copy(alpha = 0.5f) else FigmaLine),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { onToggle(!group.isSelected) }
            .testTag("group_card_${group.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = if (group.isSelected) StatusActiveContainer else FigmaSoft,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = null,
                        tint = if (group.isSelected) FigmaGreenText else FigmaMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = group.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = FigmaBrown,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$seenLabel · Last ${DateTimeFormatterUtil.formatShort(group.lastSeenAt)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = FigmaMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusPill(
                    label = if (group.isSelected) {
                        stringResource(R.string.groups_badge_monitored)
                    } else {
                        stringResource(R.string.groups_badge_ignored)
                    },
                    tone = if (group.isSelected) PillTone.GREEN else PillTone.NEUTRAL
                )
            }

            Switch(
                checked = group.isSelected,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = FigmaGreen,
                    uncheckedThumbColor = FigmaMuted,
                    uncheckedTrackColor = FigmaSoft,
                    uncheckedBorderColor = FigmaLine
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("group_toggle_${group.id}")
            )
        }
    }
}
