package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AllInbox
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CaptureStatsEntity
import com.example.data.local.CapturedNotificationEntity
import com.example.data.model.CaptureStatus
import com.example.data.model.ListenerStatus
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.BrandButtercream
import com.example.ui.theme.BrandForest
import com.example.ui.theme.BrandGold
import com.example.ui.theme.BrandRose
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.util.DateTimeFormatterUtil

@Composable
fun AppleLargeHeader(
    title: String,
    subtitle: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.xs, bottom = AppSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            trailingContent()
        }
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
    contentPadding: PaddingValues = PaddingValues(AppSpacing.lg),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(0.75.dp, borderColor),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            content = content
        )
    }
}

@Composable
fun AppleInsetDivider(
    modifier: Modifier = Modifier,
    startIndent: Boolean = false
) {
    HorizontalDivider(
        modifier = modifier.padding(start = if (startIndent) 64.dp else 0.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun LiveCaptureBanner(
    listenerStatus: ListenerStatus,
    onOpenSettings: () -> Unit,
    onRequestRebind: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd
    ) {
        when {
            !listenerStatus.isPermissionGranted -> {
                Surface(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(50),
                    color = BrandRose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("banner_enable_access_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Text(
                            text = "Enable Access",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
            !listenerStatus.isServiceConnected -> {
                Surface(
                    onClick = onRequestRebind,
                    shape = RoundedCornerShape(50),
                    color = BrandForest,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("banner_rebind_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(BrandGold)
                        )
                        Text(
                            text = "Disconnected · Rebind",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BrandGold,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.permission_rebind_button),
                            tint = BrandGold,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            else -> {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = BrandForest
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(BrandButtercream)
                        )
                        Text(
                            text = "Connected · Active",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionSetupCard(
    onOpenSettings: () -> Unit,
    onOpenAppInfo: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AppCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsOff,
                        contentDescription = stringResource(R.string.permission_status_missing),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.permission_setup_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.permission_status_missing),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Text(
            text = stringResource(R.string.permission_setup_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(AppSpacing.md),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = BrandForest,
                    modifier = Modifier.size(18.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = stringResource(R.string.permission_manual_steps_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = BrandForest
                    )
                    Text(
                        text = stringResource(R.string.permission_manual_steps),
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandForest.copy(alpha = 0.85f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Button(
            onClick = onOpenSettings,
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("open_notification_settings_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.permission_setup_button))
        }

        if (onOpenAppInfo != null) {
            OutlinedButton(
                onClick = onOpenAppInfo,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("open_restricted_app_info_button")
            ) {
                Text(
                    text = stringResource(R.string.permission_open_app_info_button),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun MetricsGrid(
    stats: CaptureStatsEntity,
    uniqueMessagesCount: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            MetricTile(
                label = stringResource(R.string.metric_unique_messages),
                value = uniqueMessagesCount.toString(),
                icon = Icons.Filled.MarkChatRead,
                badgeBg = BrandButtercream,
                badgeTint = BrandForest,
                modifier = Modifier
                    .weight(1f)
                    .testTag("metric_unique_messages")
            )
            MetricTile(
                label = stringResource(R.string.metric_total_captured),
                value = stats.totalNotificationsCaptured.toString(),
                icon = Icons.Filled.AllInbox,
                badgeBg = MaterialTheme.colorScheme.primaryContainer,
                badgeTint = BrandRose,
                modifier = Modifier
                    .weight(1f)
                    .testTag("metric_total_captured")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            MetricTile(
                label = stringResource(R.string.metric_duplicates_skipped),
                value = stats.duplicatesFiltered.toString(),
                icon = Icons.Filled.ContentCopy,
                badgeBg = BrandGold.copy(alpha = 0.28f),
                badgeTint = BrandForest,
                modifier = Modifier
                    .weight(1f)
                    .testTag("metric_duplicates_skipped")
            )
            MetricTile(
                label = stringResource(R.string.metric_removals_tracked),
                value = stats.removalsTracked.toString(),
                icon = Icons.Filled.DeleteSweep,
                badgeBg = MaterialTheme.colorScheme.surfaceVariant,
                badgeTint = BrandForest,
                modifier = Modifier
                    .weight(1f)
                    .testTag("metric_removals_tracked")
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    icon: ImageVector,
    badgeBg: Color,
    badgeTint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = badgeTint,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun MessagesGroupedListCard(
    messages: List<CapturedNotificationEntity>,
    onNotificationClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    AppCard(
        modifier = modifier,
        contentPadding = PaddingValues(0.dp)
    ) {
        Column {
            messages.forEachIndexed { index, item ->
                AppleMessageRow(
                    entity = item,
                    onClick = { onNotificationClick(item.id) }
                )
                if (index < messages.lastIndex) {
                    AppleInsetDivider(startIndent = true)
                }
            }
        }
    }
}

@Composable
fun AppleMessageRow(
    entity: CapturedNotificationEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showSenderLine = entity.isGroupConversation ||
        !entity.senderName.equals(entity.groupOrConversationName, ignoreCase = true)
    val status = entity.statusEnum()
    val showSpecialBadge = status != CaptureStatus.NEW || entity.updateCount > 0 || entity.isRemovedFromShade

    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.lg, vertical = 12.dp)
            .testTag("notification_card_${entity.id}"),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        Surface(
            shape = CircleShape,
            color = if (entity.isGroupConversation) {
                BrandButtercream
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (entity.isGroupConversation) {
                        Icons.Filled.Group
                    } else {
                        Icons.Filled.Person
                    },
                    contentDescription = if (entity.isGroupConversation) {
                        "Group conversation"
                    } else {
                        "Direct conversation"
                    },
                    tint = if (entity.isGroupConversation) BrandForest else BrandRose,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = entity.groupOrConversationName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = DateTimeFormatterUtil.formatShort(entity.notificationTimestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (showSenderLine) {
                Text(
                    text = entity.senderName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BrandRose,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = entity.messageText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (showSpecialBadge) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (status != CaptureStatus.NEW) {
                        CaptureStatusBadge(
                            status = status,
                            bundleCount = entity.bundleMessageCount,
                            isRemovedFromShade = false
                        )
                    }
                    if (entity.updateCount > 0) {
                        Text(
                            text = "Seen ${entity.updateCount + 1}x",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (entity.isRemovedFromShade) {
                        Text(
                            text = if (status != CaptureStatus.NEW || entity.updateCount > 0) "· Cleared" else "Cleared",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CapturedNotificationCard(
    entity: CapturedNotificationEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AppCard(
        modifier = modifier,
        contentPadding = PaddingValues(0.dp)
    ) {
        AppleMessageRow(entity = entity, onClick = onClick)
    }
}

@Composable
fun CaptureStatusBadge(
    status: CaptureStatus,
    bundleCount: Int,
    isRemovedFromShade: Boolean,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current

    val (bg, fg, label) = when (status) {
        CaptureStatus.NEW -> Triple(
            BrandButtercream,
            BrandForest,
            status.label
        )
        CaptureStatus.UPDATED -> Triple(
            semantic.infoContainer,
            BrandForest,
            status.label
        )
        CaptureStatus.MULTI_MESSAGE -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            if (bundleCount > 1) "${status.label} ($bundleCount)" else status.label
        )
        CaptureStatus.TRUNCATED -> Triple(
            BrandGold.copy(alpha = 0.30f),
            BrandForest,
            status.label
        )
        CaptureStatus.SUMMARY_ONLY -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            BrandForest,
            status.label
        )
        CaptureStatus.HIDDEN_PREVIEW -> Triple(
            BrandGold.copy(alpha = 0.30f),
            BrandForest,
            status.label
        )
        CaptureStatus.EMPTY,
        CaptureStatus.UNSUPPORTED_FORMAT -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            status.label
        )
        CaptureStatus.SYSTEM_STATUS -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            status.label
        )
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = bg
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                when (status) {
                    CaptureStatus.NEW -> Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(BrandForest)
                    )
                    CaptureStatus.HIDDEN_PREVIEW -> Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(11.dp)
                    )
                    CaptureStatus.TRUNCATED -> Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(11.dp)
                    )
                    CaptureStatus.SUMMARY_ONLY -> Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(11.dp)
                    )
                    CaptureStatus.EMPTY,
                    CaptureStatus.UNSUPPORTED_FORMAT -> Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(11.dp)
                    )
                    CaptureStatus.SYSTEM_STATUS -> Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(11.dp)
                    )
                    else -> Unit
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = fg,
                    maxLines = 1
                )
            }
        }

        if (isRemovedFromShade) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = "Cleared",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    maxLines = 1
                )
            }
        }
    }
}
