package com.example.data.model

enum class CaptureStatus(val label: String) {
    NEW("Captured"),
    UPDATED("Updated"),
    MULTI_MESSAGE("Bundled"),
    TRUNCATED("Potentially Truncated"),
    SUMMARY_ONLY("Summary Only"),
    HIDDEN_PREVIEW("Hidden Preview"),
    EMPTY("Empty Notification"),
    UNSUPPORTED_FORMAT("Unsupported Format"),
    SYSTEM_STATUS("Status Notice")
}

enum class DiagnosticLevel {
    INFO,
    WARN,
    ERROR
}

data class ExtractedMessageItem(
    val senderName: String?,
    val messageText: String,
    val timestamp: Long,
    val mimeType: String? = null,
    val fromMessagingStyle: Boolean = false,
    val groupOrConversationName: String? = null,
    val isGroupConversation: Boolean? = null
)

data class ExtractedNotificationPayload(
    val packageName: String,
    val notificationKey: String,
    val notificationId: Int,
    val tag: String?,
    val groupKey: String?,
    val groupOrConversationName: String,
    val isGroupConversation: Boolean,
    val isGroupSummary: Boolean,
    val postTime: Long,
    val category: String?,
    val visibility: Int,
    val isHiddenPreview: Boolean,
    val isMultipleMessages: Boolean,
    val isTruncated: Boolean,
    val captureStatus: CaptureStatus,
    val messages: List<ExtractedMessageItem>,
    val primarySender: String?,
    val primaryMessageText: String,
    val rawExtrasJson: String,
    val shouldSkipAsRedundantSummary: Boolean = false,
    val extractionStrategy: String = "UNKNOWN",
    val shortcutId: String? = null,
    val locusId: String? = null,
    val messagingStyleIsGroupConversation: Boolean? = null,
    val extraIsGroupConversation: Boolean? = null,
    val conversationTitleRaw: String? = null
)

data class ListenerStatus(
    val isPermissionGranted: Boolean = false,
    val isServiceConnected: Boolean = false,
    val connectedAt: Long? = null,
    val disconnectedAt: Long? = null,
    val activeWhatsAppNotifications: Int = 0
)

enum class TestResultState {
    UNTESTED,
    PASSED,
    FAILED
}

data class VerificationTestItem(
    val id: Int,
    val title: String,
    val howToTest: String,
    val expectedResult: String,
    val state: TestResultState = TestResultState.UNTESTED
)
