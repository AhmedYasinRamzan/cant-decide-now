package com.example.simulation

import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicReviewReason
import com.example.data.model.DueDateKind
import com.example.data.model.ExtractedNotificationPayload
import com.example.data.model.SourceRelationType

sealed class SimulationStep {
    abstract val label: String

    data class PostNotification(
        override val label: String,
        val payload: ExtractedNotificationPayload
    ) : SimulationStep()

    data class ManualEditItem(
        override val label: String,
        val targetTitleContains: String,
        val newTitle: String? = null,
        val newDueDateLocal: String? = null,
        val newDueTimeLocal: String? = null,
        val updateDueDate: Boolean = false,
        val newStatus: AcademicItemStatus? = null
    ) : SimulationStep()

    data class ToggleCompleteItem(
        override val label: String,
        val targetTitleContains: String
    ) : SimulationStep()

    data class DeleteItem(
        override val label: String,
        val targetTitleContains: String
    ) : SimulationStep()

    data class ClearCapturedHistory(
        override val label: String = "Clear captured WhatsApp history"
    ) : SimulationStep()
}

data class ExpectedAcademicItemAssertion(
    val id: String,
    val titleContains: String,
    val expectedType: AcademicItemType,
    val expectedActionable: Boolean,
    val expectedStatus: AcademicItemStatus = AcademicItemStatus.ACTIVE,
    val expectedDueDateLocal: String? = null,
    val expectedDueTimeLocal: String? = null,
    val expectedDueDateKind: DueDateKind? = null,
    val checkDueDate: Boolean = false,
    val checkDueTime: Boolean = checkDueDate,
    val expectedNeedsReview: Boolean? = null,
    val expectedReviewReason: AcademicReviewReason? = null,
    val expectedSourceRelations: Set<SourceRelationType> = emptySet(),
    val expectedMinSourceCount: Int = 1
)

data class SimulationScenario(
    val id: String,
    val title: String,
    val description: String,
    val anchorTimestampMs: Long,
    val timezoneId: String = "Asia/Karachi",
    val selectedGroups: List<String>,
    val unselectedGroups: List<String> = emptyList(),
    val steps: List<SimulationStep>,
    val expectedItems: List<ExpectedAcademicItemAssertion>,
    val expectedTotalAcademicItems: Int? = null,
    val expectedMaxAcademicSourceRecords: Int? = null,
    val expectedCapturedNotificationsAfterRun: Int? = null,
    val forbiddenTitleSubstrings: List<String> = emptyList(),
    val unreviewedSourceKeys: Set<String> = emptySet(),
    val invalidTimestampSourceKeys: Set<String> = emptySet()
)
