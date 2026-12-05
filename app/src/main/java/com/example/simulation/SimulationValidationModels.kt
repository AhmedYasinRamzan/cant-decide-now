package com.example.simulation

import com.example.data.local.AcademicItemEntity
import com.example.data.local.AcademicLinkedSourceRow
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicReviewReason
import com.example.data.model.DueDateKind
import com.example.data.model.SourceRelationType

data class RatioMetric(
    val matched: Int,
    val total: Int
) {
    val rate: Double?
        get() = if (total == 0) null else matched.toDouble() / total.toDouble()
}

enum class MismatchKind {
    MISSED_ITEM,
    UNEXPECTED_ITEM,
    FORBIDDEN_ITEM_LEAKED,
    CATEGORY_MISMATCH,
    ACTIONABILITY_MISMATCH,
    STATUS_MISMATCH,
    DUE_DATE_MISMATCH,
    DUE_TIME_MISMATCH,
    REVIEW_STATE_MISMATCH,
    DUPLICATE_COUNT_MISMATCH,
    FOLLOW_UP_RELATION_MISSING,
    USER_EDIT_PROTECTION_FAILED,
    SOURCE_TRACEABILITY_INCOMPLETE,
    CAPTURED_COUNT_MISMATCH,
    SOURCE_RECORD_COUNT_EXCEEDED
}

data class ValidationMismatch(
    val kind: MismatchKind,
    val expectedId: String? = null,
    val actualItemId: Long? = null,
    val expectedValue: String? = null,
    val actualValue: String? = null,
    val explanation: String
)

data class ActualExtractedItemSnapshot(
    val item: AcademicItemEntity,
    val linkedSources: List<AcademicLinkedSourceRow>
)

data class ItemComparisonResult(
    val expectedId: String?,
    val actualItemId: Long?,
    val matched: Boolean,
    val categoryMatched: Boolean?,
    val actionabilityMatched: Boolean?,
    val statusMatched: Boolean?,
    val dueDateChecked: Boolean,
    val dueDateMatched: Boolean?,
    val dueTimeChecked: Boolean,
    val dueTimeMatched: Boolean?,
    val reviewStateChecked: Boolean,
    val reviewStateMatched: Boolean?,
    val followUpChecked: Boolean,
    val followUpMatched: Boolean?,
    val sourceTraceabilityPassed: Boolean?,
    val mismatches: List<ValidationMismatch>
)

data class ValidationMetrics(
    val truePositives: Int,
    val falsePositives: Int,
    val falseNegatives: Int,
    val matchedPairs: Int,
    val categoryMismatchCount: Int,
    val missedItemCount: Int,
    val unexpectedItemCount: Int,
    val categoryAccuracy: RatioMetric,
    val actionabilityAccuracy: RatioMetric,
    val dueDateAccuracy: RatioMetric,
    val explicitDueTimeAccuracy: RatioMetric,
    val missingDueTimeAccuracy: RatioMetric,
    val reviewStateAccuracy: RatioMetric,
    val duplicateDetectionPassed: Boolean,
    val followUpLinkingPassed: Boolean,
    val deadlineAndCancellationPassed: Boolean,
    val userEditProtectionPassed: Boolean,
    val sourceTraceabilityPassed: Boolean
) {
    val precision: Double?
        get() {
            val denom = truePositives + falsePositives
            return if (denom == 0) null else truePositives.toDouble() / denom.toDouble()
        }

    val recall: Double?
        get() {
            val denom = truePositives + falseNegatives
            return if (denom == 0) null else truePositives.toDouble() / denom.toDouble()
        }

    val f1Score: Double?
        get() {
            val p = precision ?: return null
            val r = recall ?: return null
            val sum = p + r
            return if (sum == 0.0) null else (2.0 * p * r) / sum
        }
}

data class SimulatedInputMessageRecord(
    val stepIndex: Int,
    val label: String,
    val groupName: String,
    val senderName: String,
    val messageText: String,
    val postTimeMs: Long,
    val isGroupConversation: Boolean,
    val isGroupSummary: Boolean,
    val isMultipleMessages: Boolean,
    val isTruncated: Boolean,
    val category: String?
)

data class ScenarioRunReport(
    val scenarioId: String,
    val scenarioTitle: String,
    val scenarioDescription: String,
    val anchorTimestampMs: Long,
    val timezoneId: String,
    val extractorEngineId: String,
    val selectedGroups: List<String>,
    val unselectedGroups: List<String>,
    val inputMessages: List<SimulatedInputMessageRecord>,
    val expectedItems: List<ExpectedAcademicItemAssertion>,
    val actualItems: List<ActualExtractedItemSnapshot>,
    val itemComparisons: List<ItemComparisonResult>,
    val metrics: ValidationMetrics,
    val mismatches: List<ValidationMismatch>,
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val actualCapturedNotificationCount: Int,
    val actualSourceRecordCount: Int
) {
    val passed: Boolean
        get() = mismatches.isEmpty() && errors.isEmpty()
}

data class SimulationSuiteReport(
    val schemaVersion: Int = SimulationReportExporter.REPORT_SCHEMA_VERSION,
    val environment: String = SimulationReportExporter.ENVIRONMENT_TAG,
    val runId: String,
    val generatedAtEpochMs: Long,
    val extractorEngineId: String,
    val scenarioReports: List<ScenarioRunReport>,
    val aggregateMetrics: ValidationMetrics
) {
    val passedScenarios: Int
        get() = scenarioReports.count { it.passed }

    val totalScenarios: Int
        get() = scenarioReports.size

    val allPassed: Boolean
        get() = scenarioReports.all { it.passed }
}
