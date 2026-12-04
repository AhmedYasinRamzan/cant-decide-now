package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.data.model.ApprovedGroupDryRunCount
import com.example.data.model.WhitelistDryRunSummary
import com.example.ui.theme.FigmaBrown
import com.example.ui.theme.FigmaGreen
import com.example.ui.theme.FigmaGreenText
import com.example.ui.theme.FigmaLine
import com.example.ui.theme.FigmaMuted
import com.example.ui.theme.FigmaOrangeText
import com.example.ui.theme.FigmaRed
import com.example.ui.theme.FigmaSoft
import com.example.ui.theme.FigmaSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusActiveContainer
import com.example.ui.util.DateTimeFormatterUtil

fun LazyListScope.whitelistDryRunDiagnosticsItems(
    summary: WhitelistDryRunSummary,
    onResetDryRun: () -> Unit
) {
    item(key = "dry_run_section") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dry_run_section"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.diagnostics_dry_run_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = FigmaBrown
                    )
                    Text(
                        text = stringResource(R.string.diagnostics_dry_run_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = FigmaOrangeText
                    )
                }
                TextButton(
                    onClick = onResetDryRun,
                    enabled = summary.totalEvaluated > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reset_dry_run_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = if (summary.totalEvaluated > 0) FigmaRed else FigmaMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.diagnostics_dry_run_reset),
                        color = if (summary.totalEvaluated > 0) FigmaRed else FigmaMuted,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(13.dp),
                color = GoldContainer,
                border = BorderStroke(1.dp, FigmaLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = FigmaOrangeText,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = stringResource(R.string.diagnostics_dry_run_notice),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = FigmaOrangeText
                    )
                }
            }
        }
    }

    item(key = "dry_run_stats_grid") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DryRunStatBox(
                    label = "Approved groups",
                    value = summary.matchedApprovedGroupCount.toString(),
                    caption = "Exact ${summary.matchedExactRawCount} · Norm ${summary.matchedNormalizedCount}",
                    accentColor = FigmaGreenText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dry_run_stat_matched")
                )
                DryRunStatBox(
                    label = "Non-whitelist groups",
                    value = summary.rejectedNonWhitelistedGroupCount.toString(),
                    caption = "Would ignore in Stage 2B",
                    accentColor = FigmaOrangeText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dry_run_stat_non_whitelisted")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DryRunStatBox(
                    label = "Direct / personal",
                    value = summary.rejectedDirectChatCount.toString(),
                    caption = "1-on-1 chats excluded",
                    accentColor = FigmaBrown,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dry_run_stat_direct")
                )
                DryRunStatBox(
                    label = "Summary / system",
                    value = (summary.skippedSummaryCount + summary.ignoredNonConversationCount).toString(),
                    caption = "Sum ${summary.skippedSummaryCount} · Other ${summary.ignoredNonConversationCount}",
                    accentColor = FigmaMuted,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dry_run_stat_summary_other")
                )
            }
        }
    }

    item(key = "dry_run_metadata_card") {
        Surface(
            shape = RoundedCornerShape(17.dp),
            color = FigmaSurface,
            border = BorderStroke(1.dp, FigmaLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 13.dp)) {
                Text(
                    text = stringResource(R.string.diagnostics_dry_run_metadata_title),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = FigmaBrown,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                )
                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                DryRunMetaRow(
                    label = "Evaluated (Posted / Sync)",
                    value = "${summary.totalEvaluated} (${summary.postedEvaluated} posted · ${summary.syncEvaluated} sync)"
                )
                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                DryRunMetaRow(
                    label = "shortcutId present",
                    value = "${summary.shortcutIdPresentCount} / ${summary.totalEvaluated}"
                )
                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                DryRunMetaRow(
                    label = "sbn.tag present",
                    value = "${summary.tagPresentCount} / ${summary.totalEvaluated}"
                )
                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                DryRunMetaRow(
                    label = "MessagingStyle.isGroup",
                    value = "true: ${summary.messagingStyleGroupTrueCount} · false: ${summary.messagingStyleGroupFalseCount}"
                )
                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                DryRunMetaRow(
                    label = "EXTRA_IS_GROUP_CONV",
                    value = "true: ${summary.extraIsGroupTrueCount} · false: ${summary.extraIsGroupFalseCount}"
                )
                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                DryRunMetaRow(
                    label = "Title-only / No-flag match",
                    value = "titleOnly: ${summary.titleOnlyGroupAmbiguityCount} · noFlag: ${summary.matchedWithoutExplicitGroupFlagCount}"
                )
                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                DryRunMetaRow(
                    label = "Last evaluated",
                    value = DateTimeFormatterUtil.formatShort(summary.lastEvaluatedAt),
                    isLast = true
                )
            }
        }
    }

    item(key = "dry_run_groups_header") {
        val verifiedGroups = summary.groupBreakdown.count { it.totalMatches > 0 }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.diagnostics_dry_run_groups_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = FigmaBrown
            )
            Text(
                text = "$verifiedGroups / ${summary.groupBreakdown.size} seen",
                style = MaterialTheme.typography.labelMedium,
                color = if (verifiedGroups == summary.groupBreakdown.size) FigmaGreenText else FigmaMuted
            )
        }
    }

    itemsIndexed(
        items = summary.groupBreakdown,
        key = { _, group -> "dry_run_group_${group.slot}" }
    ) { index, group ->
        val shape = when {
            summary.groupBreakdown.size == 1 -> RoundedCornerShape(17.dp)
            index == 0 -> RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp)
            index == summary.groupBreakdown.lastIndex -> RoundedCornerShape(bottomStart = 17.dp, bottomEnd = 17.dp)
            else -> RoundedCornerShape(0.dp)
        }
        Surface(
            shape = shape,
            color = FigmaSurface,
            border = BorderStroke(0.5.dp, FigmaLine),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dry_run_group_row_${group.slot}")
        ) {
            ApprovedGroupDryRunRow(
                group = group,
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun DryRunStatBox(
    label: String,
    value: String,
    caption: String,
    accentColor: Color,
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
                color = accentColor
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
private fun DryRunMetaRow(
    label: String,
    value: String,
    isLast: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (isLast) 11.dp else 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = FigmaMuted,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = FigmaBrown,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun ApprovedGroupDryRunRow(
    group: ApprovedGroupDryRunCount,
    modifier: Modifier = Modifier
) {
    val matched = group.totalMatches > 0
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (matched) FigmaGreen else Color(0xFFCBC3B8))
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${group.slot}. ${group.canonicalName}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = FigmaBrown,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val metaLine = if (matched) {
                    "exact ${group.exactMatches} · norm ${group.normalizedMatches} · posted ${group.postedMatches} · sync ${group.syncMatches} · scIdHash ${group.distinctShortcutHashCount} · tagHash ${group.distinctTagHashCount}"
                } else {
                    "Awaiting test message on device"
                }
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp
                    ),
                    color = FigmaMuted
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = if (matched) StatusActiveContainer else FigmaSoft
        ) {
            Text(
                text = if (matched) "${group.totalMatches} hits" else "0 hits",
                style = MaterialTheme.typography.labelMedium,
                color = if (matched) FigmaGreenText else FigmaMuted,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
    }
}
