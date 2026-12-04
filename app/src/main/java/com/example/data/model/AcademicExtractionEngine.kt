package com.example.data.model

import java.time.ZoneId

data class AcademicExtractionInput(
    val notificationId: Long? = null,
    val notificationFingerprint: String? = null,
    val groupName: String,
    val groupNormalizedName: String,
    val senderName: String,
    val messageText: String,
    val messageTimestamp: Long,
    val isTruncated: Boolean = false,
    val captureStatus: CaptureStatus = CaptureStatus.NEW,
    val category: String? = null,
    val timezoneId: String = ZoneId.systemDefault().id
)

data class ExtractedDateInfo(
    val dueDateLocal: String? = null,
    val dueTimeLocal: String? = null,
    val dueDateKind: DueDateKind = DueDateKind.NONE,
    val dueTextRaw: String? = null,
    val reviewReason: AcademicReviewReason? = null
)

data class ExtractedAcademicCandidate(
    val itemType: AcademicItemType,
    val isActionableTask: Boolean,
    val title: String,
    val details: String? = null,
    val anchorKey: String? = null,
    val targetItemTypeHint: AcademicItemType? = null,
    val dateInfo: ExtractedDateInfo = ExtractedDateInfo(),
    val priority: AcademicPriority = AcademicPriority.MEDIUM,
    val confidence: AcademicConfidence = AcademicConfidence.MEDIUM,
    val needsReview: Boolean = false,
    val reviewReason: AcademicReviewReason? = null,
    val extractedSnippet: String? = null,
    val dedupKeyHint: String
)

data class AcademicExtractionResult(
    val engineId: String,
    val candidates: List<ExtractedAcademicCandidate> = emptyList()
)

interface AcademicExtractionEngine {
    val engineId: String
    suspend fun extract(input: AcademicExtractionInput): AcademicExtractionResult
}
