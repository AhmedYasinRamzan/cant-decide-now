package com.example

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AcademicItemEntity
import com.example.data.local.AcademicLinkedSourceRow
import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicPriority
import com.example.data.model.DueDateKind
import com.example.simulation.ExportDateExpectation
import com.example.simulation.ExportLabelState
import com.example.simulation.LabeledExportMessage
import com.example.simulation.SimulationRunner
import com.example.simulation.SimulationSandboxFactory
import com.example.simulation.WhatsAppExportParser
import com.example.simulation.WhatsAppTranscriptAnonymizer
import com.example.ui.components.FloatingLiquidNavBar
import com.example.ui.components.LiquidAmbientBackdrop
import com.example.ui.components.LiquidNavItem
import com.example.ui.screens.AcademicItemDetailScreen
import com.example.ui.screens.SimulationLabScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.NoticeCaptureTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhatsAppStage3V1AndImportTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun exportParserHandlesAndroidIosMultilineAndSystem() {
        val raw = """
            04/12/2026, 09:00 - Messages and calls are end-to-end encrypted.
            04/12/2026, 09:15 - Dr. Sara Khan: Assignment 2 is due 20 Dec at 11:59 PM.
            Submit PDF on LMS.
            [04/12/2026, 2:30:10 PM] Ali Raza: Thanks ma'am!
            04/12/2026, 15:00 - Ali Raza left
        """.trimIndent()

        val parsed = WhatsAppExportParser.parse(raw)
        assertEquals(2, parsed.size)
        assertEquals("Dr. Sara Khan", parsed[0].rawSender)
        assertTrue(parsed[0].messageText.contains("Submit PDF on LMS."))
        assertEquals("Ali Raza", parsed[1].rawSender)
        assertTrue((parsed[1].timestampMs ?: 0L) > (parsed[0].timestampMs ?: 0L))
    }

    @Test
    fun anonymizerRedactsPiiAndReplaysThroughRunner() = runBlocking {
        val raw = """
            04/12/2026, 10:00 - Dr. Ahmed: Assignment 3 is due 18 Dec at 5:00 PM. Contact +92 300 1234567 or prof@uni.edu.pk (923001234567@s.whatsapp.net).
            04/12/2026, 10:05 - Bilal: ok noted thanks
        """.trimIndent()

        val parsed = WhatsAppExportParser.parse(raw)
        val anonymized = WhatsAppTranscriptAnonymizer.anonymize(parsed)
        assertEquals(2, anonymized.size)
        assertEquals("Sender_01", anonymized[0].anonymizedSender)
        assertEquals("Sender_02", anonymized[1].anonymizedSender)
        assertFalse(anonymized[0].anonymizedText.contains("1234567"))
        assertFalse(anonymized[0].anonymizedText.contains("prof@uni.edu.pk"))
        assertFalse(anonymized[0].anonymizedText.contains("s.whatsapp.net"))
        assertTrue(anonymized[0].anonymizedText.contains("[REDACTED_PHONE]"))
        assertTrue(anonymized[0].anonymizedText.contains("[REDACTED_EMAIL]"))
        assertTrue(anonymized[0].anonymizedText.contains("[REDACTED_JID]"))

        val labeled = listOf(
            LabeledExportMessage(
                message = anonymized[0],
                labelState = ExportLabelState.ACADEMIC,
                expectedType = AcademicItemType.ASSIGNMENT,
                dueDateExpectation = ExportDateExpectation.EXPECT_VALUE,
                expectedDueDateLocal = "2026-12-18",
                dueTimeExpectation = ExportDateExpectation.EXPECT_VALUE,
                expectedDueTimeLocal = "17:00"
            ),
            LabeledExportMessage(
                message = anonymized[1],
                labelState = ExportLabelState.NOISE
            )
        )

        val scenario = WhatsAppTranscriptAnonymizer.buildScenarioFromLabeledTranscript(
            datasetName = "CS-301 Export",
            labeledMessages = labeled
        )

        val sandbox = SimulationSandboxFactory.create(
            context = ApplicationProvider.getApplicationContext(),
            allowMainThreadQueries = true
        )
        try {
            val runner = SimulationRunner(sandbox)
            val report = runner.runScenario(scenario)
            assertEquals(1, report.actualItems.size)
            assertEquals(AcademicItemType.ASSIGNMENT.name, report.actualItems.first().item.itemType)
            assertEquals("2026-12-18", report.actualItems.first().item.dueDateLocal)
            assertEquals("17:00", report.actualItems.first().item.dueTimeLocal)
            assertTrue("Imported labeled scenario should pass evaluator", report.passed)
        } finally {
            sandbox.close()
        }
    }

    @Test
    fun tasksScreenOrganizesTabsAndManualCreation() {
        val tomorrow = LocalDate.now().plusDays(1).toString()
        val yesterday = LocalDate.now().minusDays(1).toString()

        val items = listOf(
            sampleAcademicItem(id = 1L, title = "Upcoming Lab 4", dueDateLocal = tomorrow, status = AcademicItemStatus.ACTIVE),
            sampleAcademicItem(id = 2L, title = "Overdue Essay", dueDateLocal = yesterday, status = AcademicItemStatus.ACTIVE),
            sampleAcademicItem(id = 3L, title = "Ambiguous Quiz", dueDateLocal = tomorrow, needsReview = true),
            sampleAcademicItem(id = 4L, title = "Done Homework", dueDateLocal = yesterday, status = AcademicItemStatus.COMPLETED),
            sampleAcademicItem(
                id = 5L,
                title = "Slides Uploaded",
                itemType = AcademicItemType.RESOURCE,
                isActionable = false,
                dueDateLocal = null
            )
        )

        var toggledId: Long? = null
        var createdTitle: String? = null

        composeRule.setContent {
            NoticeCaptureTheme {
                TasksScreen(
                    academicItems = items,
                    onToggleCompleted = { toggledId = it },
                    onOpenAcademicItem = {},
                    onCreateManualTask = { title, _, _, _, _, _, _ -> createdTitle = title }
                )
            }
        }

        // Upcoming tab default
        composeRule.onNodeWithText("Upcoming Lab 4").assertIsDisplayed()
        composeRule.onNodeWithTag("academic_toggle_1").performClick()
        assertEquals(1L, toggledId)

        // Overdue tab
        composeRule.onNodeWithTag("tasks_tab_overdue").performClick()
        composeRule.onNodeWithText("Overdue Essay").assertIsDisplayed()

        // Review tab
        composeRule.onNodeWithTag("tasks_tab_review").performClick()
        composeRule.onNodeWithText("Ambiguous Quiz").assertIsDisplayed()

        // Completed tab
        composeRule.onNodeWithTag("tasks_tab_completed").performClick()
        composeRule.onNodeWithText("Done Homework").assertIsDisplayed()

        // Info tab
        composeRule.onNodeWithTag("tasks_tab_info").performClick()
        composeRule.onNodeWithText("Slides Uploaded").assertIsDisplayed()

        // Manual Add Task dialog
        composeRule.onNodeWithTag("tasks_add_manual_button").performClick()
        composeRule.onNodeWithTag("manual_task_title_input").performTextInput("Prepare Final Demo")
        composeRule.onNodeWithTag("manual_task_save_button").performClick()
        assertEquals("Prepare Final Demo", createdTitle)
    }

    @Test
    fun detailScreenShowsSourcesAndReviewConfirm() {
        val item = sampleAcademicItem(
            id = 42L,
            title = "OS Assignment 3",
            dueDateLocal = "2026-12-20",
            dueTimeLocal = "23:59",
            needsReview = true
        )
        val source = AcademicLinkedSourceRow(
            linkId = 10L,
            academicItemId = 42L,
            sourceRecordId = 100L,
            relationType = "ORIGIN",
            extractedSnippet = "Assignment 3 due 20 Dec 11:59 PM",
            linkedAt = 1_700_000_000_000L,
            notificationId = 9L,
            notificationFingerprint = "fp_1",
            groupName = "CS-301 Operating Systems",
            groupNormalizedName = "cs-301 operating systems",
            senderName = "Dr. Sara",
            messageText = "Assignment 3 is due 20 Dec at 11:59 PM.",
            messageTimestamp = 1_700_000_000_000L,
            isTruncatedSource = false
        )

        var reviewedId: Long? = null
        var completedId: Long? = null

        composeRule.setContent {
            NoticeCaptureTheme {
                AcademicItemDetailScreen(
                    item = item,
                    sources = listOf(source),
                    onBack = {},
                    onToggleCompleted = { completedId = it },
                    onMarkReviewed = { reviewedId = it },
                    onUpdateManual = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onDelete = {}
                )
            }
        }

        composeRule.onNodeWithText("OS Assignment 3").assertIsDisplayed()
        composeRule.onNodeWithTag("academic_detail_review_banner").assertIsDisplayed()

        composeRule.onNodeWithTag("academic_detail_confirm_review").performClick()
        assertEquals(42L, reviewedId)

        composeRule.onNodeWithTag("academic_detail_toggle_complete").performClick()
        assertEquals(42L, completedId)

        composeRule.onNodeWithTag("academic_detail_list")
            .performScrollToNode(hasTestTag("academic_source_10"))
        composeRule.onNodeWithText("Assignment 3 is due 20 Dec at 11:59 PM.").assertIsDisplayed()
    }

    @Test
    fun simulationLabScreenRendersBannerAndControls() {
        val sandbox = SimulationSandboxFactory.create(
            context = ApplicationProvider.getApplicationContext(),
            allowMainThreadQueries = true
        )
        try {
            composeRule.setContent {
                NoticeCaptureTheme {
                    SimulationLabScreen(
                        onBack = {},
                        sandboxOverride = sandbox
                    )
                }
            }

            composeRule.onNodeWithTag("sim_sandbox_banner").assertIsDisplayed()
            composeRule.onNodeWithTag("sim_run_all_button").assertIsDisplayed()
            composeRule.onNodeWithTag("sim_import_txt_button").assertIsDisplayed()
            composeRule.onNodeWithTag("sim_export_json_button").assertIsDisplayed()
            composeRule.onNodeWithTag("sim_reset_button").assertIsDisplayed()
        } finally {
            sandbox.close()
        }
    }

    @Test
    fun floatingLiquidNavBarAndBackdropRenderAndSwitchTabs() {
        var selected = "home"
        val items = listOf(
            LiquidNavItem("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home_item"),
            LiquidNavItem("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings_item")
        )
        composeRule.setContent {
            NoticeCaptureTheme {
                LiquidAmbientBackdrop(animateOrbs = false) {
                    FloatingLiquidNavBar(
                        items = items,
                        selectedRoute = selected,
                        onSelect = { selected = it }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("liquid_ambient_backdrop").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_liquid_nav_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings_item").performClick()
        assertEquals("settings", selected)
    }

    private fun sampleAcademicItem(
        id: Long,
        title: String,
        itemType: AcademicItemType = AcademicItemType.ASSIGNMENT,
        isActionable: Boolean = itemType.isActionableByDefault,
        dueDateLocal: String? = "2026-12-20",
        dueTimeLocal: String? = null,
        status: AcademicItemStatus = AcademicItemStatus.ACTIVE,
        needsReview: Boolean = false
    ): AcademicItemEntity = AcademicItemEntity(
        id = id,
        dedupKey = "test_key_$id",
        originType = AcademicItemOrigin.WHATSAPP_EXTRACTED.name,
        itemType = itemType.name,
        isActionableTask = isActionable,
        title = title,
        details = "Test details for $title",
        courseOrGroupName = "CS-301",
        groupNormalizedName = "cs-301",
        dueDateLocal = dueDateLocal,
        dueTimeLocal = dueTimeLocal,
        dueDateKind = when {
            dueDateLocal != null && dueTimeLocal != null -> DueDateKind.DATE_AND_TIME.name
            dueDateLocal != null -> DueDateKind.DATE_ONLY.name
            else -> DueDateKind.NONE.name
        },
        priority = AcademicPriority.MEDIUM.name,
        status = status.name,
        needsReview = needsReview,
        reviewReason = if (needsReview) "AMBIGUOUS_WEEKDAY" else null,
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_000_000L
    )
}
