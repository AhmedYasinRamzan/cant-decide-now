package com.example.ui.viewmodel

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.service.notification.NotificationListenerService
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.AcademicItemEntity
import com.example.data.local.AcademicLinkedSourceRow
import com.example.data.local.CaptureStatsEntity
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ChecklistStorage
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.DiscoveredGroupEntity
import com.example.data.local.SubjectStorage
import com.example.data.local.TaskCompletionStorage
import com.example.data.model.AcademicCategory
import com.example.data.model.AcademicClassifier
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicPriority
import com.example.data.model.AcademicTaskItem
import com.example.data.model.CaptureStatus
import com.example.data.model.DiagnosticLevel
import com.example.data.model.DueDateKind
import com.example.data.model.ListenerStatus
import com.example.data.model.TestResultState
import com.example.data.model.VerificationTestItem
import com.example.data.model.WhitelistDryRunSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import com.example.data.repository.NotificationRepository
import com.example.diagnostics.DiagnosticAppInfo
import com.example.diagnostics.DiagnosticExporter
import com.example.diagnostics.DiagnosticSanitizer
import com.example.service.ListenerStateTracker
import com.example.service.WhatsAppNotificationListenerService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NotificationFilter {
    ALL,
    GROUPS_ONLY,
    BUNDLED_ONLY,
    HIDDEN_PREVIEW
}

enum class DiagnosticLogFilter(val label: String) {
    ALL("All"),
    INFO("Info"),
    WARN("Warning"),
    ERROR("Error")
}

data class DashboardUiState(
    val allNotifications: List<CapturedNotificationEntity> = emptyList(),
    val filteredNotifications: List<CapturedNotificationEntity> = emptyList(),
    val stats: CaptureStatsEntity = CaptureStatsEntity(),
    val uniqueMessagesCount: Int = 0,
    val todayCapturedCount: Int = 0,
    val listenerStatus: ListenerStatus = ListenerStatus(),
    val searchQuery: String = "",
    val selectedFilter: NotificationFilter = NotificationFilter.ALL,
    val selectedAcademicCategory: AcademicCategory? = null,
    val subjects: List<String> = emptyList(),
    val selectedSubject: String? = null,
    val academicTasks: List<AcademicTaskItem> = emptyList(),
    val discoveredGroupCount: Int = 0,
    val selectedGroupCount: Int = 0
)

data class DeveloperDiagnosticsUiState(
    val listenerStatus: ListenerStatus = ListenerStatus(),
    val stats: CaptureStatsEntity = CaptureStatsEntity(),
    val uniqueStoredCount: Int = 0,
    val statusCounts: Map<CaptureStatus, Int> = CaptureStatus.entries.associateWith { 0 },
    val allLogs: List<DiagnosticLogEntity> = emptyList(),
    val filteredLogs: List<DiagnosticLogEntity> = emptyList(),
    val selectedLogFilter: DiagnosticLogFilter = DiagnosticLogFilter.ALL,
    val databaseStatus: String = "Checking…",
    val lastRefreshedAt: Long? = null,
    val appVersionName: String = BuildConfig.VERSION_NAME,
    val appVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
    val androidVersion: String = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "Unknown",
    val sdkInt: Int = Build.VERSION.SDK_INT,
    val manufacturer: String = formatManufacturer(Build.MANUFACTURER),
    val model: String = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Unknown",
    val isExporting: Boolean = false,
    val lastExportMessage: String? = null,
    val whitelistDryRunSummary: WhitelistDryRunSummary = WhitelistDryRunSummary()
)

private fun formatManufacturer(raw: String?): String {
    val cleaned = raw?.trim().orEmpty()
    if (cleaned.isEmpty()) return "Unknown"
    return cleaned.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
}

