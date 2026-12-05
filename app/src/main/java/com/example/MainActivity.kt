package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.diagnostics.DiagnosticExporter
import com.example.ui.screens.AcademicItemDetailScreen
import com.example.ui.screens.DeveloperDiagnosticsScreen
import com.example.ui.screens.GroupManagementScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.NotificationDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SimulationLabScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.TestingGuideScreen
import com.example.ui.theme.FigmaLine
import com.example.ui.theme.FigmaMuted
import com.example.ui.theme.FigmaRed
import com.example.ui.theme.FigmaSurface
import com.example.ui.theme.NoticeCaptureTheme
import com.example.ui.theme.RoseContainer
import com.example.ui.viewmodel.MainViewModel

object Routes {
    const val ROUTE_HOME = "home"
    const val ROUTE_MESSAGES = "messages"
    const val ROUTE_TASKS = "tasks"
    const val ROUTE_GROUPS = "groups"
    const val ROUTE_DIAGNOSTICS = "diagnostics"
    const val ROUTE_DEVELOPER_DIAGNOSTICS = "developer_diagnostics"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_TESTING = "testing"
    const val ROUTE_SIMULATION_LAB = "simulation_lab"
    const val ROUTE_DETAIL = "detail/{notificationId}"
    const val ROUTE_ACADEMIC_DETAIL = "academic_detail/{itemId}"

    fun detailRoute(id: Long): String = "detail/$id"
    fun academicDetailRoute(id: Long): String = "academic_detail/$id"
}

