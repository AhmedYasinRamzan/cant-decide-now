package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AcademicItemEntity
import com.example.data.local.AcademicLinkedSourceRow
import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicReviewReason
import com.example.data.model.DueDateKind
import com.example.data.model.LocalRuleBasedAcademicExtractor
import com.example.data.model.SourceRelationType
import com.example.data.model.TestResultState
import com.example.simulation.ActualExtractedItemSnapshot
import com.example.simulation.ExpectedAcademicItemAssertion
import com.example.simulation.MismatchKind
import com.example.simulation.SimulationDatasets
import com.example.simulation.SimulationReportExporter
import com.example.simulation.SimulationRunner
import com.example.simulation.SimulationSandboxEnvironment
import com.example.simulation.SimulationSandboxFactory
import com.example.simulation.SimulationScenario
import com.example.simulation.SimulationStep
import com.example.simulation.SimulationValidationEvaluator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppStage2SimulationMilestoneBTest {

    private lateinit var context: Context
    private lateinit var sandbox: SimulationSandboxEnvironment
    private lateinit var runner: SimulationRunner

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        sandbox = SimulationSandboxFactory.create(
            context = context,
            defaultTimezoneId = SimulationDatasets.DEFAULT_TIMEZONE_ID,
            allowMainThreadQueries = true
        )
        runner = SimulationRunner(sandbox = sandbox)
    }

    @After
    fun tearDown() {
        runBlocking { sandbox.resetSandbox() }
        sandbox.close()
        context.deleteDatabase(SimulationSandboxFactory.SANDBOX_DB_NAME)
    }

    @Test
    fun allSixScenariosPassWithExactMetrics() = runBlocking {
        val suite = runner.runSuite(
            scenarios = SimulationDatasets.allPredefinedScenarios(),
            runId = "test_suite_01",
            generatedAtEpochMs = SimulationDatasets.DEFAULT_ANCHOR_MS
        )

        assertEquals(6, suite.totalScenarios)
        assertEquals(6, suite.passedScenarios)
        assertTrue("Expected all 6 scenarios to pass, mismatches: ${suite.scenarioReports.flatMap { it.mismatches }}", suite.allPassed)

        val agg = suite.aggregateMetrics
        assertEquals(25, agg.truePositives)
        assertEquals(0, agg.falsePositives)
        assertEquals(0, agg.falseNegatives)
        assertEquals(1.0, agg.precision!!, 0.0001)
        assertEquals(1.0, agg.recall!!, 0.0001)
        assertEquals(1.0, agg.f1Score!!, 0.0001)
        assertEquals(1.0, agg.categoryAccuracy.rate!!, 0.0001)
        assertEquals(1.0, agg.actionabilityAccuracy.rate!!, 0.0001)
        assertEquals(1.0, agg.dueDateAccuracy.rate!!, 0.0001)
        assertEquals(1.0, agg.explicitDueTimeAccuracy.rate!!, 0.0001)
        assertEquals(1.0, agg.missingDueTimeAccuracy.rate!!, 0.0001)
        assertEquals(1.0, agg.reviewStateAccuracy.rate!!, 0.0001)
        assertTrue(agg.duplicateDetectionPassed)
        assertTrue(agg.followUpLinkingPassed)
        assertTrue(agg.deadlineAndCancellationPassed)
        assertTrue(agg.userEditProtectionPassed)
        assertTrue(agg.sourceTraceabilityPassed)
    }

    @Test
    fun precisionRecallF1AndZeroDenominators() {
        // Zero-denominator scenario (0 expected, 0 actual) -> all rates MUST be null, never NaN or 1.0
        val emptyScenario = SimulationScenario(
            id = "empty_zero_denom",
            title = "Empty",
            description = "Zero denominator test",
            anchorTimestampMs = SimulationDatasets.DEFAULT_ANCHOR_MS,
            selectedGroups = emptyList(),
            steps = emptyList(),
            expectedItems = emptyList()
        )
        val emptyOut = SimulationValidationEvaluator.evaluate(emptyScenario, emptyList(), 0, 0)
        assertEquals(0, emptyOut.metrics.truePositives)
        assertEquals(0, emptyOut.metrics.falsePositives)
        assertEquals(0, emptyOut.metrics.falseNegatives)
        assertNull(emptyOut.metrics.precision)
        assertNull(emptyOut.metrics.recall)
        assertNull(emptyOut.metrics.f1Score)
        assertNull(emptyOut.metrics.categoryAccuracy.rate)
        assertNull(emptyOut.metrics.actionabilityAccuracy.rate)
        assertNull(emptyOut.metrics.dueDateAccuracy.rate)
        assertNull(emptyOut.metrics.explicitDueTimeAccuracy.rate)
        assertNull(emptyOut.metrics.missingDueTimeAccuracy.rate)
        assertNull(emptyOut.metrics.reviewStateAccuracy.rate)

        // Mixed TP=2, FP=1 (unexpected), FN=1 (missed) -> P=2/3, R=2/3, F1=2/3
        val mixedScenario = SimulationScenario(
            id = "mixed_metrics",
            title = "Mixed",
            description = "Mixed TP/FP/FN",
            anchorTimestampMs = SimulationDatasets.DEFAULT_ANCHOR_MS,
            selectedGroups = listOf("CS-101"),
            steps = emptyList(),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion("e1", "Assignment 1", AcademicItemType.ASSIGNMENT, true),
                ExpectedAcademicItemAssertion("e2", "Quiz 1", AcademicItemType.QUIZ, true),
                ExpectedAcademicItemAssertion("e3", "Midterm", AcademicItemType.EXAM, true)
            )
        )
        val actuals = listOf(
            fakeSnapshot(1L, "Assignment 1", AcademicItemType.ASSIGNMENT, true),
            fakeSnapshot(2L, "Quiz 1", AcademicItemType.QUIZ, true),
            fakeSnapshot(3L, "Random Noise Task", AcademicItemType.ANNOUNCEMENT, false)
        )
        val mixedOut = SimulationValidationEvaluator.evaluate(mixedScenario, actuals, 3, 3)
        assertEquals(2, mixedOut.metrics.truePositives)
        assertEquals(1, mixedOut.metrics.falsePositives)
        assertEquals(1, mixedOut.metrics.falseNegatives)
        assertEquals(1, mixedOut.metrics.missedItemCount)
        assertEquals(1, mixedOut.metrics.unexpectedItemCount)
        assertEquals(0, mixedOut.metrics.categoryMismatchCount)
        assertEquals(2.0 / 3.0, mixedOut.metrics.precision!!, 0.0001)
        assertEquals(2.0 / 3.0, mixedOut.metrics.recall!!, 0.0001)
        assertEquals(2.0 / 3.0, mixedOut.metrics.f1Score!!, 0.0001)
    }

    @Test
    fun distinguishesMissingFromCategoryDateTimeAndReviewMismatches() {
        val scenario = SimulationScenario(
            id = "mismatch_diagnostics",
            title = "Mismatch Diagnostics",
            description = "Checks category, fabricated date/time, and review mismatches",
            anchorTimestampMs = SimulationDatasets.DEFAULT_ANCHOR_MS,
            selectedGroups = listOf("CS-101"),
            steps = emptyList(),
            expectedItems = listOf(
                // Category mismatch (extracted as ANNOUNCEMENT instead of ASSIGNMENT)
                ExpectedAcademicItemAssertion("m_cat", "Assignment 1", AcademicItemType.ASSIGNMENT, true),
                // Fabricated due date & time when expected null
                ExpectedAcademicItemAssertion(
                    id = "m_date",
                    titleContains = "Quiz 1",
                    expectedType = AcademicItemType.QUIZ,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = null,
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.NONE,
                    expectedNeedsReview = true,
                    expectedReviewReason = AcademicReviewReason.MISSING_DUE_DATE
                ),
                // Missed item
                ExpectedAcademicItemAssertion("m_miss", "Final Exam", AcademicItemType.EXAM, true)
            )
        )

        val actuals = listOf(
            fakeSnapshot(10L, "Assignment 1", AcademicItemType.ANNOUNCEMENT, false),
            fakeSnapshot(
                id = 11L,
                title = "Quiz 1",
                type = AcademicItemType.QUIZ,
                actionable = true,
                dueDateLocal = "2026-12-18",
                dueTimeLocal = "23:59",
                dueDateKind = DueDateKind.DATE_AND_TIME,
                needsReview = false,
                reviewReason = null
            )
        )

        val out = SimulationValidationEvaluator.evaluate(scenario, actuals, 2, 2)
        val kinds = out.mismatches.map { it.kind }.toSet()
        assertTrue(MismatchKind.CATEGORY_MISMATCH in kinds)
        assertTrue(MismatchKind.ACTIONABILITY_MISMATCH in kinds)
        assertTrue(MismatchKind.DUE_DATE_MISMATCH in kinds)
        assertTrue(MismatchKind.DUE_TIME_MISMATCH in kinds)
        assertTrue(MismatchKind.REVIEW_STATE_MISMATCH in kinds)
        assertTrue(MismatchKind.MISSED_ITEM in kinds)

        // Category mismatch is distinguished from missed item
        assertEquals(1, out.metrics.categoryMismatchCount)
        assertEquals(1, out.metrics.missedItemCount)
        assertEquals(0.0, out.metrics.dueDateAccuracy.rate!!, 0.0001)
        assertNull(out.metrics.explicitDueTimeAccuracy.rate)
        assertEquals(0.0, out.metrics.missingDueTimeAccuracy.rate!!, 0.0001)
        assertEquals(0.0, out.metrics.reviewStateAccuracy.rate!!, 0.0001)
        assertTrue(out.mismatches.all { it.explanation.isNotBlank() })
    }

    @Test
    fun detectsFollowUpUserEditAndTraceabilityFailures() {
        val scenario = SimulationScenario(
            id = "lifecycle_failures",
            title = "Lifecycle Failures",
            description = "Verifies follow-up, user-edit, and traceability failure flags",
            anchorTimestampMs = SimulationDatasets.DEFAULT_ANCHOR_MS,
            selectedGroups = listOf("CS-101"),
            steps = listOf(
                SimulationStep.ManualEditItem(
                    label = "Manual due edit",
                    targetTitleContains = "Assignment 4",
                    newDueDateLocal = "2026-12-22",
                    newDueTimeLocal = "18:00",
                    updateDueDate = true
                )
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion(
                    id = "lf_assign",
                    titleContains = "Assignment 4",
                    expectedType = AcademicItemType.ASSIGNMENT,
                    expectedActionable = true,
                    expectedSourceRelations = setOf(SourceRelationType.ORIGIN, SourceRelationType.DEADLINE_UPDATE),
                    expectedMinSourceCount = 2
                )
            )
        )

        // Actual item has empty linkedSources (traceability & follow-up fail) and overwritten due date (user-edit fail)
        val brokenActual = ActualExtractedItemSnapshot(
            item = AcademicItemEntity(
                id = 50L,
                dedupKey = "k50",
                originType = AcademicItemOrigin.WHATSAPP_EXTRACTED.name,
                itemType = AcademicItemType.ASSIGNMENT.name,
                isActionableTask = true,
                title = "Assignment 4",
                courseOrGroupName = "CS-101",
                groupNormalizedName = "cs-101",
                dueDateLocal = "2026-12-25",
                dueTimeLocal = null,
                dueDateKind = DueDateKind.DATE_ONLY.name,
                isUserEdited = false,
                createdAt = SimulationDatasets.DEFAULT_ANCHOR_MS,
                updatedAt = SimulationDatasets.DEFAULT_ANCHOR_MS
            ),
            linkedSources = emptyList()
        )

        val out = SimulationValidationEvaluator.evaluate(scenario, listOf(brokenActual), 1, 0)
        assertFalse(out.metrics.duplicateDetectionPassed)
        assertFalse(out.metrics.followUpLinkingPassed)
        assertFalse(out.metrics.deadlineAndCancellationPassed)
        assertFalse(out.metrics.userEditProtectionPassed)
        assertFalse(out.metrics.sourceTraceabilityPassed)

        val kinds = out.mismatches.map { it.kind }.toSet()
        assertTrue(MismatchKind.DUPLICATE_COUNT_MISMATCH in kinds)
        assertTrue(MismatchKind.FOLLOW_UP_RELATION_MISSING in kinds)
        assertTrue(MismatchKind.USER_EDIT_PROTECTION_FAILED in kinds)
        assertTrue(MismatchKind.SOURCE_TRACEABILITY_INCOMPLETE in kinds)
    }

    @Test
    fun jsonReportSchemaVersioningAndStreamExport() = runBlocking {
        val suite = runner.runSuite(
            scenarios = listOf(
                SimulationDatasets.scenario1AllNineCategories(),
                SimulationDatasets.scenario5FollowUpsDedupAndEditProtection()
            ),
            runId = "sim_run_schema_check",
            generatedAtEpochMs = SimulationDatasets.DEFAULT_ANCHOR_MS
        )

        val outStream = ByteArrayOutputStream()
        SimulationReportExporter.writeJsonToStream(suite, outStream)
        val jsonText = outStream.toString(Charsets.UTF_8.name())
        val root = JSONObject(jsonText)

        assertEquals(SimulationReportExporter.REPORT_SCHEMA_VERSION, root.getInt("reportSchemaVersion"))
        assertEquals(SimulationReportExporter.ENVIRONMENT_TAG, root.getString("environment"))
        assertEquals("sim_run_schema_check", root.getString("runId"))
        assertEquals(LocalRuleBasedAcademicExtractor.ENGINE_ID, root.getString("extractorEngineId"))
        assertEquals(2, root.getInt("totalScenarios"))
        assertEquals(2, root.getInt("passedScenarios"))
        assertTrue(root.getBoolean("allPassed"))

        val agg = root.getJSONObject("aggregateMetrics")
        assertTrue(agg.has("truePositives"))
        assertTrue(agg.has("falsePositives"))
        assertTrue(agg.has("falseNegatives"))
        assertTrue(agg.has("precision"))
        assertTrue(agg.has("recall"))
        assertTrue(agg.has("f1Score"))
        assertTrue(agg.has("categoryAccuracy"))
        assertTrue(agg.has("actionabilityAccuracy"))
        assertTrue(agg.has("dueDateAccuracy"))
        assertTrue(agg.has("explicitDueTimeAccuracy"))
        assertTrue(agg.has("missingDueTimeAccuracy"))
        assertTrue(agg.has("reviewStateAccuracy"))

        val scenarios = root.getJSONArray("scenarios")
        assertEquals(2, scenarios.length())
        val s5 = scenarios.getJSONObject(1)
        assertEquals("s5_followups_dedup_edits", s5.getString("scenarioId"))
        assertEquals(6, s5.getJSONArray("inputMessages").length())
        assertTrue(s5.getJSONArray("expectedItems").length() == 2)
        val s5Actuals = s5.getJSONArray("actualItems")
        assertEquals(2, s5Actuals.length())
        // Verify source traceability & follow-up relations are serialized
        val assign4Actual = (0 until s5Actuals.length())
            .map { s5Actuals.getJSONObject(it) }
            .first { it.getString("title").contains("Assignment 4") }
        assertTrue(assign4Actual.getJSONArray("linkedSources").length() >= 3)

        // Ensure no production device metadata or real package ID leaked into report
        assertFalse(jsonText.contains("LE2117"))
        assertFalse(jsonText.contains("OnePlus"))
        assertFalse(jsonText.contains("com.aistudio.noticecapture"))
    }

    @Test
    fun repeatedRunsAreDeterministicAndPreserveProductionIsolation() = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication
        app.repository.clearCapturedWhatsAppData()
        app.repository.clearAllAcademicData()
        app.repository.clearDiscoveredGroups()
        app.checklistStorage.clearAll()

        app.checklistStorage.saveState(2, TestResultState.PASSED)
        app.repository.ensureGroupSelectedForMonitoring("PROD_ISOLATION_GROUP_B")
        app.repository.recordPostedNotification(
            SimulationDatasets.groupMessage(
                notificationId = 9901,
                groupName = "PROD_ISOLATION_GROUP_B",
                sender = "Prod Lecturer",
                text = "Production Quiz 1 tomorrow at 10:00 AM",
                postTime = SimulationDatasets.DEFAULT_ANCHOR_MS
            )
        )
        val prodCapturedBefore = app.database.capturedNotificationDao().getUniqueCount()
        val prodAcademicBefore = app.database.academicItemDao().observeAll().first()
        val prodDryRunBefore = app.whitelistDryRunStorage.snapshot().totalEvaluated

        val fixedRunId = "determinism_check_01"
        val fixedTs = SimulationDatasets.DEFAULT_ANCHOR_MS

        val suite1 = runner.runSuite(runId = fixedRunId, generatedAtEpochMs = fixedTs)
        val suite2 = runner.runSuite(runId = fixedRunId, generatedAtEpochMs = fixedTs)

        assertEquals(suite1.aggregateMetrics, suite2.aggregateMetrics)
        assertEquals(suite1.passedScenarios, suite2.passedScenarios)
        assertEquals(
            suite1.scenarioReports.map { it.scenarioId to it.metrics },
            suite2.scenarioReports.map { it.scenarioId to it.metrics }
        )

        // Production DB & SharedPreferences must remain completely untouched
        assertEquals(prodCapturedBefore, app.database.capturedNotificationDao().getUniqueCount())
        assertEquals(prodAcademicBefore, app.database.academicItemDao().observeAll().first())
        assertEquals(prodDryRunBefore, app.whitelistDryRunStorage.snapshot().totalEvaluated)
        assertEquals(TestResultState.PASSED, app.checklistStorage.loadStates(listOf(2))[2])
    }

    @Test
    fun ambiguousGreedyMatchingAndSeparatedAccuracies() {
        val scenario = SimulationScenario(
            id = "greedy_and_separated",
            title = "Greedy & Separated",
            description = "Tests separated category/actionability and explicit/missing time accuracies plus ambiguous overlapping titles",
            anchorTimestampMs = SimulationDatasets.DEFAULT_ANCHOR_MS,
            selectedGroups = listOf("CS-101"),
            steps = emptyList(),
            expectedItems = listOf(
                // Both expectations share the broad substring "Assignment" and must be disambiguated by structured date/time fields
                ExpectedAcademicItemAssertion(
                    id = "g1_explicit_time",
                    titleContains = "Assignment",
                    expectedType = AcademicItemType.ASSIGNMENT,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-12-18",
                    expectedDueTimeLocal = "23:59",
                    expectedDueDateKind = DueDateKind.DATE_AND_TIME
                ),
                ExpectedAcademicItemAssertion(
                    id = "g2_missing_time",
                    titleContains = "Assignment",
                    expectedType = AcademicItemType.QUIZ,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-12-20",
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.DATE_ONLY
                )
            )
        )

        // Actual 1 matches g1 cleanly; Actual 2 matches g2 by date but has wrong category (ASSIGNMENT vs QUIZ) while keeping actionability=true, and fabricates time "10:00"
        val actuals = listOf(
            fakeSnapshot(
                id = 100L,
                title = "Assignment B",
                type = AcademicItemType.ASSIGNMENT,
                actionable = true,
                dueDateLocal = "2026-12-20",
                dueTimeLocal = "10:00",
                dueDateKind = DueDateKind.DATE_AND_TIME
            ),
            fakeSnapshot(
                id = 101L,
                title = "Assignment A",
                type = AcademicItemType.ASSIGNMENT,
                actionable = true,
                dueDateLocal = "2026-12-18",
                dueTimeLocal = "23:59",
                dueDateKind = DueDateKind.DATE_AND_TIME
            )
        )

        val out = SimulationValidationEvaluator.evaluate(scenario, actuals, 2, 2)
        // Greedy structured scoring matches g1 -> id 101 (score +4+2+2+1+1=10) and g2 -> id 100
        val g1Cmp = out.itemComparisons.first { it.expectedId == "g1_explicit_time" }
        val g2Cmp = out.itemComparisons.first { it.expectedId == "g2_missing_time" }
        assertEquals(101L, g1Cmp.actualItemId)
        assertEquals(100L, g2Cmp.actualItemId)

        // Category accuracy = 1/2 (0.5) while actionability accuracy = 2/2 (1.0)
        assertEquals(1, out.metrics.categoryAccuracy.matched)
        assertEquals(2, out.metrics.categoryAccuracy.total)
        assertEquals(2, out.metrics.actionabilityAccuracy.matched)
        assertEquals(2, out.metrics.actionabilityAccuracy.total)

        // Explicit due-time accuracy = 1/1 (1.0) while missing due-time accuracy = 0/1 (0.0 due to fabricated "10:00")
        assertEquals(1, out.metrics.explicitDueTimeAccuracy.matched)
        assertEquals(1, out.metrics.explicitDueTimeAccuracy.total)
        assertEquals(0, out.metrics.missingDueTimeAccuracy.matched)
        assertEquals(1, out.metrics.missingDueTimeAccuracy.total)
    }

    private fun fakeSnapshot(
        id: Long,
        title: String,
        type: AcademicItemType,
        actionable: Boolean,
        dueDateLocal: String? = null,
        dueTimeLocal: String? = null,
        dueDateKind: DueDateKind = DueDateKind.NONE,
        needsReview: Boolean = false,
        reviewReason: AcademicReviewReason? = null
    ): ActualExtractedItemSnapshot {
        val now = SimulationDatasets.DEFAULT_ANCHOR_MS
        val entity = AcademicItemEntity(
            id = id,
            dedupKey = "fake_$id",
            originType = AcademicItemOrigin.WHATSAPP_EXTRACTED.name,
            primarySourceRecordId = id,
            itemType = type.name,
            isActionableTask = actionable,
            title = title,
            courseOrGroupName = "CS-101",
            groupNormalizedName = "cs-101",
            dueDateLocal = dueDateLocal,
            dueTimeLocal = dueTimeLocal,
            dueDateKind = dueDateKind.name,
            status = AcademicItemStatus.ACTIVE.name,
            needsReview = needsReview,
            reviewReason = reviewReason?.name,
            createdAt = now,
            updatedAt = now
        )
        val source = AcademicLinkedSourceRow(
            linkId = id,
            academicItemId = id,
            sourceRecordId = id,
            relationType = SourceRelationType.ORIGIN.name,
            extractedSnippet = null,
            linkedAt = now,
            notificationId = id,
            notificationFingerprint = "fp_$id",
            groupName = "CS-101",
            groupNormalizedName = "cs-101",
            senderName = "Prof. Test",
            messageText = title,
            messageTimestamp = now,
            isTruncatedSource = false
        )
        return ActualExtractedItemSnapshot(item = entity, linkedSources = listOf(source))
    }
}
