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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorHeart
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.NotificationDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TestingGuideScreen
import com.example.ui.theme.NoticeCaptureTheme
import com.example.ui.viewmodel.MainViewModel

object Routes {
    const val ROUTE_HOME = "home"
    const val ROUTE_MESSAGES = "messages"
    const val ROUTE_DIAGNOSTICS = "diagnostics"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_TESTING = "testing"
    const val ROUTE_DETAIL = "detail/{notificationId}"

    fun detailRoute(id: Long): String = "detail/$id"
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
            subjectStorage = app.subjectStorage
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
    }

    val uiState by viewModel.dashboardUiState.collectAsStateWithLifecycle()
    val logs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val checklist by viewModel.testChecklist.collectAsStateWithLifecycle()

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
            route = Routes.ROUTE_DIAGNOSTICS,
            labelRes = R.string.nav_diagnostics,
            selectedIcon = Icons.Filled.MonitorHeart,
            unselectedIcon = Icons.Outlined.MonitorHeart,
            testTag = "nav_diagnostics_item"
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
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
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
                                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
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
                        containerColor = MaterialTheme.colorScheme.surface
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
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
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
                            onOpenChecklist = { navController.navigate(Routes.ROUTE_TESTING) },
                            onNotificationClick = { id ->
                                navController.navigate(Routes.detailRoute(id))
                            }
                        )
                    }

                    composable(Routes.ROUTE_MESSAGES) {
                        MessagesScreen(
                            uiState = uiState,
                            onSearchQueryChange = viewModel::onSearchQueryChanged,
                            onFilterSelected = viewModel::onFilterSelected,
                            onSubjectSelected = viewModel::onSubjectSelected,
                            onAddSubject = viewModel::addSubject,
                            onRemoveSubject = viewModel::removeSubject,
                            onNotificationClick = { id ->
                                navController.navigate(Routes.detailRoute(id))
                            }
                        )
                    }

                    composable(Routes.ROUTE_DIAGNOSTICS) {
                        DiagnosticsScreen(
                            listenerStatus = uiState.listenerStatus,
                            logs = logs,
                            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
                            onRequestRebind = { viewModel.requestServiceRebind(context) },
                            onClearLogs = viewModel::clearDiagnosticLogs
                        )
                    }

                    composable(Routes.ROUTE_SETTINGS) {
                        SettingsScreen(
                            listenerStatus = uiState.listenerStatus,
                            checklist = checklist,
                            hasCapturedData = uiState.allNotifications.isNotEmpty() ||
                                uiState.stats.totalNotificationsCaptured > 0 ||
                                logs.isNotEmpty(),
                            onOpenNotificationSettings = { openNotificationListenerSettings(context) },
                            onOpenAppInfo = { openAppDetailsSettings(context) },
                            onRequestRebind = { viewModel.requestServiceRebind(context) },
                            onOpenTestingChecklist = { navController.navigate(Routes.ROUTE_TESTING) },
                            onClearAll = viewModel::clearAllCapturedData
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