class MainViewModel(
    private val repository: NotificationRepository,
    private val listenerStateTracker: ListenerStateTracker,
    private val checklistStorage: ChecklistStorage? = null,
    private val subjectStorage: SubjectStorage? = null,
    private val taskCompletionStorage: TaskCompletionStorage? = null
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(NotificationFilter.ALL)
    private val selectedAcademicCategory = MutableStateFlow<AcademicCategory?>(null)
    private val _subjects = MutableStateFlow(subjectStorage?.loadSubjects().orEmpty())
    private val _selectedSubject = MutableStateFlow<String?>(null)
    private val _completedTaskIds = MutableStateFlow(taskCompletionStorage?.loadCompletedIds().orEmpty())

    private val _selectedLogFilter = MutableStateFlow(DiagnosticLogFilter.ALL)
    private val _databaseStatus = MutableStateFlow("Checking…")
    private val _lastRefreshedAt = MutableStateFlow<Long?>(null)
    private val _isExporting = MutableStateFlow(false)
    private val _lastExportMessage = MutableStateFlow<String?>(null)

    private val _testChecklist = MutableStateFlow(loadInitialChecklist())
    val testChecklist: StateFlow<List<VerificationTestItem>> = _testChecklist.asStateFlow()

    val diagnosticLogs: StateFlow<List<DiagnosticLogEntity>> = repository.diagnosticLogs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val discoveredGroups: StateFlow<List<DiscoveredGroupEntity>> = repository.discoveredGroups
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val academicItems: StateFlow<List<AcademicItemEntity>> = repository.academicItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val actionableAcademicTasks: StateFlow<List<AcademicItemEntity>> = repository.actionableAcademicTasks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val informationalAcademicItems: StateFlow<List<AcademicItemEntity>> = repository.informationalAcademicItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val needsReviewAcademicCount: StateFlow<Int> = repository.needsReviewAcademicCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    fun observeAcademicItemById(id: Long): Flow<AcademicItemEntity?> =
        repository.observeAcademicItemById(id)

    fun observeSourcesForAcademicItem(itemId: Long): Flow<List<AcademicLinkedSourceRow>> =
        repository.observeSourcesForAcademicItem(itemId)

    private val queryAndFilter = combine(
        searchQuery,
        selectedFilter,
        selectedAcademicCategory,
        _subjects,
        _selectedSubject
    ) { query, filter, academicCategory, subjects, selectedSubject ->
        FilterState(query, filter, academicCategory, subjects, selectedSubject)
    }

    private val baseData = combine(
        repository.capturedNotifications,
        repository.captureStats,
        repository.uniqueMessageCount,
        listenerStateTracker.status,
        _completedTaskIds
    ) { notifications, stats, uniqueCount, listenerStatus, completedTaskIds ->
        BaseSnapshot(notifications, stats, uniqueCount, listenerStatus, completedTaskIds)
    }

    val dashboardUiState: StateFlow<DashboardUiState> = combine(
        baseData,
        queryAndFilter,
        repository.discoveredGroups
    ) { base, filterState, groups ->
        val trimmed = filterState.query.trim().lowercase()
        val subjectTerm = filterState.selectedSubject?.trim()?.lowercase()
        val today = LocalDate.now()
        val zoneId = ZoneId.systemDefault()
        val todayCount = base.notifications.count { item ->
            val ts = if (item.notificationTimestamp > 0L) item.notificationTimestamp else item.capturedAt
            ts > 0L && Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate() == today
        }
        val filtered = base.notifications.filter { item ->
            val matchesFilter = when (filterState.filter) {
                NotificationFilter.ALL -> true
                NotificationFilter.GROUPS_ONLY -> item.isGroupConversation
                NotificationFilter.BUNDLED_ONLY -> item.isMultipleMessages
                NotificationFilter.HIDDEN_PREVIEW -> item.isHiddenPreview
            }
            val matchesAcademic = filterState.academicCategory == null ||
                AcademicClassifier.classify(item) == filterState.academicCategory
            val matchesSubject = subjectTerm.isNullOrEmpty() ||
                item.groupOrConversationName.lowercase().contains(subjectTerm) ||
                item.senderName.lowercase().contains(subjectTerm) ||
                item.messageText.lowercase().contains(subjectTerm)
            val matchesQuery = trimmed.isEmpty() ||
                item.groupOrConversationName.lowercase().contains(trimmed) ||
                item.senderName.lowercase().contains(trimmed) ||
                item.messageText.lowercase().contains(trimmed)
            matchesFilter && matchesAcademic && matchesSubject && matchesQuery
        }

        val tasks = AcademicClassifier.extractAcademicTasks(
            notifications = base.notifications,
            completedIds = base.completedTaskIds
        )

        DashboardUiState(
            allNotifications = base.notifications,
            filteredNotifications = filtered,
            stats = base.stats,
            uniqueMessagesCount = base.uniqueCount,
            todayCapturedCount = todayCount,
            listenerStatus = base.listenerStatus,
            searchQuery = filterState.query,
            selectedFilter = filterState.filter,
            selectedAcademicCategory = filterState.academicCategory,
            subjects = filterState.subjects,
            selectedSubject = filterState.selectedSubject,
            academicTasks = tasks,
            discoveredGroupCount = groups.size,
            selectedGroupCount = groups.count { it.isSelected }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState()
    )

    private val diagMetricsFlow = combine(
        baseData,
        repository.statusBreakdown,
        diagnosticLogs,
        _selectedLogFilter
    ) { base, statusBreakdown, logs, logFilter ->
        DiagMetricsSnapshot(
            listenerStatus = base.listenerStatus,
            stats = base.stats,
            uniqueStoredCount = base.uniqueCount,
            statusCounts = statusBreakdown,
            logs = logs,
            logFilter = logFilter
        )
    }

    private val diagRuntimeFlow = combine(
        _databaseStatus,
        _lastRefreshedAt,
        _isExporting,
        _lastExportMessage,
        repository.whitelistDryRunSummary
    ) { dbStatus, lastRefreshedAt, isExporting, lastExportMessage, dryRunSummary ->
        DiagRuntimeSnapshot(dbStatus, lastRefreshedAt, isExporting, lastExportMessage, dryRunSummary)
    }

    val developerDiagnosticsUiState: StateFlow<DeveloperDiagnosticsUiState> = combine(
        diagMetricsFlow,
        diagRuntimeFlow
    ) { metrics, runtime ->
        val filtered = when (metrics.logFilter) {
            DiagnosticLogFilter.ALL -> metrics.logs
            DiagnosticLogFilter.INFO -> metrics.logs.filter { it.level == DiagnosticLevel.INFO.name }
            DiagnosticLogFilter.WARN -> metrics.logs.filter { it.level == DiagnosticLevel.WARN.name }
            DiagnosticLogFilter.ERROR -> metrics.logs.filter { it.level == DiagnosticLevel.ERROR.name }
        }
        DeveloperDiagnosticsUiState(
            listenerStatus = metrics.listenerStatus,
            stats = metrics.stats,
            uniqueStoredCount = metrics.uniqueStoredCount,
            statusCounts = metrics.statusCounts,
            allLogs = metrics.logs,
            filteredLogs = filtered,
            selectedLogFilter = metrics.logFilter,
            databaseStatus = runtime.dbStatus,
            lastRefreshedAt = runtime.lastRefreshedAt,
            isExporting = runtime.isExporting,
            lastExportMessage = runtime.lastExportMessage,
            whitelistDryRunSummary = runtime.whitelistDryRunSummary
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DeveloperDiagnosticsUiState()
    )

    init {
        refreshDatabaseHealth()
        runHistoricalAcademicBackfill()
    }

    fun observeNotificationDetail(id: Long): Flow<CapturedNotificationEntity?> =
        repository.observeNotificationById(id)

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFilterSelected(filter: NotificationFilter) {
        selectedFilter.value = filter
    }

    fun onAcademicCategorySelected(category: AcademicCategory?) {
        selectedAcademicCategory.value = if (selectedAcademicCategory.value == category) null else category
    }

    fun toggleTaskCompleted(notificationId: Long) {
        _completedTaskIds.update { current ->
            val next = if (current.contains(notificationId)) {
                current - notificationId
            } else {
                current + notificationId
            }
            taskCompletionStorage?.saveCompletedIds(next)
            next
        }
    }

    fun onSubjectSelected(subject: String?) {
        _selectedSubject.value = if (_selectedSubject.value.equals(subject, ignoreCase = true)) {
            null
        } else {
            subject
        }
    }

    fun addSubject(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        val existing = _subjects.value.firstOrNull { it.equals(cleaned, ignoreCase = true) }
        if (existing != null) {
            _selectedSubject.value = existing
            return
        }
        val updated = _subjects.value + cleaned
        _subjects.value = updated
        subjectStorage?.saveSubjects(updated)
        _selectedSubject.value = cleaned
    }

    fun removeSubject(name: String) {
        val updated = _subjects.value.filterNot { it.equals(name, ignoreCase = true) }
        _subjects.value = updated
        subjectStorage?.saveSubjects(updated)
        if (_selectedSubject.value.equals(name, ignoreCase = true)) {
            _selectedSubject.value = null
        }
    }

    fun onDiagnosticLogFilterSelected(filter: DiagnosticLogFilter) {
        _selectedLogFilter.value = filter
    }

    fun refreshDatabaseHealth() {
        viewModelScope.launch {
            _databaseStatus.value = repository.checkDatabaseHealth()
            _lastRefreshedAt.value = System.currentTimeMillis()
        }
    }

    fun refreshDiagnostics(context: Context) {
        listenerStateTracker.refreshPermissionState(context)
        refreshDatabaseHealth()
    }

    fun refreshListenerStatus(context: Context, requestRebindIfNeeded: Boolean = true) {
        listenerStateTracker.refreshPermissionState(context)
        val status = listenerStateTracker.status.value
        if (requestRebindIfNeeded && status.isPermissionGranted && !status.isServiceConnected) {
            requestServiceRebind(context)
        }
    }

    fun requestServiceRebind(context: Context) {
        runCatching {
            NotificationListenerService.requestRebind(
                ComponentName(context, WhatsAppNotificationListenerService::class.java)
            )
            viewModelScope.launch {
                repository.addDiagnosticLog(
                    DiagnosticLevel.INFO,
                    "Rebind",
                    "Requested NotificationListenerService rebind from UI"
                )
            }
        }.onFailure { err ->
            viewModelScope.launch {
                repository.addDiagnosticLog(
                    DiagnosticLevel.ERROR,
                    "Rebind",
                    "Failed to request rebind: ${err.javaClass.simpleName}"
                )
            }
        }
    }

    fun exportDiagnosticsToUri(context: Context, uri: Uri) {
        if (_isExporting.value) return
        _isExporting.value = true
        viewModelScope.launch {
            try {
                listenerStateTracker.refreshPermissionState(context)
                val listenerSnapshot = listenerStateTracker.status.value
                val payload = repository.buildDiagnosticExportPayload { dbStatus ->
                    _databaseStatus.value = dbStatus
                    DiagnosticAppInfo(
                        applicationId = BuildConfig.APPLICATION_ID,
                        appVersionName = BuildConfig.VERSION_NAME,
                        appVersionCode = BuildConfig.VERSION_CODE.toLong(),
                        androidVersion = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "Unknown",
                        sdkInt = Build.VERSION.SDK_INT,
                        manufacturer = formatManufacturer(Build.MANUFACTURER),
                        model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Unknown",
                        notificationAccessGranted = listenerSnapshot.isPermissionGranted,
                        listenerConnected = listenerSnapshot.isServiceConnected,
                        listenerConnectedAt = listenerSnapshot.connectedAt,
                        listenerDisconnectedAt = listenerSnapshot.disconnectedAt,
                        activeWhatsAppShadeCount = listenerSnapshot.activeWhatsAppNotifications,
                        databaseStatus = dbStatus
                    )
                }

                DiagnosticExporter.exportToUri(context, uri, payload)
                    .onSuccess { exportedEventCount ->
                        repository.addDiagnosticLog(
                            DiagnosticLevel.INFO,
                            "Export",
                            "Exported sanitized diagnostics ZIP (events=$exportedEventCount, stored=${payload.uniqueStoredNotifications})"
                        )
                        _lastExportMessage.value = "Saved diagnostics ZIP ($exportedEventCount events, privacy-redacted)"
                    }
                    .onFailure { err ->
                        val reason = DiagnosticSanitizer.sanitizeThrowable(err)
                        repository.addDiagnosticLog(
                            DiagnosticLevel.ERROR,
                            "Export",
                            "Diagnostics ZIP export failed: $reason"
                        )
                        _lastExportMessage.value = "Export failed: $reason"
                    }
            } catch (err: Exception) {
                val reason = DiagnosticSanitizer.sanitizeThrowable(err)
                runCatching {
                    repository.addDiagnosticLog(
                        DiagnosticLevel.ERROR,
                        "Export",
                        "Diagnostics export error: $reason"
                    )
                }
                _lastExportMessage.value = "Export failed: $reason"
            } finally {
                _lastRefreshedAt.value = System.currentTimeMillis()
                _isExporting.value = false
            }
        }
    }

    fun consumeExportMessage() {
        _lastExportMessage.value = null
    }

    fun deleteNotification(id: Long) {
        viewModelScope.launch {
            repository.deleteNotificationById(id)
        }
    }

    fun clearAllCapturedData() {
        searchQuery.value = ""
        selectedFilter.value = NotificationFilter.ALL
        selectedAcademicCategory.value = null
        _selectedSubject.value = null
        viewModelScope.launch {
            repository.clearCapturedWhatsAppData()
            _databaseStatus.value = repository.checkDatabaseHealth()
        }
    }

    fun clearAllAcademicData() {
        _completedTaskIds.value = emptySet()
        taskCompletionStorage?.clearAll()
        viewModelScope.launch {
            repository.clearAllAcademicData()
            _databaseStatus.value = repository.checkDatabaseHealth()
        }
    }

    fun runHistoricalAcademicBackfill() {
        viewModelScope.launch {
            val legacyCompleted = taskCompletionStorage?.loadCompletedIds().orEmpty()
            repository.runHistoricalAcademicBackfill(legacyCompletedNotificationIds = legacyCompleted)
            _databaseStatus.value = repository.checkDatabaseHealth()
        }
    }

    fun toggleAcademicItemCompleted(itemId: Long) {
        viewModelScope.launch {
            repository.toggleAcademicItemCompleted(itemId)
        }
    }

    fun markAcademicItemReviewed(itemId: Long) {
        viewModelScope.launch {
            repository.markAcademicItemReviewed(itemId)
        }
    }

    fun createManualAcademicItem(
        title: String,
        itemType: AcademicItemType,
        courseOrGroupName: String = "Manual",
        details: String? = null,
        dueDateLocal: String? = null,
        dueTimeLocal: String? = null,
        dueDateKind: DueDateKind = when {
            dueDateLocal != null && dueTimeLocal != null -> DueDateKind.DATE_AND_TIME
            dueDateLocal != null -> DueDateKind.DATE_ONLY
            else -> DueDateKind.NONE
        },
        priority: AcademicPriority = AcademicPriority.MEDIUM,
        isActionableTask: Boolean = itemType.isActionableByDefault
    ) {
        viewModelScope.launch {
            repository.createManualAcademicItem(
                title = title,
                itemType = itemType,
                courseOrGroupName = courseOrGroupName,
                details = details,
                dueDateLocal = dueDateLocal,
                dueTimeLocal = dueTimeLocal,
                dueDateKind = dueDateKind,
                priority = priority,
                isActionableTask = isActionableTask
            )
            _databaseStatus.value = repository.checkDatabaseHealth()
        }
    }

    fun updateAcademicItemManual(
        itemId: Long,
        title: String? = null,
        details: String? = null,
        updateDetails: Boolean = false,
        itemType: AcademicItemType? = null,
        isActionableTask: Boolean? = null,
        dueDateLocal: String? = null,
        dueTimeLocal: String? = null,
        dueDateKind: DueDateKind? = null,
        updateDueDate: Boolean = false,
        priority: AcademicPriority? = null,
        status: AcademicItemStatus? = null,
        courseOrGroupName: String? = null
    ) {
        viewModelScope.launch {
            repository.updateAcademicItemManual(
                itemId = itemId,
                title = title,
                details = details,
                updateDetails = updateDetails,
                itemType = itemType,
                isActionableTask = isActionableTask,
                dueDateLocal = dueDateLocal,
                dueTimeLocal = dueTimeLocal,
                dueDateKind = dueDateKind,
                updateDueDate = updateDueDate,
                priority = priority,
                status = status,
                courseOrGroupName = courseOrGroupName
            )
        }
    }

    fun deleteAcademicItem(itemId: Long) {
        viewModelScope.launch {
            repository.deleteAcademicItem(itemId)
            _databaseStatus.value = repository.checkDatabaseHealth()
        }
    }

    fun clearDiagnosticLogs() {
        viewModelScope.launch {
            repository.clearDiagnosticLogs()
            _databaseStatus.value = repository.checkDatabaseHealth()
        }
    }

    fun resetWhitelistDryRunStats() {
        viewModelScope.launch {
            repository.resetWhitelistDryRunStats()
        }
    }

    fun setGroupSelected(groupId: Long, selected: Boolean) {
        viewModelScope.launch {
            repository.setGroupSelected(groupId, selected)
            _databaseStatus.value = repository.checkDatabaseHealth()
        }
    }

    fun setTestResult(id: Int, resultState: TestResultState) {
        checklistStorage?.saveState(id, resultState)
        _testChecklist.update { list ->
            list.map { item ->
                if (item.id == id) item.copy(state = resultState) else item
            }
        }
    }

    fun resetChecklist() {
        checklistStorage?.clearAll()
        _testChecklist.value = defaultChecklist()
    }

    private fun loadInitialChecklist(): List<VerificationTestItem> {
        val defaults = defaultChecklist()
        val savedStates = checklistStorage?.loadStates(defaults.map { it.id }).orEmpty()
        return defaults.map { item ->
            item.copy(state = savedStates[item.id] ?: TestResultState.UNTESTED)
        }
    }

    private data class BaseSnapshot(
        val notifications: List<CapturedNotificationEntity>,
        val stats: CaptureStatsEntity,
        val uniqueCount: Int,
        val listenerStatus: ListenerStatus,
        val completedTaskIds: Set<Long>
    )

    private data class FilterState(
        val query: String,
        val filter: NotificationFilter,
        val academicCategory: AcademicCategory?,
        val subjects: List<String>,
        val selectedSubject: String?
    )

    private data class DiagMetricsSnapshot(
        val listenerStatus: ListenerStatus,
        val stats: CaptureStatsEntity,
        val uniqueStoredCount: Int,
        val statusCounts: Map<CaptureStatus, Int>,
        val logs: List<DiagnosticLogEntity>,
        val logFilter: DiagnosticLogFilter
    )

    private data class DiagRuntimeSnapshot(
        val dbStatus: String,
        val lastRefreshedAt: Long?,
        val isExporting: Boolean,
        val lastExportMessage: String?,
        val whitelistDryRunSummary: WhitelistDryRunSummary
    )

    class Factory(
        private val repository: NotificationRepository,
        private val listenerStateTracker: ListenerStateTracker,
        private val checklistStorage: ChecklistStorage? = null,
        private val subjectStorage: SubjectStorage? = null,
        private val taskCompletionStorage: TaskCompletionStorage? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                repository = repository,
                listenerStateTracker = listenerStateTracker,
                checklistStorage = checklistStorage,
                subjectStorage = subjectStorage,
                taskCompletionStorage = taskCompletionStorage
            ) as T
        }
    }

    companion object {
        fun defaultChecklist(): List<VerificationTestItem> = listOf(
            VerificationTestItem(
                id = 1,
                title = "1. Capture while WhatsApp is closed",
                howToTest = "Swipe WhatsApp and My Uni Groups out of Recents (or minimize both). Have someone send a message to a WhatsApp group, then open My Uni Groups.",
                expectedResult = "The group message appears on the Dashboard with status 'Captured', captured automatically without opening WhatsApp."
            ),
            VerificationTestItem(
                id = 2,
                title = "2. Identify correct WhatsApp group",
                howToTest = "Send a message in a named group (e.g., 'CS-301 Operating Systems') and check the card header and EXTRA_CONVERSATION_TITLE in Detail View.",
                expectedResult = "Card header displays the exact group name and tags it as a Group conversation."
            ),
            VerificationTestItem(
                id = 3,
                title = "3. Identify the sender",
                howToTest = "Have two different group members send messages in the same group.",
                expectedResult = "Each captured card attributes the correct sender name next to the group name."
            ),
            VerificationTestItem(
                id = 4,
                title = "4. Capture complete message text",
                howToTest = "Receive a multi-sentence announcement (150+ characters) such as a quiz syllabus or deadline notice. Tap the card to inspect Detail View.",
                expectedResult = "Full message body is extracted via MessagingStyle / EXTRA_BIG_TEXT without truncation."
            ),
            VerificationTestItem(
                id = 5,
                title = "5. Capture multiple bundled messages",
                howToTest = "Keep the shade untouched while 3 messages arrive rapidly in the same group, creating a bundled WhatsApp notification.",
                expectedResult = "All 3 individual messages are extracted and stored as separate unique entries tagged 'Bundled'."
            ),
            VerificationTestItem(
                id = 6,
                title = "6. Capture from multiple distinct groups",
                howToTest = "Receive messages in Group A and Group B concurrently while both notifications sit in the Android shade.",
                expectedResult = "Messages from both groups appear accurately without mixing senders or group titles."
            ),
            VerificationTestItem(
                id = 7,
                title = "7. Avoid duplicate entries",
                howToTest = "Trigger a bundle update (msg 1 arrives, then msg 2 updates the same notification). Compare 'Notifications' vs 'Unique Msgs' and 'Duplicates'.",
                expectedResult = "Msg 1 appears only once in the list while the 'Duplicates' counter increments when re-seen."
            ),
            VerificationTestItem(
                id = 8,
                title = "8. Persist across device restart",
                howToTest = "Restart your OnePlus 9, unlock the screen, wait ~10 seconds without opening My Uni Groups, and receive a new WhatsApp group message.",
                expectedResult = "Listener rebinds after boot unlock and captures the new message automatically (ensure Background Activity is allowed in Battery settings)."
            )
        )
    }
}
