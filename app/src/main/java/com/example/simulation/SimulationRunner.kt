package com.example.simulation

import com.example.data.model.LocalRuleBasedAcademicExtractor
import kotlinx.coroutines.flow.first
import java.util.UUID

/**
 * Deterministic runner that executes synthetic scenarios independently inside an isolated
 * SimulationSandboxEnvironment (resetting the sandbox before each scenario) and evaluates
 * actual extracted items against ground-truth expectations.
 */
class SimulationRunner(
    private val sandbox: SimulationSandboxEnvironment,
    private val extractorEngineId: String = LocalRuleBasedAcademicExtractor.ENGINE_ID
) {

    suspend fun runScenario(scenario: SimulationScenario): ScenarioRunReport {
        val inputMessages = extractInputMessages(scenario)
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()

        try {
            sandbox.executeScenario(scenario)
        } catch (err: Exception) {
            errors.add("Scenario execution error: ${err.javaClass.simpleName}: ${err.message.orEmpty()}")
        }

        val actualEntities = sandbox.database.academicItemDao().observeAll().first()
        val actualSnapshots = actualEntities.map { entity ->
            val sources = sandbox.database.academicItemSourceDao().getSourcesForItem(entity.id)
            ActualExtractedItemSnapshot(item = entity, linkedSources = sources)
        }
        val actualCapturedCount = sandbox.database.capturedNotificationDao().getUniqueCount()
        val actualSourceCount = sandbox.database.academicSourceRecordDao().getCount()

        if (scenario.expectedItems.isEmpty() && actualSnapshots.isEmpty()) {
            warnings.add("Scenario has 0 expected items and 0 actual items; precision/recall are undefined (null).")
        }

        val evaluation = SimulationValidationEvaluator.evaluate(
            scenario = scenario,
            actualItems = actualSnapshots,
            actualCapturedNotificationCount = actualCapturedCount,
            actualSourceRecordCount = actualSourceCount
        )

        return ScenarioRunReport(
            scenarioId = scenario.id,
            scenarioTitle = scenario.title,
            scenarioDescription = scenario.description,
            anchorTimestampMs = scenario.anchorTimestampMs,
            timezoneId = scenario.timezoneId,
            extractorEngineId = extractorEngineId,
            selectedGroups = scenario.selectedGroups,
            unselectedGroups = scenario.unselectedGroups,
            inputMessages = inputMessages,
            expectedItems = scenario.expectedItems,
            actualItems = actualSnapshots,
            itemComparisons = evaluation.itemComparisons,
            metrics = evaluation.metrics,
            mismatches = evaluation.mismatches,
            warnings = warnings,
            errors = errors,
            actualCapturedNotificationCount = actualCapturedCount,
            actualSourceRecordCount = actualSourceCount
        )
    }

    suspend fun runSuite(
        scenarios: List<SimulationScenario> = SimulationDatasets.allPredefinedScenarios(),
        runId: String = "sim_run_${UUID.randomUUID().toString().take(8)}",
        generatedAtEpochMs: Long = System.currentTimeMillis()
    ): SimulationSuiteReport {
        val reports = scenarios.map { scenario ->
            runScenario(scenario)
        }
        val aggregate = SimulationValidationEvaluator.aggregate(reports)
        return SimulationSuiteReport(
            schemaVersion = SimulationReportExporter.REPORT_SCHEMA_VERSION,
            environment = SimulationReportExporter.ENVIRONMENT_TAG,
            runId = runId,
            generatedAtEpochMs = generatedAtEpochMs,
            extractorEngineId = extractorEngineId,
            scenarioReports = reports,
            aggregateMetrics = aggregate
        )
    }

    private fun extractInputMessages(scenario: SimulationScenario): List<SimulatedInputMessageRecord> {
        val records = mutableListOf<SimulatedInputMessageRecord>()
        scenario.steps.forEachIndexed { idx, step ->
            if (step is SimulationStep.PostNotification) {
                val p = step.payload
                if (p.messages.isNotEmpty()) {
                    p.messages.forEach { msg ->
                        records.add(
                            SimulatedInputMessageRecord(
                                stepIndex = idx,
                                label = step.label,
                                groupName = msg.groupOrConversationName ?: p.groupOrConversationName,
                                senderName = msg.senderName ?: p.primarySender ?: "Unknown",
                                messageText = msg.messageText,
                                postTimeMs = msg.timestamp,
                                isGroupConversation = msg.isGroupConversation ?: p.isGroupConversation,
                                isGroupSummary = p.isGroupSummary,
                                isMultipleMessages = p.isMultipleMessages,
                                isTruncated = p.isTruncated,
                                category = p.category
                            )
                        )
                    }
                } else {
                    records.add(
                        SimulatedInputMessageRecord(
                            stepIndex = idx,
                            label = step.label,
                            groupName = p.groupOrConversationName,
                            senderName = p.primarySender ?: "Unknown",
                            messageText = p.primaryMessageText,
                            postTimeMs = p.postTime,
                            isGroupConversation = p.isGroupConversation,
                            isGroupSummary = p.isGroupSummary,
                            isMultipleMessages = p.isMultipleMessages,
                            isTruncated = p.isTruncated,
                            category = p.category
                        )
                    )
                }
            }
        }
        return records
    }
}
