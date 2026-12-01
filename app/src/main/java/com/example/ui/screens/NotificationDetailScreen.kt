package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CapturedNotificationEntity
import com.example.data.model.CaptureStatus
import com.example.ui.components.AppCard
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.CaptureStatusBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.BrandButtercream
import com.example.ui.theme.BrandForest
import com.example.ui.theme.BrandRose
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.util.DateTimeFormatterUtil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationDetailScreen(
    entity: CapturedNotificationEntity?,
    onBack: () -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val copiedMsg = stringResource(R.string.action_copied_toast)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.detail_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                                contentDescription = stringResource(R.string.detail_back),
                                tint = BrandRose
                            )
                        }
                    },
                    actions = {
                        if (entity != null) {
                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(entity.rawExtrasJson))
                                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("detail_copy_raw_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy_raw),
                                    tint = BrandRose
                                )
                            }
                            IconButton(
                                onClick = {
                                    onDelete(entity.id)
                                    onBack()
                                },
                                modifier = Modifier.testTag("detail_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = stringResource(R.string.action_delete_entry),
                                    tint = BrandRose
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
            }
        }
    ) { innerPadding ->
        if (entity == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Notification entry not found.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                item(key = "parsed_header") {
                    SectionHeader(title = stringResource(R.string.detail_parsed_section))
                }

                item(key = "parsed_fields") {
                    AppCard(contentPadding = PaddingValues(0.dp)) {
                        Column {
                            Column(
                                modifier = Modifier.padding(AppSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                CaptureStatusBadge(
                                    status = entity.statusEnum(),
                                    bundleCount = entity.bundleMessageCount,
                                    isRemovedFromShade = entity.isRemovedFromShade
                                )
                                val completenessNote = when (entity.statusEnum()) {
                                    CaptureStatus.TRUNCATED ->
                                        "This preview ended with an ellipsis or was shorter than Android big-text metadata; full message content was not provided in the notification."
                                    CaptureStatus.SUMMARY_ONLY ->
                                        "Captured from a WhatsApp group-summary notification only; individual child message extras were not available."
                                    CaptureStatus.HIDDEN_PREVIEW ->
                                        "Notification preview content was hidden by Android or WhatsApp privacy settings."
                                    CaptureStatus.EMPTY ->
                                        "WhatsApp posted this notification without readable text extras."
                                    CaptureStatus.UNSUPPORTED_FORMAT ->
                                        "This notification used a custom layout without readable text extras."
                                    else -> null
                                }
                                if (completenessNote != null) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = BrandButtercream.copy(alpha = 0.65f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = completenessNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BrandForest,
                                            modifier = Modifier.padding(AppSpacing.md)
                                        )
                                    }
                                }
                            }

                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Group / Chat", entity.groupOrConversationName)
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow(
                                "Type",
                                if (entity.isGroupConversation) "Group Chat" else "Direct / Unknown"
                            )
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Sender", entity.senderName)
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow(
                                "Notification Time",
                                DateTimeFormatterUtil.formatFull(entity.notificationTimestamp)
                            )
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Captured At", DateTimeFormatterUtil.formatFull(entity.capturedAt))
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Category", entity.category)
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Package", entity.packageName, mono = true)
                            AppleInsetDivider(startIndent = false)

                            Column(
                                modifier = Modifier.padding(AppSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Text(
                                    text = "Full Message Content",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = entity.messageText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(AppSpacing.md)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "lifecycle_header") {
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    SectionHeader(title = stringResource(R.string.detail_lifecycle_section))
                }

                item(key = "lifecycle_fields") {
                    AppCard(contentPadding = PaddingValues(0.dp)) {
                        Column {
                            DetailFieldRow("Notification Key", entity.notificationKey, mono = true)
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Notification ID", entity.notificationId.toString(), mono = true)
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Group Key", entity.groupKey ?: "—", mono = true)
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Group Summary Flag", entity.isGroupSummary.toString())
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow(
                                "Multi-Message Bundle",
                                "${entity.isMultipleMessages} (count=${entity.bundleMessageCount})"
                            )
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Hidden Preview", entity.isHiddenPreview.toString())
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Possibly Truncated", entity.isTruncated.toString())
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Duplicate / Re-seen", entity.updateCount.toString())
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Removed From Shade", entity.isRemovedFromShade.toString())
                            if (entity.isRemovedFromShade) {
                                AppleInsetDivider(startIndent = true)
                                DetailFieldRow("Removed At", DateTimeFormatterUtil.formatFull(entity.removedAt))
                                AppleInsetDivider(startIndent = true)
                                DetailFieldRow("Removal Reason", entity.removalReason ?: "—", mono = true)
                            }
                            AppleInsetDivider(startIndent = true)
                            DetailFieldRow("Fingerprint", entity.fingerprint, mono = true)
                        }
                    }
                }

                item(key = "raw_header") {
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    SectionHeader(title = stringResource(R.string.detail_raw_section))
                }

                item(key = "raw_json") {
                    AppCard {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = entity.rawExtrasJson,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(AppSpacing.md)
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
}

@Composable
private fun DetailFieldRow(
    label: String,
    value: String,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f)
        )
    }
}
