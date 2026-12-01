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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.TestResultState
import com.example.data.model.VerificationTestItem
import com.example.ui.components.AppCard
import com.example.ui.components.LiveCaptureBanner
import com.example.ui.components.MessagesGroupedListCard
import com.example.ui.components.MetricsGrid
import com.example.ui.components.PermissionSetupCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.BrandButtercream
import com.example.ui.theme.BrandForest
import com.example.ui.viewmodel.DashboardUiState

@Composable
fun HomeScreen(
    uiState: DashboardUiState,
    checklist: List<VerificationTestItem>,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestRebind: () -> Unit,
    onViewAllMessages: () -> Unit,
    onOpenChecklist: () -> Unit,
    onNotificationClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val recentMessages = uiState.allNotifications.take(4)
    val passedChecks = checklist.count { it.state == TestResultState.PASSED }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("home_list"),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            item(key = "live_banner") {
                LiveCaptureBanner(
                    listenerStatus = uiState.listenerStatus,
                    onOpenSettings = onOpenNotificationSettings,
                    onRequestRebind = onRequestRebind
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

            item(key = "metrics_grid") {
                MetricsGrid(
                    stats = uiState.stats,
                    uniqueMessagesCount = uiState.uniqueMessagesCount
                )
            }

            item(key = "recent_header") {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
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
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Inbox,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.empty_captures_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.empty_captures_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item(key = "recent_messages_group") {
                    MessagesGroupedListCard(
                        messages = recentMessages,
                        onNotificationClick = onNotificationClick
                    )
                }
            }

            item(key = "checklist_quick_card") {
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Card(
                    onClick = onOpenChecklist,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_checklist_card"),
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
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.FactCheck,
                                    contentDescription = null,
                                    tint = BrandForest,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_checklist_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.home_checklist_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = BrandButtercream
                        ) {
                            Text(
                                text = "$passedChecks/${checklist.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandForest,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.home_checklist_title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "scope_notice") {
                Text(
                    text = stringResource(R.string.capture_scope_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }
        }
    }
}