private data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )

        val app = application as NoticeCaptureApplication
        val factory = MainViewModel.Factory(
            repository = app.repository,
            listenerStateTracker = app.listenerStateTracker,
            checklistStorage = app.checklistStorage,
            subjectStorage = app.subjectStorage,
            taskCompletionStorage = app.taskCompletionStorage
        )

        setContent {
            NoticeCaptureTheme {
                val viewModel: MainViewModel = viewModel(factory = factory)
                NoticeCaptureRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun NoticeCaptureRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshListenerStatus(context, requestRebindIfNeeded = true)
        viewModel.refreshDatabaseHealth()
    }

    val uiState by viewModel.dashboardUiState.collectAsStateWithLifecycle()
    val diagnosticsState by viewModel.developerDiagnosticsUiState.collectAsStateWithLifecycle()
    val discoveredGroups by viewModel.discoveredGroups.collectAsStateWithLifecycle()
    val academicItems by viewModel.academicItems.collectAsStateWithLifecycle()
    val checklist by viewModel.testChecklist.collectAsStateWithLifecycle()

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportDiagnosticsToUri(context, uri)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val topDestinations = listOf(
        TopLevelDestination(
            route = Routes.ROUTE_HOME,
            labelRes = R.string.nav_home,
            selectedIcon = Icons.Filled.Home,
            unselectedIcon = Icons.Outlined.Home,
            testTag = "nav_home_item"
        ),
        TopLevelDestination(
            route = Routes.ROUTE_MESSAGES,
            labelRes = R.string.nav_messages,
            selectedIcon = Icons.Filled.ChatBubble,
            unselectedIcon = Icons.Outlined.ChatBubbleOutline,
            testTag = "nav_messages_item"
        ),
        TopLevelDestination(
            route = Routes.ROUTE_TASKS,
            labelRes = R.string.nav_tasks,
            selectedIcon = Icons.AutoMirrored.Filled.FactCheck,
            unselectedIcon = Icons.AutoMirrored.Outlined.FactCheck,
            testTag = "nav_tasks_item"
        ),
        TopLevelDestination(
            route = Routes.ROUTE_SETTINGS,
            labelRes = R.string.nav_settings,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_settings_item"
        )
    )

    val isTopLevel = topDestinations.any { it.route == currentRoute }

    val navigateToTopLevel: (String) -> Unit = { targetRoute ->
        if (currentRoute != targetRoute) {
            navController.navigate(targetRoute) {
                popUpTo(Routes.ROUTE_HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (isTopLevel && !useNavRail) {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                        NavigationBar(
                            containerColor = FigmaSurface.copy(alpha = 0.94f),
                            tonalElevation = 0.dp
                        ) {
                            topDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                val label = stringResource(dest.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = FigmaRed,
                                        selectedTextColor = FigmaRed,
                                        indicatorColor = RoseContainer,
                                        unselectedIconColor = FigmaMuted,
                                        unselectedTextColor = FigmaMuted
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevel && useNavRail) {
                    NavigationRail(
                        containerColor = FigmaSurface
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                        )
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = FigmaRed,
                                    selectedTextColor = FigmaRed,
                                    indicatorColor = RoseContainer,
                                    unselectedIconColor = FigmaMuted,
                                    unselectedTextColor = FigmaMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                    VerticalDivider(thickness = 1.dp, color = FigmaLine)
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.ROUTE_HOME,
                    modifier = Modifier.weight(1f),
                    enterTransition = { fadeIn(animationSpec = tween(180)) },
                    exitTransition = { fadeOut(animationSpec = tween(140)) }
                ) {
                    composable(Routes.ROUTE_HOME) {
                        HomeScreen(
                            uiState = uiState,
                            checklist = checklist,
                            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
                            onOpenAppInfo = { openAppDetailsSettings(context) },
                            onRequestRebind = { viewModel.requestServiceRebind(context) },
                            onViewAllMessages = { navigateToTopLevel(Routes.ROUTE_MESSAGES) },
                            onOpenTasks = { navigateToTopLevel(Routes.ROUTE_TASKS) },
                            onOpenGroups = { navController.navigate(Routes.ROUTE_GROUPS) },
                            onOpenDiagnostics = { navController.navigate(Routes.ROUTE_DEVELOPER_DIAGNOSTICS) },
                            onOpenChecklist = { navController.navigate(Routes.ROUTE_TESTING) },
                            onNotificationClick = { id ->
                                navController.navigate(Routes.detailRoute(id))
                            },
                            academicItems = academicItems,
                            onOpenAcademicItem = { id ->
                                navController.navigate(Routes.academicDetailRoute(id))
                            },
                            onToggleAcademicItemCompleted = viewModel::toggleAcademicItemCompleted
                        )
                    }

                    composable(Routes.ROUTE_MESSAGES) {
                        MessagesScreen(
                            uiState = uiState,
                            onSearchQueryChange = viewModel::onSearchQueryChanged,
                            onFilterSelected = viewModel::onFilterSelected,
                            onAcademicCategorySelected = viewModel::onAcademicCategorySelected,
                            onSubjectSelected = viewModel::onSubjectSelected,
                            onAddSubject = viewModel::addSubject,
                            onRemoveSubject = viewModel::removeSubject,
                            onNotificationClick = { id ->
                                navController.navigate(Routes.detailRoute(id))
                            }
                        )
                    }

                    composable(Routes.ROUTE_TASKS) {
                        TasksScreen(
                            academicItems = academicItems,
                            onToggleCompleted = viewModel::toggleAcademicItemCompleted,
                            onOpenAcademicItem = { id ->
                                navController.navigate(Routes.academicDetailRoute(id))
                            },
                            onCreateManualTask = { title, type, course, details, date, time, priority ->
                                viewModel.createManualAcademicItem(
                                    title = title,
                                    itemType = type,
                                    courseOrGroupName = course,
                                    details = details,
                                    dueDateLocal = date,
                                    dueTimeLocal = time,
                                    priority = priority
                                )
                            }
                        )
                    }

                    composable(Routes.ROUTE_DIAGNOSTICS) {
                        DeveloperDiagnosticsScreen(
                            uiState = diagnosticsState,
                            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
                            onRequestRebind = { viewModel.requestServiceRebind(context) },
                            onRefresh = { viewModel.refreshDiagnostics(context) },
                            onSelectLogFilter = viewModel::onDiagnosticLogFilterSelected,
                            onExportDiagnostics = {
                                exportZipLauncher.launch(DiagnosticExporter.defaultExportFileName())
                            },
                            onClearLogs = viewModel::clearDiagnosticLogs,
                            onConsumeExportMessage = viewModel::consumeExportMessage,
                            onResetDryRunStats = viewModel::resetWhitelistDryRunStats,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.ROUTE_SETTINGS) {
                        SettingsScreen(
                            listenerStatus = uiState.listenerStatus,
                            checklist = checklist,
                            diagnosticEventCount = diagnosticsState.allLogs.size,
                            uniqueStoredCount = uiState.uniqueMessagesCount,
                            hasCapturedData = uiState.allNotifications.isNotEmpty() ||
                                uiState.stats.totalNotificationsCaptured > 0 ||
                                diagnosticsState.allLogs.isNotEmpty(),
                            discoveredGroupCount = uiState.discoveredGroupCount,
                            selectedGroupCount = uiState.selectedGroupCount,
                            academicItemCount = academicItems.size,
                            onOpenGroupManagement = {
                                navController.navigate(Routes.ROUTE_GROUPS)
                            },
                            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
                            onOpenAppInfo = { openAppDetailsSettings(context) },
                            onRequestRebind = { viewModel.requestServiceRebind(context) },
                            onOpenDeveloperDiagnostics = {
                                navController.navigate(Routes.ROUTE_DEVELOPER_DIAGNOSTICS)
                            },
                            onOpenSimulationLab = {
                                navController.navigate(Routes.ROUTE_SIMULATION_LAB)
                            },
                            onOpenTestingChecklist = { navController.navigate(Routes.ROUTE_TESTING) },
                            onClearAll = viewModel::clearAllCapturedData,
                            onClearAllAcademicData = viewModel::clearAllAcademicData
                        )
                    }

                    composable(
                        route = Routes.ROUTE_GROUPS,
                        enterTransition = {
                            slideIntoContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                animationSpec = tween(260)
                            )
                        },
                        exitTransition = {
                            slideOutOfContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.End,
                                animationSpec = tween(240)
                            )
                        }
                    ) {
                        GroupManagementScreen(
                            discoveredGroups = discoveredGroups,
                            listenerStatus = uiState.listenerStatus,
                            onToggleGroupSelection = viewModel::setGroupSelected,
                            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
                            onRequestRebind = { viewModel.requestServiceRebind(context) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.ROUTE_DEVELOPER_DIAGNOSTICS,
                        enterTransition = {
                            slideIntoContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                animationSpec = tween(260)
                            )
                        },
                        exitTransition = {
                            slideOutOfContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.End,
                                animationSpec = tween(240)
                            )
                        }
                    ) {
                        DeveloperDiagnosticsScreen(
                            uiState = diagnosticsState,
                            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
                            onRequestRebind = { viewModel.requestServiceRebind(context) },
                            onRefresh = { viewModel.refreshDiagnostics(context) },
                            onSelectLogFilter = viewModel::onDiagnosticLogFilterSelected,
                            onExportDiagnostics = {
                                exportZipLauncher.launch(DiagnosticExporter.defaultExportFileName())
                            },
                            onClearLogs = viewModel::clearDiagnosticLogs,
                            onConsumeExportMessage = viewModel::consumeExportMessage,
                            onResetDryRunStats = viewModel::resetWhitelistDryRunStats,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.ROUTE_TESTING,
                        enterTransition = {
                            slideIntoContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                animationSpec = tween(260)
                            )
                        },
                        exitTransition = {
                            slideOutOfContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.End,
                                animationSpec = tween(240)
                            )
                        }
                    ) {
                        TestingGuideScreen(
                            items = checklist,
                            onUpdateResult = viewModel::setTestResult,
                            onReset = viewModel::resetChecklist,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.ROUTE_SIMULATION_LAB,
                        enterTransition = {
                            slideIntoContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                animationSpec = tween(260)
                            )
                        },
                        exitTransition = {
                            slideOutOfContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.End,
                                animationSpec = tween(240)
                            )
                        }
                    ) {
                        SimulationLabScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.ROUTE_ACADEMIC_DETAIL,
                        arguments = listOf(navArgument("itemId") { type = NavType.LongType }),
                        enterTransition = {
                            slideIntoContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                animationSpec = tween(260)
                            )
                        },
                        exitTransition = {
                            slideOutOfContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.End,
                                animationSpec = tween(240)
                            )
                        }
                    ) { backStackEntry ->
                        val itemId = backStackEntry.arguments?.getLong("itemId") ?: -1L
                        val item by viewModel.observeAcademicItemById(itemId)
                            .collectAsStateWithLifecycle(initialValue = null)
                        val sources by viewModel.observeSourcesForAcademicItem(itemId)
                            .collectAsStateWithLifecycle(initialValue = emptyList())

                        AcademicItemDetailScreen(
                            item = item,
                            sources = sources,
                            onBack = { navController.popBackStack() },
                            onToggleCompleted = viewModel::toggleAcademicItemCompleted,
                            onMarkReviewed = viewModel::markAcademicItemReviewed,
                            onUpdateManual = { id, title, details, updateDetails, type, dueDate, dueTime, dueKind, updateDueDate, priority, status, course ->
                                viewModel.updateAcademicItemManual(
                                    itemId = id,
                                    title = title,
                                    details = details,
                                    updateDetails = updateDetails,
                                    itemType = type,
                                    dueDateLocal = dueDate,
                                    dueTimeLocal = dueTime,
                                    dueDateKind = dueKind,
                                    updateDueDate = updateDueDate,
                                    priority = priority,
                                    status = status,
                                    courseOrGroupName = course
                                )
                            },
                            onDelete = viewModel::deleteAcademicItem
                        )
                    }

                    composable(
                        route = Routes.ROUTE_DETAIL,
                        arguments = listOf(navArgument("notificationId") { type = NavType.LongType }),
                        enterTransition = {
                            slideIntoContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                animationSpec = tween(260)
                            )
                        },
                        exitTransition = {
                            slideOutOfContainer(
                                towards = AnimatedContentTransitionScope.SlideDirection.End,
                                animationSpec = tween(240)
                            )
                        }
                    ) { backStackEntry ->
                        val id = backStackEntry.arguments?.getLong("notificationId") ?: -1L
                        val detailEntity by viewModel.observeNotificationDetail(id)
                            .collectAsStateWithLifecycle(initialValue = null)

                        NotificationDetailScreen(
                            entity = detailEntity,
                            onBack = { navController.popBackStack() },
                            onDelete = viewModel::deleteNotification
                        )
                    }
                }
            }
        }
    }
}

private fun openNotificationListenerSettings(context: Context) {
    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(
            context,
            "Unable to open Notification Access settings on this device.",
            Toast.LENGTH_LONG
        ).show()
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(
            context,
            "Unable to open App Settings.",
            Toast.LENGTH_LONG
        ).show()
    }
}
