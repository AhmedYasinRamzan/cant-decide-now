package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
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
import androidx.compose.material.icons.outlined.CoPresent
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.School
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
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.CaptureStatsEntity
import com.example.data.local.CapturedNotificationEntity
import com.example.data.model.AcademicCategory
import com.example.data.model.AcademicClassifier
import com.example.data.model.CaptureStatus
import com.example.data.model.ListenerStatus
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

enum class PillTone {
    GREEN,
    ORANGE,
    RED,
    NEUTRAL
}

@Composable
fun StatusPill(
    label: String,
    tone: PillTone = PillTone.GREEN,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (tone) {
        PillTone.GREEN -> StatusActiveContainer to FigmaGreenText
        PillTone.ORANGE -> GoldContainer to FigmaOrangeText
        PillTone.RED -> RoseContainer to FigmaRed
        PillTone.NEUTRAL -> FigmaSoft to FigmaMuted
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(0.75.dp, fg.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
fun FigmaPageHeader(
    eyebrow: String?,
    title: String,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.xs, bottom = AppSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.18.sp
                    ),
                    color = FigmaMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = FigmaBrown,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            trailingContent()
        }
    }
}

@Composable
fun AppleLargeHeader(
    title: String,
    subtitle: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    FigmaPageHeader(
        eyebrow = subtitle,
        title = title,
        trailingContent = trailingContent,
        modifier = modifier
    )
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    containerColor: Color = FigmaSurface,
    borderColor: Color = FigmaLine,
    contentPadding: PaddingValues = PaddingValues(AppSpacing.lg),
    content: @Composable ColumnScope.() -> Unit
) {
    val useDefaultGlass = containerColor == FigmaSurface && borderColor == FigmaLine
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        variant = LiquidGlassVariant.FROSTED_CARD,
        shape = MaterialTheme.shapes.large,
        tintOverride = if (useDefaultGlass) null else containerColor.copy(alpha = 0.84f),
        borderOverride = if (useDefaultGlass) null else borderColor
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
        modifier = modifier.padding(start = if (startIndent) 60.dp else 0.dp),
        thickness = 1.dp,
        color = FigmaLine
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
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = FigmaBrown
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = FigmaRed
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = FigmaRed,
                        modifier = Modifier.size(16.dp)
                    )
                }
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
                    color = FigmaRed,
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
                    color = FigmaBrown,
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
                                .background(FigmaOrange)
                        )
                        Text(
                            text = "Disconnected · Rebind",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = FigmaOrange,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.permission_rebind_button),
                            tint = FigmaOrange,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            else -> {
                StatusPill(label = "Listener connected", tone = PillTone.GREEN)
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
                shape = RoundedCornerShape(12.dp),
                color = RoseContainer,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsOff,
                        contentDescription = stringResource(R.string.permission_status_missing),
                        tint = FigmaRed,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.permission_setup_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = FigmaBrown
                )
                Text(
                    text = stringResource(R.string.permission_status_missing),
                    style = MaterialTheme.typography.labelMedium,
                    color = FigmaRed
                )
            }
        }

        Text(
            text = stringResource(R.string.permission_setup_body),
            style = MaterialTheme.typography.bodyMedium,
            color = FigmaMuted
        )

        Surface(
            shape = MaterialTheme.shapes.small,
            color = FigmaSoft,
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
                    tint = FigmaBrown,
                    modifier = Modifier.size(18.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = stringResource(R.string.permission_manual_steps_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = FigmaBrown
                    )
                    Text(
                        text = stringResource(R.string.permission_manual_steps),
                        style = MaterialTheme.typography.bodySmall,
                        color = FigmaMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Button(
            onClick = onOpenSettings,
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(
                containerColor = FigmaRed,
                contentColor = Color.White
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
                border = BorderStroke(1.dp, FigmaLine),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("open_restricted_app_info_button")
            ) {
                Text(
                    text = stringResource(R.string.permission_open_app_info_button),
                    color = FigmaBrown
                )
            }
        }
    }
}

@Composable
fun FigmaMessageCard(
    entity: CapturedNotificationEntity,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val status = entity.statusEnum()
    val academicCategory = AcademicClassifier.classify(entity)
    val isUnreadHighlight = !compact && (status == CaptureStatus.NEW || status == CaptureStatus.MULTI_MESSAGE)

    val (iconVector, iconBg, iconTint) = when (academicCategory) {
        AcademicCategory.ASSIGNMENT -> Triple(
            Icons.AutoMirrored.Outlined.Assignment,
            RoseContainer,
            FigmaRed
        )
        AcademicCategory.QUIZ -> Triple(
            Icons.AutoMirrored.Outlined.HelpOutline,
            GoldContainer,
            FigmaOrangeText
        )
        AcademicCategory.PRESENTATION -> Triple(
            Icons.Outlined.CoPresent,
            GoldContainer,
            FigmaOrangeText
        )
        AcademicCategory.EXAM -> Triple(
            Icons.Outlined.School,
            FigmaSoft,
            FigmaBrown
        )
        AcademicCategory.OTHER -> Triple(
            if (entity.isGroupConversation) Icons.Outlined.Notifications else Icons.Filled.Person,
            FigmaSoft,
            FigmaBrown
        )
    }

    val headlineText = entity.messageText
        .lineSequence()
        .firstOrNull { it.isNotBlank() }
        ?.trim()
        ?: entity.groupOrConversationName

    LiquidGlassSurface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("notification_card_${entity.id}"),
        variant = if (isUnreadHighlight) LiquidGlassVariant.ELEVATED_GLASS else LiquidGlassVariant.FROSTED_CARD,
        shape = RoundedCornerShape(if (compact) 17.dp else 20.dp),
        shadowElevation = if (isUnreadHighlight) 4.dp else 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            if (isUnreadHighlight) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(FigmaRed)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (compact) 11.dp else 14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = iconBg,
                    modifier = Modifier.size(35.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = academicCategory.pluralLabel,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entity.groupOrConversationName,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = FigmaMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = DateTimeFormatterUtil.formatShort(entity.notificationTimestamp),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = FigmaMuted,
                            maxLines = 1
                        )
                    }

                    Text(
                        text = headlineText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = FigmaBrown,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!compact && entity.messageText.isNotBlank()) {
                        Text(
                            text = entity.messageText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            ),
                            color = Color(0xFF6F675E),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = if (compact) Arrangement.End else Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!compact) {
                            Text(
                                text = entity.senderName,
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                color = FigmaMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        CaptureStatusBadge(
                            status = status,
                            bundleCount = entity.bundleMessageCount,
                            isRemovedFromShade = entity.isRemovedFromShade
                        )
                    }
                }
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
                badgeBg = StatusActiveContainer,
                badgeTint = FigmaGreenText,
                modifier = Modifier
                    .weight(1f)
                    .testTag("metric_unique_messages")
            )
            MetricTile(
                label = stringResource(R.string.metric_total_captured),
                value = stats.totalNotificationsCaptured.toString(),
                icon = Icons.Filled.AllInbox,
                badgeBg = RoseContainer,
                badgeTint = FigmaRed,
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
                badgeBg = GoldContainer,
                badgeTint = FigmaOrangeText,
                modifier = Modifier
                    .weight(1f)
                    .testTag("metric_duplicates_skipped")
            )
            MetricTile(
                label = stringResource(R.string.metric_removals_tracked),
                value = stats.removalsTracked.toString(),
                icon = Icons.Filled.DeleteSweep,
                badgeBg = FigmaSoft,
                badgeTint = FigmaBrown,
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
    LiquidGlassSurface(
        modifier = modifier,
        variant = LiquidGlassVariant.FROSTED_CARD,
        shape = MaterialTheme.shapes.medium,
        shadowElevation = 2.dp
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
                    shape = RoundedCornerShape(9.dp),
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
                    color = FigmaMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = FigmaBrown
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
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        messages.forEach { item ->
            FigmaMessageCard(
                entity = item,
                onClick = { onNotificationClick(item.id) }
            )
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
            shape = RoundedCornerShape(11.dp),
            color = if (entity.isGroupConversation) StatusActiveContainer else RoseContainer,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (entity.isGroupConversation) Icons.Filled.Group else Icons.Filled.Person,
                    contentDescription = if (entity.isGroupConversation) "Group conversation" else "Direct conversation",
                    tint = if (entity.isGroupConversation) FigmaGreenText else FigmaRed,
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
                    color = FigmaBrown,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text(
                    text = DateTimeFormatterUtil.formatShort(entity.notificationTimestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = FigmaMuted
                )
            }

            if (showSenderLine) {
                Text(
                    text = entity.senderName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = FigmaRed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = entity.messageText,
                style = MaterialTheme.typography.bodyMedium,
                color = FigmaMuted,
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
                            color = FigmaMuted
                        )
                    }
                    if (entity.isRemovedFromShade) {
                        Text(
                            text = "· Cleared",
                            style = MaterialTheme.typography.labelSmall,
                            color = FigmaMuted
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
    FigmaMessageCard(entity = entity, onClick = onClick, modifier = modifier)
}

@Composable
fun CaptureStatusBadge(
    status: CaptureStatus,
    bundleCount: Int,
    isRemovedFromShade: Boolean,
    modifier: Modifier = Modifier
) {
    val (bg, fg, label) = when (status) {
        CaptureStatus.NEW -> Triple(
            RoseContainer,
            FigmaRed,
            "New"
        )
        CaptureStatus.UPDATED -> Triple(
            GoldContainer,
            FigmaOrangeText,
            status.label
        )
        CaptureStatus.MULTI_MESSAGE -> Triple(
            FigmaSoft,
            FigmaBrown,
            if (bundleCount > 1) "${status.label} ($bundleCount)" else status.label
        )
        CaptureStatus.TRUNCATED -> Triple(
            GoldContainer,
            FigmaOrangeText,
            status.label
        )
        CaptureStatus.SUMMARY_ONLY -> Triple(
            FigmaSoft,
            FigmaMuted,
            status.label
        )
        CaptureStatus.HIDDEN_PREVIEW -> Triple(
            GoldContainer,
            FigmaOrangeText,
            status.label
        )
        CaptureStatus.EMPTY,
        CaptureStatus.UNSUPPORTED_FORMAT -> Triple(
            RoseContainer,
            FigmaRed,
            status.label
        )
        CaptureStatus.SYSTEM_STATUS -> Triple(
            StatusActiveContainer,
            FigmaGreenText,
            status.label
        )
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = bg
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (status) {
                    CaptureStatus.NEW -> Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(FigmaRed)
                    )
                    CaptureStatus.HIDDEN_PREVIEW -> Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(10.dp)
                    )
                    CaptureStatus.TRUNCATED -> Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(10.dp)
                    )
                    CaptureStatus.SUMMARY_ONLY -> Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(10.dp)
                    )
                    CaptureStatus.EMPTY,
                    CaptureStatus.UNSUPPORTED_FORMAT -> Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(10.dp)
                    )
                    CaptureStatus.SYSTEM_STATUS -> Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(10.dp)
                    )
                    else -> Unit
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = fg,
                    maxLines = 1
                )
            }
        }

        if (isRemovedFromShade) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = FigmaSoft
            ) {
                Text(
                    text = "Cleared",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                    color = FigmaMuted,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    maxLines = 1
                )
            }
        }
    }
}
