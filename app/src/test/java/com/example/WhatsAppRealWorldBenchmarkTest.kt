package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AcademicItemType
import com.example.data.model.DueDateKind
import com.example.simulation.ExpectedAcademicItemAssertion
import com.example.simulation.LabeledExportMessage
import com.example.simulation.SimulationDatasets
import com.example.simulation.SimulationRunner
import com.example.simulation.SimulationSandboxFactory
import com.example.simulation.SimulationScenario
import com.example.simulation.SimulationStep
import com.example.simulation.WhatsAppExportParser
import com.example.simulation.WhatsAppTranscriptAnonymizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Real-world university WhatsApp benchmark derived from anonymized, representative messages
 * across 8 actual CS-6 semester exports (and historical multi-semester groups).
 *
 * All personal names, phone numbers, emails, and JIDs are anonymized.
 * Executes strictly through the real production extraction & task processing pipeline
 * inside the isolated SimulationSandboxEnvironment.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhatsAppRealWorldBenchmarkTest {

    private val tz = ZoneId.of("Asia/Karachi")

    private fun ts(year: Int, month: Int, day: Int, hour: Int, min: Int): Long =
        LocalDateTime.of(year, month, day, hour, min).atZone(tz).toInstant().toEpochMilli()

    @Test
    fun realWorldUniversityDatasetBaselineAndRegression() = runBlocking {
        val sandbox = SimulationSandboxFactory.create(
            context = ApplicationProvider.getApplicationContext(),
            defaultTimezoneId = "Asia/Karachi",
            allowMainThreadQueries = true
        )
        try {
            val runner = SimulationRunner(sandbox)
            val scenarios = buildRealWorldScenarios()
            val suite = runner.runSuite(scenarios)

            val m = suite.aggregateMetrics
            println(
                "REAL_WORLD_SUITE: passed=${suite.passedScenarios}/${suite.totalScenarios} " +
                    "TP=${m.truePositives} FP=${m.falsePositives} FN=${m.falseNegatives} " +
                    "P=${m.precision} R=${m.recall} F1=${m.f1Score} " +
                    "cat=${m.categoryAccuracy.matched}/${m.categoryAccuracy.total} " +
                    "act=${m.actionabilityAccuracy.matched}/${m.actionabilityAccuracy.total} " +
                    "dueDate=${m.dueDateAccuracy.matched}/${m.dueDateAccuracy.total} " +
                    "expTime=${m.explicitDueTimeAccuracy.matched}/${m.explicitDueTimeAccuracy.total}"
            )
            suite.scenarioReports.forEach { r ->
                println("  SCENARIO [${if (r.passed) "PASS" else "FAIL"}] ${r.scenarioId}: expected=${r.expectedItems.size} actual=${r.actualItems.size}")
                r.actualItems.forEach { a ->
                    println("    ACTUAL: type=${a.item.itemType} act=${a.item.isActionableTask} due=${a.item.dueDateLocal} time=${a.item.dueTimeLocal} rev=${a.item.needsReview} title='${a.item.title.take(70)}'")
                }
                r.mismatches.forEach { mm ->
                    println("    MISMATCH [${mm.kind}]: ${mm.explanation}")
                }
            }

            assertTrue(
                "Real-world benchmark had mismatches (${suite.passedScenarios}/${suite.totalScenarios} passed)",
                suite.allPassed
            )

            // Verify improved multi-line title quality (no bare "*Assignment*" or "Topic:" titles)
            val dateReport = suite.scenarioReports.first { it.scenarioId == "rw_real_dates_and_formats" }
            val titles = dateReport.actualItems.map { it.item.title }
            assertTrue("Expected Assignment title to include NF topic, got $titles", titles.any { it.contains("4th, 5th and 6th NF") })
            assertTrue("Expected ML title to include Assignment 2, got $titles", titles.any { it.contains("Assignment 2") })
            assertTrue("Expected CN Quiz title to include Router topic, got $titles", titles.any { it.contains("Router") })
            assertFalse("No title should retain raw WhatsApp markdown asterisks", titles.any { it.contains("*") })
        } finally {
            sandbox.close()
        }
    }

    @Test
    fun multiSemesterGroupRenameTracksHistoricalPeriodsSafely() = runBlocking {
        val rawExport = """
            09/02/2026, 12:16 pm - CR_01 created group "Theory of Automata".
            19/03/2026, 10:44 pm - Lecturer_Old: Assignment 1 due 25/03/2026.
            24/09/2026, 1:26 pm - CR_01 changed the group name from "Theory of Automata" to "Advanced DBMS (CS 6th)".
            20/10/2026, 3:36 pm - Lecturer_New: *Assignment*
            4th, 5th and 6th NF
            submission: 27 oct (tuesday) <This message was edited>
            20/10/2026, 3:40 pm - Lecturer_New: <Media omitted>
        """.trimIndent()

        val parsed = WhatsAppExportParser.parse(rawExport)
        assertEquals(2, parsed.size)
        assertEquals("Theory of Automata", parsed[0].activeGroupName)
        assertTrue("Message before group rename should be marked historical", parsed[0].isHistoricalPeriod)
        assertEquals("Advanced DBMS (CS 6th)", parsed[1].activeGroupName)
        assertFalse("Message after latest group rename should be current period", parsed[1].isHistoricalPeriod)

        val anonymized = WhatsAppTranscriptAnonymizer.anonymize(parsed)
        val labeled = listOf(
            LabeledExportMessage(message = anonymized[0], expectedType = AcademicItemType.ASSIGNMENT),
            LabeledExportMessage(
                message = anonymized[1],
                expectedType = AcademicItemType.ASSIGNMENT,
                expectedDueDateLocal = "2026-10-27"
            )
        )

        val currentOnlyScenario = WhatsAppTranscriptAnonymizer.buildScenarioFromLabeledTranscript(
            datasetName = "Advanced DBMS (CS 6th)",
            labeledMessages = labeled,
            excludeHistoricalPeriods = true
        )

        val sandbox = SimulationSandboxFactory.create(
            context = ApplicationProvider.getApplicationContext(),
            defaultTimezoneId = "Asia/Karachi",
            allowMainThreadQueries = true
        )
        try {
            val report = SimulationRunner(sandbox).runScenario(currentOnlyScenario)
            assertEquals(1, report.actualItems.size)
            assertEquals("2026-10-27", report.actualItems.first().item.dueDateLocal)
            assertTrue("Current-period replay excluding historical semester should pass", report.passed)
        } finally {
            sandbox.close()
        }
    }

    private fun buildRealWorldScenarios(): List<SimulationScenario> = listOf(
        // 1. Numeric DD/MM/YYYY, DD/MM/YY, 2-digit year month names, ordinals, markdown, edited suffix
        SimulationScenario(
            id = "rw_real_dates_and_formats",
            title = "Real-World Date Formats & WhatsApp Markdown",
            description = "Tests DD/MM/YYYY, DD/MM/YY, '19 sep, 26', '1st October 2026', '*Assignment*', and '<This message was edited>'.",
            anchorTimestampMs = ts(2026, 10, 20, 15, 36),
            timezoneId = "Asia/Karachi",
            selectedGroups = listOf(
                "Advanced DBMS (CS 6th)",
                "Machine Learning (CS-6)",
                "Computer Networks ( CS-6 )",
                "Mobile App development (CS-6)",
                "Technical and business writing (CS-6)"
            ),
            steps = listOf(
                SimulationStep.PostNotification(
                    label = "Markdown bold Assignment + '27 oct (tuesday)' + edited suffix",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6001,
                        groupName = "Advanced DBMS (CS 6th)",
                        sender = "Lecturer_01",
                        text = "*Assignment*\n\n4th, 5th and 6th NF (complete with table example)\nCAP Theorem\n\nsubmission: 27 oct (tuesday) <This message was edited>",
                        postTime = ts(2026, 10, 20, 15, 36)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "ML Assignment 2 with DD/MM/YY date",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6002,
                        groupName = "Machine Learning (CS-6)",
                        sender = "CR_01",
                        text = "Machine learning:\nAssignment 2:\nLogistics regression in detail.\n\nLast date to submit: 22/10/26",
                        postTime = ts(2026, 10, 20, 13, 25)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "CN Quiz with DD/MM/YYYY date",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6003,
                        groupName = "Computer Networks ( CS-6 )",
                        sender = "CR_01",
                        text = "Topic:\nRouter and its components\nIPv4 vs IPv6\nSubnetting, VLSM\n\nQuiz: 30/11/2026",
                        postTime = ts(2026, 11, 24, 10, 52)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "MAD Quiz 1 with '19 sep, 26' two-digit year",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6004,
                        groupName = "Mobile App development (CS-6)",
                        sender = "Lecturer_02",
                        text = "MAD (L) quiz 1 ..due date is 19 sep, 26...submit to CR",
                        postTime = ts(2026, 9, 18, 12, 12)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "TBW assignment with ordinal '1st October 2026'",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6005,
                        groupName = "Technical and business writing (CS-6)",
                        sender = "Lecturer_03",
                        text = "Go through these and submit a concise assignment on *ways/checklists for revising and editing the document*\nSubmission deadline: 1st October 2026",
                        postTime = ts(2026, 9, 24, 17, 23)
                    )
                )
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion(
                    id = "rw_adbms_assign",
                    titleContains = "Assignment",
                    expectedType = AcademicItemType.ASSIGNMENT,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-10-27",
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.DATE_ONLY
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_ml_assign2",
                    titleContains = "Assignment 2",
                    expectedType = AcademicItemType.ASSIGNMENT,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-10-22",
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.DATE_ONLY
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_cn_quiz",
                    titleContains = "Quiz",
                    expectedType = AcademicItemType.QUIZ,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-11-30",
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.DATE_ONLY
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_mad_quiz1",
                    titleContains = "MAD",
                    expectedType = AcademicItemType.QUIZ,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-09-19",
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.DATE_ONLY
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_tbw_assign",
                    titleContains = "assignment",
                    expectedType = AcademicItemType.ASSIGNMENT,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-10-01",
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.DATE_ONLY
                )
            ),
            expectedTotalAcademicItems = 5
        ),

        // 2. Real-world false positives: roll-number submission/attendance rosters, "present ha sir", classroom pings, <Media omitted>
        SimulationScenario(
            id = "rw_false_positive_rosters_and_chatter",
            title = "Real-World False Positives (Rosters, Attendance, Pings)",
            description = "Roll-number submission lists ('Quiz 2: submitted by: 343, 362...'), '375 present ha sir', 'Come to class', and '<Media omitted>' must NOT create tasks.",
            anchorTimestampMs = ts(2026, 10, 5, 14, 19),
            timezoneId = "Asia/Karachi",
            selectedGroups = listOf("Analysis of Algorithm (CS-6)", "Computer Networks ( CS-6 )"),
            steps = listOf(
                SimulationStep.PostNotification(
                    label = "Quiz 2 submission roll-number roster",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6101,
                        groupName = "Analysis of Algorithm (CS-6)",
                        sender = "CR_01",
                        text = "Quiz 2: submitted by:\n343, 362, 363, 384, 355, 397, 383, 385, 366, 371, 387",
                        postTime = ts(2026, 10, 5, 14, 19)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Assignment 2 roll-number roster",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6102,
                        groupName = "Analysis of Algorithm (CS-6)",
                        sender = "CR_01",
                        text = "AOA Assignment 2:\n343, 362, 363, 384, 355, 397, 383, 385, 370",
                        postTime = ts(2026, 10, 15, 9, 46)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Student attendance reply '375 present ha sir'",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6103,
                        groupName = "Computer Networks ( CS-6 )",
                        sender = "Student_01",
                        text = "375 present ha sir",
                        postTime = ts(2026, 4, 23, 12, 47)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Attendance check 'Are u people present?'",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6104,
                        groupName = "Computer Networks ( CS-6 )",
                        sender = "Lecturer_03",
                        text = "Are u people present?",
                        postTime = ts(2026, 11, 19, 14, 0)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Ephemeral classroom ping 'Come to the class Hurry UP'",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6105,
                        groupName = "Computer Networks ( CS-6 )",
                        sender = "Lecturer_04",
                        text = "AoA,\nCome to the class Hurry UP...",
                        postTime = ts(2026, 10, 20, 9, 53)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "WhatsApp export media placeholder",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6106,
                        groupName = "Computer Networks ( CS-6 )",
                        sender = "CR_01",
                        text = "<Media omitted>",
                        postTime = ts(2026, 10, 20, 10, 0)
                    )
                )
            ),
            expectedItems = emptyList(),
            expectedTotalAcademicItems = 0,
            forbiddenTitleSubstrings = listOf("343", "375", "Hurry", "Media omitted")
        ),

        // 3. Actionable vs Informational: syllabus, observation, class off (Roman Urdu), Google Meet link, project proposal
        SimulationScenario(
            id = "rw_actionable_vs_info_and_roman_urdu",
            title = "Real-World Actionable vs Info, Cancellations & Resources",
            description = "Distinguishes syllabus/observations/links/class-off from real actionable tasks (literature review, project proposal, quiz at 9.25).",
            anchorTimestampMs = ts(2026, 10, 15, 15, 10),
            timezoneId = "Asia/Karachi",
            selectedGroups = listOf(
                "Technical and business writing (CS-6)",
                "NUML CS 6th (Official)",
                "Analysis of Algorithm (CS-6)",
                "Advanced DBMS (CS 6th)"
            ),
            steps = listOf(
                SimulationStep.PostNotification(
                    label = "Literature review task without keyword 'assignment'",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6201,
                        groupName = "Technical and business writing (CS-6)",
                        sender = "Lecturer_03",
                        text = "Go through the article and write a paragraph literature review of this.\nSubmission date: 19th october 2026",
                        postTime = ts(2026, 10, 15, 15, 10)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Roman Urdu class cancellation",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6202,
                        groupName = "Technical and business writing (CS-6)",
                        sender = "CR_01",
                        text = "Ok tm logon ki class would b off thn",
                        postTime = ts(2026, 10, 16, 10, 41)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Project proposal deadline with attachment prefix",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6203,
                        groupName = "NUML CS 6th (Official)",
                        sender = "Coordinator_01",
                        text = "IMG-20261124-WA0008.jpg (file attached)\nFailure to submit a proj proposal by tomorrow will result in serious disciplinary action.",
                        postTime = ts(2026, 11, 24, 21, 8)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Midterm syllabus notice (informational, not actionable task)",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6204,
                        groupName = "Analysis of Algorithm (CS-6)",
                        sender = "Lecturer_01",
                        text = "midterm syllabus: Week 1 - 8",
                        postTime = ts(2026, 10, 25, 11, 23)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Google Meet class link",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6205,
                        groupName = "Advanced DBMS (CS 6th)",
                        sender = "Lecturer_05",
                        text = "https://meet.google.com/hmb-natv-zer\nclass link",
                        postTime = ts(2026, 9, 25, 12, 36)
                    )
                ),
                SimulationStep.PostNotification(
                    label = "Quiz with dot time '9.25 sharp'",
                    payload = SimulationDatasets.groupMessage(
                        notificationId = 6206,
                        groupName = "NUML CS 6th (Official)",
                        sender = "Lecturer_06",
                        text = "quiz will start at 9.25 sharp",
                        postTime = ts(2026, 11, 24, 9, 14)
                    )
                )
            ),
            expectedItems = listOf(
                ExpectedAcademicItemAssertion(
                    id = "rw_lit_review",
                    titleContains = "literature review",
                    expectedType = AcademicItemType.ASSIGNMENT,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-10-19",
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.DATE_ONLY
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_class_off",
                    titleContains = "class",
                    expectedType = AcademicItemType.CANCELLATION,
                    expectedActionable = false
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_proj_proposal",
                    titleContains = "proj proposal",
                    expectedType = AcademicItemType.PROJECT,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-11-25",
                    expectedDueTimeLocal = null,
                    expectedDueDateKind = DueDateKind.DATE_ONLY
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_midterm_syllabus",
                    titleContains = "midterm syllabus",
                    expectedType = AcademicItemType.ANNOUNCEMENT,
                    expectedActionable = false
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_meet_link",
                    titleContains = "meet.google.com",
                    expectedType = AcademicItemType.RESOURCE,
                    expectedActionable = false
                ),
                ExpectedAcademicItemAssertion(
                    id = "rw_quiz_925",
                    titleContains = "quiz",
                    expectedType = AcademicItemType.QUIZ,
                    expectedActionable = true,
                    checkDueDate = true,
                    expectedDueDateLocal = "2026-11-24",
                    expectedDueTimeLocal = "09:25",
                    expectedDueDateKind = DueDateKind.DATE_AND_TIME
                )
            ),
            expectedTotalAcademicItems = 6
        )
    )
}
