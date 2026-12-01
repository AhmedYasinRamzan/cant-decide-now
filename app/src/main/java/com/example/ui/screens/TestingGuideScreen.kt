package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.TestResultState
import com.example.data.model.VerificationTestItem
import com.example.ui.components.AppCard
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.BrandButtercream
import com.example.ui.theme.BrandForest
import com.example.ui.theme.BrandGold
import com.example.ui.theme.BrandRose

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestingGuideScreen(
    items: List<VerificationTestItem>,
    onUpdateResult: (Int, TestResultState) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val passedCount = items.count { it.state == TestResultState.PASSED }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.nav_testing),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("testing_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                                contentDescription = stringResource(R.string.detail_back),
                                tint = BrandRose
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = onReset,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("testing_reset_button")
                        ) {
                            Text(
                                text = stringResource(R.string.testing_reset),
                                color = BrandRose
                            )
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .testTag("testing_guide_list"),
                contentPadding = PaddingValues(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                item(key = "header") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = BrandForest
                    ) {
                        Column(
                            modifier = Modifier.padding(AppSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.testing_header_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = BrandButtercream
                                ) {
                                    Text(
                                        text = "$passedCount / ${items.size} Passed",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = BrandForest,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.testing_header_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = BrandButtercream.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                items(items = items, key = { it.id }) { item ->
                    VerificationTestCard(
                        item = item,
                        onUpdateResult = { state -> onUpdateResult(item.id, state) }
                    )
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(AppSpacing.lg))
                }
            }
        }
    }
}

@Composable
private fun VerificationTestCard(
    item: VerificationTestItem,
    onUpdateResult: (TestResultState) -> Unit
) {
    val statusIcon = when (item.state) {
        TestResultState.PASSED -> Icons.Filled.CheckCircle
        TestResultState.FAILED -> Icons.Filled.Cancel
        TestResultState.UNTESTED -> Icons.Outlined.RadioButtonUnchecked
    }
    val statusTint = when (item.state) {
        TestResultState.PASSED -> BrandForest
        TestResultState.FAILED -> BrandRose
        TestResultState.UNTESTED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    AppCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = item.state.name,
                tint = statusTint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Text(
            text = "How to test: ${item.howToTest}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = "Expected: ${item.expectedResult}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            ChecklistPillButton(
                label = "Pass",
                selected = item.state == TestResultState.PASSED,
                selectedContainer = BrandButtercream,
                selectedContent = BrandForest,
                onClick = { onUpdateResult(TestResultState.PASSED) },
                testTag = "test_${item.id}_pass"
            )
            ChecklistPillButton(
                label = "Fail",
                selected = item.state == TestResultState.FAILED,
                selectedContainer = MaterialTheme.colorScheme.primaryContainer,
                selectedContent = BrandRose,
                onClick = { onUpdateResult(TestResultState.FAILED) },
                testTag = "test_${item.id}_fail"
            )
            ChecklistPillButton(
                label = "Reset",
                selected = item.state == TestResultState.UNTESTED,
                selectedContainer = BrandGold.copy(alpha = 0.28f),
                selectedContent = BrandForest,
                onClick = { onUpdateResult(TestResultState.UNTESTED) },
                testTag = "test_${item.id}_reset"
            )
        }
    }
}

@Composable
private fun ChecklistPillButton(
    label: String,
    selected: Boolean,
    selectedContainer: Color,
    selectedContent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) selectedContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) selectedContent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
