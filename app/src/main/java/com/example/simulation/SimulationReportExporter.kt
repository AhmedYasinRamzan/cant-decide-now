package com.example.simulation

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Exports structured SIMULATION_SANDBOX JSON reports via Android Storage Access Framework (SAF).
 * Report schema is versioned independently from the application version.
 * Only synthetic simulation data is ever serialized; production records, personal information,
 * real WhatsApp identifiers, and device metadata are strictly excluded.
 */
object SimulationReportExporter {

    const val REPORT_SCHEMA_VERSION: Int = 1
    const val ENVIRONMENT_TAG: String = "SIMULATION_SANDBOX"

    private val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC)

    fun defaultExportFileName(timestampMs: Long = System.currentTimeMillis()): String {
        val compact = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneOffset.UTC)
            .format(Instant.ofEpochMilli(timestampMs))
        return "larping101_sim_report_$compact.json"
    }

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        report: SimulationSuiteReport
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Unable to open destination output stream")
            stream.use { out ->
                writeJsonToStream(report, out)
            }
            report.totalScenarios
        }
    }

    fun writeJsonToStream(
        report: SimulationSuiteReport,
        outputStream: OutputStream
    ) {
        val json = buildReportJson(report)
        outputStream.write(json.toByteArray(StandardCharsets.UTF_8))
        outputStream.flush()
    }

    fun buildReportJson(report: SimulationSuiteReport): String {
        val root = JSONObject().apply {
            put("reportSchemaVersion", report.schemaVersion)
            put("environment", report.environment)
            put("runId", report.runId)
            put("generatedAtEpochMs", report.generatedAtEpochMs)
            put("generatedAtUtc", formatIso(report.generatedAtEpochMs))
            put("extractorEngineId", report.extractorEngineId)
            put("passedScenarios", report.passedScenarios)
            put("totalScenarios", report.totalScenarios)
            put("allPassed", report.allPassed)
            put("aggregateMetrics", serializeMetrics(report.aggregateMetrics))
            put(
                "scenarios",
                JSONArray().apply {
                    report.scenarioReports.forEach { put(serializeScenario(it)) }
                }
            )
        }
        return root.toString(2)
    }

    private fun serializeScenario(s: ScenarioRunReport): JSONObject {
        return JSONObject().apply {
            put("scenarioId", s.scenarioId)
            put("scenarioTitle", s.scenarioTitle)
            put("scenarioDescription", s.scenarioDescription)
            put("anchorTimestampMs", s.anchorTimestampMs)
            put("anchorTimestampUtc", formatIso(s.anchorTimestampMs))
            put("timezoneId", s.timezoneId)
            put("extractorEngineId", s.extractorEngineId)
            put("passed", s.passed)
            put("selectedGroups", JSONArray(s.selectedGroups))
            put("unselectedGroups", JSONArray(s.unselectedGroups))
            put("actualCapturedNotificationCount", s.actualCapturedNotificationCount)
            put("actualSourceRecordCount", s.actualSourceRecordCount)
            put("metrics", serializeMetrics(s.metrics))
            put(
                "inputMessages",
                JSONArray().apply {
                    s.inputMessages.forEach { msg ->
                        put(
                            JSONObject().apply {
                                put("stepIndex", msg.stepIndex)
                                put("label", msg.label)
                                put("groupName", msg.groupName)
                                put("senderName", msg.senderName)
                                put("messageText", msg.messageText)
                                put("postTimeMs", msg.postTimeMs)
                                put("isGroupConversation", msg.isGroupConversation)
                                put("isGroupSummary", msg.isGroupSummary)
                                put("isMultipleMessages", msg.isMultipleMessages)
                                put("isTruncated", msg.isTruncated)
                                put("category", msg.category ?: JSONObject.NULL)
                            }
                        )
                    }
                }
            )
            put(
                "expectedItems",
                JSONArray().apply {
                    s.expectedItems.forEach { exp ->
                        put(
                            JSONObject().apply {
                                put("id", exp.id)
                                put("titleContains", exp.titleContains)
                                put("expectedType", exp.expectedType.name)
                                put("expectedActionable", exp.expectedActionable)
                                put("expectedStatus", exp.expectedStatus.name)
                                put("checkDueDate", exp.checkDueDate)
                                put("expectedDueDateLocal", exp.expectedDueDateLocal ?: JSONObject.NULL)
                                put("expectedDueTimeLocal", exp.expectedDueTimeLocal ?: JSONObject.NULL)
                                put("expectedDueDateKind", exp.expectedDueDateKind?.name ?: JSONObject.NULL)
                                put("expectedNeedsReview", exp.expectedNeedsReview ?: JSONObject.NULL)
                                put("expectedReviewReason", exp.expectedReviewReason?.name ?: JSONObject.NULL)
                                put("expectedSourceRelations", JSONArray(exp.expectedSourceRelations.map { it.name }.sorted()))
                                put("expectedMinSourceCount", exp.expectedMinSourceCount)
                            }
                        )
                    }
                }
            )
            put(
                "actualItems",
                JSONArray().apply {
                    s.actualItems.forEach { snap ->
                        val item = snap.item
                        put(
                            JSONObject().apply {
                                put("id", item.id)
                                put("itemType", item.itemType)
                                put("isActionableTask", item.isActionableTask)
                                put("status", item.status)
                                put("title", item.title)
                                put("details", item.details ?: JSONObject.NULL)
                                put("courseOrGroupName", item.courseOrGroupName)
                                put("anchorKey", item.anchorKey ?: JSONObject.NULL)
                                put("dueDateLocal", item.dueDateLocal ?: JSONObject.NULL)
                                put("dueTimeLocal", item.dueTimeLocal ?: JSONObject.NULL)
                                put("dueDateKind", item.dueDateKind)
                                put("dueTextRaw", item.dueTextRaw ?: JSONObject.NULL)
                                put("sourceTimezoneId", item.sourceTimezoneId ?: JSONObject.NULL)
                                put("priority", item.priority)
                                put("confidence", item.confidence)
                                put("needsReview", item.needsReview)
                                put("reviewReason", item.reviewReason ?: JSONObject.NULL)
                                put("isUserEdited", item.isUserEdited)
                                put("userEditedFieldsMask", item.userEditedFieldsMask)
                                put("extractorId", item.extractorId)
                                put(
                                    "linkedSources",
                                    JSONArray().apply {
                                        snap.linkedSources.forEach { src ->
                                            put(
                                                JSONObject().apply {
                                                    put("sourceRecordId", src.sourceRecordId)
                                                    put("relationType", src.relationType)
                                                    put("extractedSnippet", src.extractedSnippet ?: JSONObject.NULL)
                                                    put("groupName", src.groupName)
                                                    put("senderName", src.senderName)
                                                    put("messageText", src.messageText)
                                                    put("messageTimestamp", src.messageTimestamp)
                                                    put("isTruncatedSource", src.isTruncatedSource)
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            )
            put(
                "itemComparisons",
                JSONArray().apply {
                    s.itemComparisons.forEach { cmp ->
                        put(
                            JSONObject().apply {
                                put("expectedId", cmp.expectedId ?: JSONObject.NULL)
                                put("actualItemId", cmp.actualItemId ?: JSONObject.NULL)
                                put("matched", cmp.matched)
                                put("categoryMatched", cmp.categoryMatched ?: JSONObject.NULL)
                                put("actionabilityMatched", cmp.actionabilityMatched ?: JSONObject.NULL)
                                put("statusMatched", cmp.statusMatched ?: JSONObject.NULL)
                                put("dueDateChecked", cmp.dueDateChecked)
                                put("dueDateMatched", cmp.dueDateMatched ?: JSONObject.NULL)
                                put("dueTimeChecked", cmp.dueTimeChecked)
                                put("dueTimeMatched", cmp.dueTimeMatched ?: JSONObject.NULL)
                                put("reviewStateChecked", cmp.reviewStateChecked)
                                put("reviewStateMatched", cmp.reviewStateMatched ?: JSONObject.NULL)
                                put("followUpChecked", cmp.followUpChecked)
                                put("followUpMatched", cmp.followUpMatched ?: JSONObject.NULL)
                                put("sourceTraceabilityPassed", cmp.sourceTraceabilityPassed ?: JSONObject.NULL)
                            }
                        )
                    }
                }
            )
            put(
                "mismatches",
                JSONArray().apply {
                    s.mismatches.forEach { m ->
                        put(
                            JSONObject().apply {
                                put("kind", m.kind.name)
                                put("expectedId", m.expectedId ?: JSONObject.NULL)
                                put("actualItemId", m.actualItemId ?: JSONObject.NULL)
                                put("expectedValue", m.expectedValue ?: JSONObject.NULL)
                                put("actualValue", m.actualValue ?: JSONObject.NULL)
                                put("explanation", m.explanation)
                            }
                        )
                    }
                }
            )
            put("warnings", JSONArray(s.warnings))
            put("errors", JSONArray(s.errors))
        }
    }

    private fun serializeMetrics(m: ValidationMetrics): JSONObject {
        return JSONObject().apply {
            put("truePositives", m.truePositives)
            put("falsePositives", m.falsePositives)
            put("falseNegatives", m.falseNegatives)
            put("precision", m.precision ?: JSONObject.NULL)
            put("recall", m.recall ?: JSONObject.NULL)
            put("f1Score", m.f1Score ?: JSONObject.NULL)
            put("matchedPairs", m.matchedPairs)
            put("categoryMismatchCount", m.categoryMismatchCount)
            put("missedItemCount", m.missedItemCount)
            put("unexpectedItemCount", m.unexpectedItemCount)
            put("categoryAccuracy", serializeRatio(m.categoryAccuracy))
            put("actionabilityAccuracy", serializeRatio(m.actionabilityAccuracy))
            put("dueDateAccuracy", serializeRatio(m.dueDateAccuracy))
            put("explicitDueTimeAccuracy", serializeRatio(m.explicitDueTimeAccuracy))
            put("missingDueTimeAccuracy", serializeRatio(m.missingDueTimeAccuracy))
            put("reviewStateAccuracy", serializeRatio(m.reviewStateAccuracy))
            put("duplicateDetectionPassed", m.duplicateDetectionPassed)
            put("followUpLinkingPassed", m.followUpLinkingPassed)
            put("deadlineAndCancellationPassed", m.deadlineAndCancellationPassed)
            put("userEditProtectionPassed", m.userEditProtectionPassed)
            put("sourceTraceabilityPassed", m.sourceTraceabilityPassed)
        }
    }

    private fun serializeRatio(r: RatioMetric): JSONObject {
        return JSONObject().apply {
            put("matched", r.matched)
            put("total", r.total)
            put("rate", r.rate ?: JSONObject.NULL)
        }
    }

    private fun formatIso(epochMs: Long): String {
        return isoFormatter.format(Instant.ofEpochMilli(epochMs))
    }
}
