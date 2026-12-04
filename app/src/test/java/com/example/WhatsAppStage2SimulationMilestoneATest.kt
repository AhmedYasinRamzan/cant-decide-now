package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AcademicItemType
import com.example.data.model.TestResultState
import com.example.simulation.SimulationConversationGenerator
import com.example.simulation.SimulationDatasets
import com.example.simulation.SimulationSandboxEnvironment
import com.example.simulation.SimulationSandboxFactory
import com.example.simulation.SimulationScenario
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppStage2SimulationMilestoneATest {

    private lateinit var context: Context
    private lateinit var sandbox: SimulationSandboxEnvironment

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        sandbox = SimulationSandboxFactory.create(
            context = context,
            defaultTimezoneId = SimulationDatasets.DEFAULT_TIMEZONE_ID,
            allowMainThreadQueries = true
        )
    }

    @After
    fun tearDown() {
        runBlocking { sandbox.resetSandbox() }
        sandbox.close()
        context.deleteDatabase(SimulationSandboxFactory.SANDBOX_DB_NAME)
    }

    @Test
    fun sandboxIsolatesProductionDbAndPrefs() = runBlocking {
        val app = context.applicationContext as NoticeCaptureApplication

        assertEquals(SimulationSandboxFactory.SANDBOX_DB_NAME, sandbox.databaseName)
        assertNotSame(app.database, sandbox.database)
        assertNotSame(app.repository, sandbox.repository)

        // Seed production data (real app DB + SharedPreferences)
        app.repository.clearCapturedWhatsAppData()
        app.repository.clearAllAcademicData()
        app.repository.clearDiscoveredGroups()
        app.checklistStorage.clearAll()

        app.checklistStorage.saveState(1, TestResultState.PASSED)
        app.repository.ensureGroupSelectedForMonitoring("PROD_ONLY_UNIVERSITY_GROUP")
        app.repository.recordPostedNotification(
            SimulationDatasets.groupMessage(
                notificationId = 8801,
                groupName = "PROD_ONLY_UNIVERSITY_GROUP",
                sender = "Prod Prof",
                text = "Production Assignment 1 due 15 Dec",
                postTime = SimulationDatasets.DEFAULT_ANCHOR_MS
            )
        )
        val prodManualId = app.repository.createManualAcademicItem(
            title = "Production Manual FYP Task",
            itemType = AcademicItemType.PROJECT,
            courseOrGroupName = "FYP"
        )
        assertTrue(prodManualId > 0L)

        // Snapshot production state before running sandbox
        val prodCapturedBefore = app.database.capturedNotificationDao().getUniqueCount()
        val prodGroupsBefore = app.database.discoveredGroupDao().observeAll().first()
        val prodAcademicBefore = app.database.academicItemDao().observeAll().first()
        val prodSourcesBefore = app.database.academicSourceRecordDao().getCount()
        val prodDryRunBefore = app.whitelistDryRunStorage.snapshot().totalEvaluated
        val prodChecklistBefore = app.checklistStorage.loadStates(listOf(1))[1]

        assertEquals(1, prodCapturedBefore)
        assertEquals(1, prodGroupsBefore.size)
        assertEquals(2, prodAcademicBefore.size)
        assertEquals(1, prodSourcesBefore)
        assertTrue(prodDryRunBefore > 0)
        assertEquals(TestResultState.PASSED, prodChecklistBefore)

        // Execute scenarios and reset inside the isolated sandbox
        sandbox.executeScenario(SimulationDatasets.scenario1AllNineCategories())
        assertEquals(10, sandbox.database.academicItemDao().getCount())
        sandbox.executeScenario(SimulationDatasets.scenario5FollowUpsDedupAndEditProtection())
        sandbox.resetSandbox()
        assertEquals(0, sandbox.database.academicItemDao().getCount())
        assertEquals(0, sandbox.database.capturedNotificationDao().getUniqueCount())
        assertEquals(0, sandbox.database.discoveredGroupDao().getTotalCount())

        // Verify production DB & SharedPreferences are 100% unchanged
        assertEquals(prodCapturedBefore, app.database.capturedNotificationDao().getUniqueCount())
        assertEquals(prodGroupsBefore, app.database.discoveredGroupDao().observeAll().first())
        assertEquals(prodAcademicBefore, app.database.academicItemDao().observeAll().first())
        assertEquals(prodSourcesBefore, app.database.academicSourceRecordDao().getCount())
        assertEquals(prodDryRunBefore, app.whitelistDryRunStorage.snapshot().totalEvaluated)
        assertEquals(prodChecklistBefore, app.checklistStorage.loadStates(listOf(1))[1])
    }

    @Test
    fun scenario1AllNineCategories() = runBlocking {
        runAndVerifyScenario(SimulationDatasets.scenario1AllNineCategories())
    }

    @Test
    fun scenario2PrecisionNoiseMixedLang() = runBlocking {
        runAndVerifyScenario(SimulationDatasets.scenario2PrecisionNoiseAndMixedLanguage())
    }

    @Test
    fun scenario3DatesAmbiguousTruncated() = runBlocking {
        runAndVerifyScenario(SimulationDatasets.scenario3DatesTimesAmbiguousAndTruncated())
    }

    @Test
    fun scenario4MultiItemBundlesOrphans() = runBlocking {
        runAndVerifyScenario(SimulationDatasets.scenario4MultiItemBundlesAndOrphanCleanup())
    }

    @Test
    fun scenario5FollowUpsDedupEditProtection() = runBlocking {
        runAndVerifyScenario(SimulationDatasets.scenario5FollowUpsDedupAndEditProtection())
    }

    @Test
    fun scenario6GroupGatingMutedDmCalls() = runBlocking {
        runAndVerifyScenario(SimulationDatasets.scenario6GroupGatingMutedDmAndCalls())
    }

    @Test
    fun seededGeneratorIsDeterministic() = runBlocking {
        val runA = SimulationConversationGenerator.generate(seed = 42L)
        val runB = SimulationConversationGenerator.generate(seed = 42L)
        val runOther = SimulationConversationGenerator.generate(seed = 99L)

        assertEquals(runA.title, runB.title)
        assertEquals(runA.steps.size, runB.steps.size)
        assertEquals(runA.expectedItems, runB.expectedItems)
        assertFalse(runA.id == runOther.id)

        runAndVerifyScenario(runA)
    }

    private suspend fun runAndVerifyScenario(scenario: SimulationScenario) {
        sandbox.executeScenario(scenario)

        val actualItems = sandbox.database.academicItemDao().observeAll().first()

        scenario.expectedTotalAcademicItems?.let { expectedCount ->
            assertEquals(
                "[${scenario.id}] Unexpected total academic_items count (actual titles: ${actualItems.map { it.title }})",
                expectedCount,
                actualItems.size
            )
        }

        scenario.expectedMaxAcademicSourceRecords?.let { maxSources ->
            val actualSources = sandbox.database.academicSourceRecordDao().getCount()
            assertTrue(
                "[${scenario.id}] Expected <= $maxSources source records, got $actualSources",
                actualSources <= maxSources
            )
        }

        scenario.expectedCapturedNotificationsAfterRun?.let { expectedCaptured ->
            assertEquals(
                "[${scenario.id}] Unexpected captured_notifications count",
                expectedCaptured,
                sandbox.database.capturedNotificationDao().getUniqueCount()
            )
        }

        for (forbidden in scenario.forbiddenTitleSubstrings) {
            assertFalse(
                "[${scenario.id}] Forbidden noise/item leaked into academic_items: '$forbidden'",
                actualItems.any { it.title.contains(forbidden, ignoreCase = true) }
            )
        }

        for (expected in scenario.expectedItems) {
            val matched = actualItems.firstOrNull {
                it.title.contains(expected.titleContains, ignoreCase = true)
            }
            assertNotNull(
                "[${scenario.id}] Missing expected item '${expected.id}' matching '${expected.titleContains}'. Actual: ${actualItems.map { it.title }}",
                matched
            )
            val item = matched!!
            assertEquals("[${scenario.id}:${expected.id}] itemType", expected.expectedType.name, item.itemType)
            assertEquals("[${scenario.id}:${expected.id}] isActionableTask", expected.expectedActionable, item.isActionableTask)
            assertEquals("[${scenario.id}:${expected.id}] status", expected.expectedStatus.name, item.status)

            if (expected.checkDueDate) {
                assertEquals("[${scenario.id}:${expected.id}] dueDateLocal", expected.expectedDueDateLocal, item.dueDateLocal)
                assertEquals("[${scenario.id}:${expected.id}] dueTimeLocal", expected.expectedDueTimeLocal, item.dueTimeLocal)
                expected.expectedDueDateKind?.let { kind ->
                    assertEquals("[${scenario.id}:${expected.id}] dueDateKind", kind.name, item.dueDateKind)
                }
            }

            expected.expectedNeedsReview?.let { review ->
                assertEquals("[${scenario.id}:${expected.id}] needsReview", review, item.needsReview)
            }
            expected.expectedReviewReason?.let { reason ->
                assertEquals("[${scenario.id}:${expected.id}] reviewReason", reason.name, item.reviewReason)
            }

            val sources = sandbox.database.academicItemSourceDao().getSourcesForItem(item.id)
            assertTrue(
                "[${scenario.id}:${expected.id}] Expected at least ${expected.expectedMinSourceCount} linked sources, got ${sources.size}",
                sources.size >= expected.expectedMinSourceCount
            )
            if (expected.expectedSourceRelations.isNotEmpty()) {
                val actualRelations = sources.map { it.relationType }.toSet()
                for (rel in expected.expectedSourceRelations) {
                    assertTrue(
                        "[${scenario.id}:${expected.id}] Missing relation ${rel.name} in $actualRelations",
                        rel.name in actualRelations
                    )
                }
            }
        }
    }
}
