package com.example.ui.viewmodel

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CaptureStatsEntity
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ChecklistStorage
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.SubjectStorage
import com.example.data.model.DiagnosticLevel
import com.example.data.model.ListenerStatus
import com.example.data.model.TestResultState
import com.example.data.model.VerificationTestItem
import com.example.data.repository.NotificationRepository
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

data class DashboardUiState(
    val allNotifications: List<CapturedNotificationEntity> = emptyList(),
    val filteredNotifications: List<CapturedNotificationEntity> = emptyList(),
    val stats: CaptureStatsEntity = CaptureStatsEntity(),
    val uniqueMessagesCount: Int = 0,
    val listenerStatus: ListenerStatus = ListenerStatus(),
    val searchQuery: String = "",
    val selectedFilter: NotificationFilter = NotificationFilter.ALL,
    val subjects: List<String> = emptyList(),
    val selectedSubject: String? = null
)

class MainViewModel(
    private val repository: NotificationRepository,
    private val listenerStateTracker: ListenerStateTracker,
    private val checklistStorage: ChecklistStorage? = null,
    private val subjectStorage: SubjectStorage? = null
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(NotificationFilter.ALL)
    private val _subjects = MutableStateFlow(subjectStorage?.loadSubjects().orEmpty())
    private val _selectedSubject = MutableStateFlow<String?>(null)

    private val _testChecklist = MutableStateFlow(loadInitialChecklist())
    val testChecklist: StateFlow<List<VerificationTestItem>> = _testChecklist.asStateFlow()

    val diagnosticLogs: StateFlow<List<DiagnosticLogEntity>> = repository.diagnosticLogs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val queryAndFilter = combine(
        searchQuery,
        selectedFilter,
        _subjects,
        _selectedSubject
    ) { query, filter, subjects, selectedSubject ->
        FilterState(query, filter, subjects, selectedSubject)
    }

    private val baseData = combine(
        repository.capturedNotifications,
        repository.captureStats,
        repository.uniqueMessageCount,
        listenerStateTracker.status
    ) { notifications, stats, uniqueCount, listenerStatus ->
        BaseSnapshot(notifications, stats, uniqueCount, listenerStatus)
    }

    val dashboardUiState: StateFlow<DashboardUiState> = combine(
        baseData,
        queryAndFilter
    ) { base, filterState ->
        val trimmed = filterState.query.trim().lowercase()
        val subjectTerm = filterState.selectedSubject?.trim()?.lowercase()
        val filtered = base.notifications.filter { item ->
            val matchesFilter = when (filterState.filter) {
                NotificationFilter.ALL -> true
                NotificationFilter.GROUPS_ONLY -> item.isGroupConversation
                NotificationFilter.BUNDLED_ONLY -> item.isMultipleMessages
                NotificationFilter.HIDDEN_PREVIEW -> item.isHiddenPreview
            }
            val matchesSubject = subjectTerm.isNullOrEmpty() ||
                item.groupOrConversationName.lowercase().contains(subjectTerm) ||
                item.senderName.lowercase().contains(subjectTerm) ||
                item.messageText.lowercase().contains(subjectTerm)
            val matchesQuery = trimmed.isEmpty() ||
                item.groupOrConversationName.lowercase().contains(trimmed) ||
                item.senderName.lowercase().contains(trimmed) ||
                item.messageText.lowercase().contains(trimmed)
            matchesFilter && matchesSubject && matchesQuery
        }

        DashboardUiState(
            allNotifications = base.notifications,
            filteredNotifications = filtered,
            stats = base.stats,
            uniqueMessagesCount = base.uniqueCount,
            listenerStatus = base.listenerStatus,
            searchQuery = filterState.query,
            selectedFilter = filterState.filter,
            subjects = filterState.subjects,
            selectedSubject = filterState.selectedSubject
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState()
    )

    fun observeNotificationDetail(id: Long): Flow<CapturedNotificationEntity?> =
        repository.observeNotificationById(id)

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFilterSelected(filter: NotificationFilter) {
        selectedFilter.value = filter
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

    fun deleteNotification(id: Long) {
        viewModelScope.launch {
            repository.deleteNotificationById(id)
        }
    }

    fun clearAllCapturedData() {
        searchQuery.value = ""
        selectedFilter.value = NotificationFilter.ALL
        _selectedSubject.value = null
        viewModelScope.launch {
            repository.clearAllCapturedData()
        }
    }

    fun clearDiagnosticLogs() {
        viewModelScope.launch {
            repository.clearDiagnosticLogs()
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
        val listenerStatus: ListenerStatus
    )

    private data class FilterState(
        val query: String,
        val filter: NotificationFilter,
        val subjects: List<String>,
        val selectedSubject: String?
    )

    class Factory(
        private val repository: NotificationRepository,
        private val listenerStateTracker: ListenerStateTracker,
        private val checklistStorage: ChecklistStorage? = null,
        private val subjectStorage: SubjectStorage? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, listenerStateTracker, checklistStorage, subjectStorage) as T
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
