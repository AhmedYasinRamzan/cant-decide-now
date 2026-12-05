package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AcademicItemType
import com.example.simulation.ExportDateExpectation
import com.example.simulation.ExportLabelState
import com.example.simulation.ExportPeriodClassification
import com.example.simulation.LabeledExportMessage
import com.example.simulation.ScenarioRunReport
import com.example.simulation.SimulationConversationGenerator
import com.example.simulation.SimulationDatasets
import com.example.simulation.SimulationReportExporter
import com.example.simulation.SimulationRunner
import com.example.simulation.SimulationSandboxEnvironment
import com.example.simulation.SimulationSandboxFactory
import com.example.simulation.SimulationSuiteReport
import com.example.simulation.ValidationMetrics
import com.example.simulation.WhatsAppExportParser
import com.example.simulation.WhatsAppTranscriptAnonymizer
import com.example.ui.components.PillTone
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.FigmaBrown
import com.example.ui.theme.FigmaGreen
import com.example.ui.theme.FigmaLine
import com.example.ui.theme.FigmaMuted
import com.example.ui.theme.FigmaOrange
import com.example.ui.theme.FigmaOrangeText
import com.example.ui.theme.FigmaRed
import com.example.ui.theme.FigmaSoft
import com.example.ui.theme.FigmaSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.StatusActiveContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

private const val IMPORT_PAGE_SIZE = 25

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimulationLabScreen(
    onBack: () -> Unit,
    sandboxOverride: SimulationSandboxEnvironment? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val ownsSandbox = sandboxOverride == null
    val sandbox = remember(sandboxOverride) {
        sandboxOverride ?: SimulationSandboxFactory.create(context.applicationContext)
    }
    DisposableEffect(sandbox, ownsSandbox) {
        onDispose {
            if (ownsSandbox) {
                sandbox.close()
            }
        }
    }

    val runner = remember(sandbox) { SimulationRunner(sandbox) }
    val predefinedScenarios = remember { SimulationDatasets.allPredefinedScenarios() }

    var isRunning by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var lastSuiteReport by remember { mutableStateOf<SimulationSuiteReport?>(null) }
    var expandedScenarioId by remember { mutableStateOf<String?>(null) }

    // Milestone D: WhatsApp .txt export import state (all messages default to UNREVIEWED)
    var importedFileName by remember { mutableStateOf<String?>(null) }
    var importedMessages by remember { mutableStateOf<List<LabeledExportMessage>>(emptyList()) }
    var importSearchQuery by remember { mutableStateOf("") }
    var importPeriodFilter by remember { mutableStateOf<ExportPeriodClassification?>(null) }
    var excludeHistoricalOnReplay by remember { mutableStateOf(false) }
    var importPageIndex by remember { mutableIntStateOf(0) }
    var editingMessageOriginalIndex by remember { mutableStateOf<Int?>(null) }

    val importTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isRunning = true
            statusMessage = "Reading WhatsApp .txt export…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().toString(StandardCharsets.UTF_8)
                    } ?: throw IllegalStateException("Could not read selected file")
                    val parsed = WhatsAppExportParser.parse(raw)
                    val anonymized = WhatsAppTranscriptAnonymizer.anonymize(parsed)
                    anonymized.map {
                        LabeledExportMessage(
                            message = it,
                            labelState = ExportLabelState.UNREVIEWED
                        )
                    }
                }
            }
            result.onSuccess { labeled ->
                importedFileName = uri.lastPathSegment?.substringAfterLast('/') ?: "whatsapp_export.txt"
                importedMessages = labeled
                importPageIndex = 0
                importSearchQuery = ""
                importPeriodFilter = null
                val invalidTs = labeled.count { it.message.requiresReview }
                statusMessage = if (labeled.isEmpty()) {
                    "No parseable WhatsApp messages found in file."
                } else {
                    "Imported ${labeled.size} messages (all Unreviewed; invalid timestamps=$invalidTs)."
                }
            }.onFailure { err ->
                statusMessage = "Import failed: ${err.javaClass.simpleName}: ${err.message.orEmpty()}"
            }
            isRunning = false
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val report = lastSuiteReport ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isRunning = true
            SimulationReportExporter.exportToUri(context, uri, report)
                .onSuccess { count ->
                    statusMessage = "Exported SIMULATION_SANDBOX JSON report ($count scenarios)."
                }
                .onFailure { err ->
                    statusMessage = "JSON export failed: ${err.javaClass.simpleName}"
                }
            isRunning = false
        }
    }

    val filteredImported = remember(importedMessages, importSearchQuery, importPeriodFilter) {
        val q = importSearchQuery.trim().lowercase(Locale.ROOT)
        importedMessages.withIndex().filter { (_, entry) ->
            val periodOk = importPeriodFilter == null || entry.message.periodClassification == importPeriodFilter
            val queryOk = q.isEmpty() ||
                entry.message.anonymizedText.lowercase(Locale.ROOT).contains(q) ||
                entry.message.anonymizedSender.lowercase(Locale.ROOT).contains(q) ||
                entry.message.rawDateTimeText.lowercase(Locale.ROOT).contains(q) ||
                (entry.message.activeGroupName?.lowercase(Locale.ROOT)?.contains(q) == true)
            periodOk && queryOk
        }
    }
    val totalPages = ((filteredImported.size + IMPORT_PAGE_SIZE - 1) / IMPORT_PAGE_SIZE).coerceAtLeast(1)
    val safePage = importPageIndex.coerceIn(0, totalPages - 1)
    val pageItems = remember(filteredImported, safePage) {
        val start = safePage * IMPORT_PAGE_SIZE
        val end = (start + IMPORT_PAGE_SIZE).coerceAtMost(filteredImported.size)
        if (start < end) filteredImported.subList(start, end) else emptyList()
    }

    if (editingMessageOriginalIndex != null) {
        val origIdx = editingMessageOriginalIndex!!
        val entry = importedMessages.getOrNull(origIdx)
        if (entry != null) {
            LabelImportedMessageDialog(
                entry = entry,
                onDismiss = { editingMessageOriginalIndex = null },
                onSave = { updated ->
                    importedMessages = importedMessages.toMutableList().also { list ->
                        list[origIdx] = updated
                    }
                    editingMessageOriginalIndex = null
                }
            )
        } else {
            editingMessageOriginalIndex = null
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("sim_lab_list"),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "sim_top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("sim_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = FigmaBrown
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Developer Tool · Debug Only",
                            style = MaterialTheme.typography.labelSmall,
                            color = FigmaMuted
                        )
                        Text(
                            text = "Simulation Lab",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = FigmaBrown
                        )
                    }
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = FigmaRed
                        )
                    }
                }
            }

            item(key = "sim_sandbox_banner") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GoldContainer,
                    border = BorderStroke(1.dp, FigmaOrange.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sim_sandbox_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Science,
                            contentDescription = null,
                            tint = FigmaOrangeText,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SIMULATION SANDBOX · Isolated Database",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = FigmaBrown
                            )
                            Text(
                                text = "Uses dedicated sandbox DB (${sandbox.databaseName}). Production notifications, tasks, and preferences are never touched.",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = FigmaMuted
                            )
                        }
                    }
                }
            }

            item(key = "sim_controls") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isRunning) return@Button
                            scope.launch {
                                isRunning = true
                                statusMessage = "Running 6 predefined scenarios…"
                                val report = withContext(Dispatchers.IO) {
                                    runner.runSuite(predefinedScenarios)
                                }
                                lastSuiteReport = report
                                statusMessage = "Completed ${report.passedScenarios}/${report.totalScenarios} scenarios passed."
                                isRunning = false
                            }
                        },
                        enabled = !isRunning,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FigmaRed, contentColor = Color.White),
                        modifier = Modifier.testTag("sim_run_all_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Run All 6 Scenarios", fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            if (isRunning) return@OutlinedButton
                            scope.launch {
                                isRunning = true
                                statusMessage = "Running seeded generator (seed=42)…"
                                val report = withContext(Dispatchers.IO) {
                                    val generated = SimulationConversationGenerator.generate(seed = 42L)
                                    runner.runSuite(listOf(generated))
                                }
                                lastSuiteReport = report
                                statusMessage = "Seeded run: ${report.passedScenarios}/${report.totalScenarios} passed."
                                isRunning = false
                            }
                        },
                        enabled = !isRunning,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sim_run_seeded_button")
                    ) {
                        Text("Seeded Run", fontSize = 12.sp, color = FigmaBrown)
                    }

                    OutlinedButton(
                        onClick = {
                            importTxtLauncher.launch(arrayOf("text/plain"))
                        },
                        enabled = !isRunning,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sim_import_txt_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = FigmaBrown)
                        Spacer(Modifier.size(4.dp))
                        Text("Import .txt", fontSize = 12.sp, color = FigmaBrown)
                    }

                    OutlinedButton(
                        onClick = {
                            exportJsonLauncher.launch(SimulationReportExporter.defaultExportFileName())
                        },
                        enabled = !isRunning && lastSuiteReport != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sim_export_json_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = FigmaBrown)
                        Spacer(Modifier.size(4.dp))
                        Text("Export JSON", fontSize = 12.sp, color = FigmaBrown)
                    }

                    OutlinedButton(
                        onClick = {
                            if (isRunning) return@OutlinedButton
                            scope.launch {
                                isRunning = true
                                withContext(Dispatchers.IO) { sandbox.resetSandbox() }
                                lastSuiteReport = null
                                importedMessages = emptyList()
                                importedFileName = null
                                importPageIndex = 0
                                statusMessage = "Sandbox reset cleanly."
                                isRunning = false
                            }
                        },
                        enabled = !isRunning,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sim_reset_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = FigmaBrown)
                        Spacer(Modifier.size(4.dp))
                        Text("Reset", fontSize = 12.sp, color = FigmaBrown)
                    }
                }
            }

            if (statusMessage != null) {
                item(key = "sim_status_msg") {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = FigmaBrown,
                        modifier = Modifier.testTag("sim_status_text")
                    )
                }
            }

            if (lastSuiteReport != null) {
                val suite = lastSuiteReport!!
                item(key = "sim_suite_summary") {
                    SuiteMetricsCard(suite = suite)
                }

                item(key = "sim_results_header") {
                    SectionHeader(title = "Run results (${suite.passedScenarios}/${suite.totalScenarios} passed)")
                }

                items(items = suite.scenarioReports, key = { "res_${it.scenarioId}" }) { report ->
                    ScenarioResultCard(
                        report = report,
                        expanded = expandedScenarioId == report.scenarioId,
                        onToggleExpand = {
                            expandedScenarioId = if (expandedScenarioId == report.scenarioId) null else report.scenarioId
                        }
                    )
                }
            }

            // Milestone D: Imported WhatsApp transcript labeling & replay section (full pagination, no 40-msg cap)
            if (importedMessages.isNotEmpty()) {
                val academicCount = importedMessages.count { it.labelState == ExportLabelState.ACADEMIC }
                val noiseCount = importedMessages.count { it.labelState == ExportLabelState.NOISE }
                val unreviewedCount = importedMessages.count { it.labelState == ExportLabelState.UNREVIEWED }

                item(key = "sim_import_header") {
                    SectionHeader(
                        title = "Imported: ${importedFileName ?: "Export"} (${importedMessages.size} msgs)",
                        actionLabel = "Replay & Evaluate",
                        onActionClick = {
                            if (isRunning) return@SectionHeader
                            scope.launch {
                                isRunning = true
                                statusMessage = "Replaying imported transcript with period isolation…"
                                val report = withContext(Dispatchers.IO) {
                                    val scenario = WhatsAppTranscriptAnonymizer.buildScenarioFromLabeledTranscript(
                                        datasetName = importedFileName ?: "Imported Chat",
                                        labeledMessages = importedMessages,
                                        excludeHistoricalPeriods = excludeHistoricalOnReplay
                                    )
                                    runner.runSuite(listOf(scenario))
                                }
                                lastSuiteReport = report
                                statusMessage = "Imported replay complete: ${report.passedScenarios}/${report.totalScenarios} passed."
                                isRunning = false
                            }
                        }
                    )
                }

                item(key = "sim_import_summary_and_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Labels: $academicCount Academic · $noiseCount Noise · $unreviewedCount Unreviewed (context-only). Tap any message to label & set expected due date/time.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = FigmaMuted
                        )
                        OutlinedTextField(
                            value = importSearchQuery,
                            onValueChange = {
                                importSearchQuery = it
                                importPageIndex = 0
                            },
                            label = { Text("Filter imported messages (text, date, sender, group)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sim_import_search_input")
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = importPeriodFilter == null,
                                onClick = { importPeriodFilter = null; importPageIndex = 0 },
                                label = { Text("All periods", fontSize = 11.sp) }
                            )
                            ExportPeriodClassification.entries.forEach { period ->
                                val count = importedMessages.count { it.message.periodClassification == period }
                                FilterChip(
                                    selected = importPeriodFilter == period,
                                    onClick = { importPeriodFilter = period; importPageIndex = 0 },
                                    label = { Text("${period.name.replace('_', ' ')} ($count)", fontSize = 11.sp) }
                                )
                            }
                            FilterChip(
                                selected = excludeHistoricalOnReplay,
                                onClick = { excludeHistoricalOnReplay = !excludeHistoricalOnReplay },
                                label = { Text("Exclude Historical on Replay", fontSize = 11.sp) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { if (safePage > 0) importPageIndex = safePage - 1 },
                                enabled = safePage > 0,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Prev", fontSize = 11.sp, color = FigmaBrown)
                            }
                            Text(
                                text = "Page ${safePage + 1} / $totalPages (${filteredImported.size} shown)",
                                style = MaterialTheme.typography.labelMedium,
                                color = FigmaBrown
                            )
                            OutlinedButton(
                                onClick = { if (safePage < totalPages - 1) importPageIndex = safePage + 1 },
                                enabled = safePage < totalPages - 1,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Next", fontSize = 11.sp, color = FigmaBrown)
                            }
                        }
                    }
                }

                items(
                    items = pageItems,
                    key = { indexed -> "imp_${indexed.index}_${indexed.value.message.index}" }
                ) { indexed ->
                    val origIdx = indexed.index
                    val entry = indexed.value
                    val periodLabel = buildString {
                        append("P${entry.message.periodIndex + 1}")
                        if (!entry.message.activeGroupName.isNullOrBlank()) {
                            append(": ${entry.message.activeGroupName}")
                        }
                        append(" · ${entry.message.periodClassification.name}")
                    }
                    Surface(
                        onClick = { editingMessageOriginalIndex = origIdx },
                        shape = RoundedCornerShape(12.dp),
                        color = FigmaSurface,
                        border = BorderStroke(1.dp, FigmaLine),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_import_msg_$origIdx")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${entry.message.anonymizedSender} · ${entry.message.rawDateTimeText}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FigmaMuted,
                                    modifier = Modifier.weight(1f)
                                )
                                val (badgeLabel, badgeTone) = when (entry.labelState) {
                                    ExportLabelState.UNREVIEWED -> "Unreviewed" to PillTone.NEUTRAL
                                    ExportLabelState.NOISE -> "Noise" to PillTone.ORANGE
                                    ExportLabelState.ACADEMIC -> (entry.expectedType?.singularLabel ?: "Academic") to PillTone.RED
                                }
                                StatusPill(label = badgeLabel, tone = badgeTone)
                            }
                            Text(
                                text = periodLabel + if (entry.message.requiresReview) " · [Invalid timestamp]" else "",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (entry.message.requiresReview) FigmaRed else FigmaOrangeText
                            )
                            Text(
                                text = entry.message.anonymizedText,
                                style = MaterialTheme.typography.bodySmall,
                                color = FigmaBrown,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (entry.labelState == ExportLabelState.ACADEMIC &&
                                (entry.dueDateExpectation != ExportDateExpectation.UNREVIEWED ||
                                    entry.dueTimeExpectation != ExportDateExpectation.UNREVIEWED)
                            ) {
                                val dateDesc = when (entry.dueDateExpectation) {
                                    ExportDateExpectation.UNREVIEWED -> "Date: unreviewed"
                                    ExportDateExpectation.EXPECT_NONE -> "Date: expect NONE"
                                    ExportDateExpectation.EXPECT_VALUE -> "Date: ${entry.expectedDueDateLocal}"
                                }
                                val timeDesc = when (entry.dueTimeExpectation) {
                                    ExportDateExpectation.UNREVIEWED -> "Time: unreviewed"
                                    ExportDateExpectation.EXPECT_NONE -> "Time: expect NONE"
                                    ExportDateExpectation.EXPECT_VALUE -> "Time: ${entry.expectedDueTimeLocal}"
                                }
                                Text(
                                    text = "$dateDesc · $timeDesc",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FigmaRed
                                )
                            }
                        }
                    }
                }
            }

            item(key = "sim_predefined_header") {
                SectionHeader(title = "Predefined scenarios (${predefinedScenarios.size})")
            }

            items(items = predefinedScenarios, key = { "pre_${it.id}" }) { scenario ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FigmaSurface,
                    border = BorderStroke(1.dp, FigmaLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = scenario.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = FigmaBrown
                            )
                            Text(
                                text = scenario.description,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = FigmaMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (isRunning) return@OutlinedButton
                                scope.launch {
                                    isRunning = true
                                    statusMessage = "Running ${scenario.title}…"
                                    val report = withContext(Dispatchers.IO) {
                                        runner.runSuite(listOf(scenario))
                                    }
                                    lastSuiteReport = report
                                    expandedScenarioId = scenario.id
                                    statusMessage = "${scenario.title}: ${if (report.allPassed) "PASS" else "FAIL"}"
                                    isRunning = false
                                }
                            },
                            enabled = !isRunning,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Run", fontSize = 11.sp, color = FigmaRed)
                        }
                    }
                }
            }

            item(key = "sim_bottom_spacer") {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelImportedMessageDialog(
    entry: LabeledExportMessage,
    onDismiss: () -> Unit,
    onSave: (LabeledExportMessage) -> Unit
) {
    var labelState by remember { mutableStateOf(entry.labelState) }
    var selectedType by remember { mutableStateOf(entry.expectedType ?: AcademicItemType.ASSIGNMENT) }
    var dateExp by remember { mutableStateOf(entry.dueDateExpectation) }
    var dateInput by remember { mutableStateOf(entry.expectedDueDateLocal.orEmpty()) }
    var timeExp by remember { mutableStateOf(entry.dueTimeExpectation) }
    var timeInput by remember { mutableStateOf(entry.expectedDueTimeLocal.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Label Imported Message") },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    Text(
                        text = "${entry.message.anonymizedSender} · ${entry.message.rawDateTimeText}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FigmaMuted
                    )
                    Text(
                        text = entry.message.anonymizedText,
                        style = MaterialTheme.typography.bodySmall,
                        color = FigmaBrown
                    )
                }
                item {
                    Text("Ground-truth state", style = MaterialTheme.typography.labelMedium, color = FigmaMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExportLabelState.entries.forEach { state ->
                            FilterChip(
                                selected = labelState == state,
                                onClick = { labelState = state },
                                label = { Text(state.name, fontSize = 11.sp) }
                            )
                        }
                    }
                }
                if (labelState == ExportLabelState.ACADEMIC) {
                    item {
                        Text("Academic category", style = MaterialTheme.typography.labelMedium, color = FigmaMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AcademicItemType.entries.forEach { type ->
                                FilterChip(
                                    selected = selectedType == type,
                                    onClick = { selectedType = type },
                                    label = { Text(type.singularLabel, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Expected due date", style = MaterialTheme.typography.labelMedium, color = FigmaMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExportDateExpectation.entries.forEach { exp ->
                                FilterChip(
                                    selected = dateExp == exp,
                                    onClick = { dateExp = exp },
                                    label = { Text(exp.name.replace('_', ' '), fontSize = 10.sp) }
                                )
                            }
                        }
                        if (dateExp == ExportDateExpectation.EXPECT_VALUE) {
                            OutlinedTextField(
                                value = dateInput,
                                onValueChange = { dateInput = it },
                                label = { Text("YYYY-MM-DD") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    item {
                        Text("Expected explicit due time", style = MaterialTheme.typography.labelMedium, color = FigmaMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExportDateExpectation.entries.forEach { exp ->
                                FilterChip(
                                    selected = timeExp == exp,
                                    onClick = { timeExp = exp },
                                    label = { Text(exp.name.replace('_', ' '), fontSize = 10.sp) }
                                )
                            }
                        }
                        if (timeExp == ExportDateExpectation.EXPECT_VALUE) {
                            OutlinedTextField(
                                value = timeInput,
                                onValueChange = { timeInput = it },
                                label = { Text("HH:mm (24h)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                if (error != null) {
                    item {
                        Text(error.orEmpty(), color = FigmaRed, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (labelState == ExportLabelState.ACADEMIC) {
                        if (dateExp == ExportDateExpectation.EXPECT_VALUE &&
                            runCatching { LocalDate.parse(dateInput.trim()) }.isFailure
                        ) {
                            error = "Due date must be YYYY-MM-DD."
                            return@Button
                        }
                        if (timeExp == ExportDateExpectation.EXPECT_VALUE &&
                            runCatching { LocalTime.parse(timeInput.trim()) }.isFailure
                        ) {
                            error = "Due time must be 24-hour HH:mm."
                            return@Button
                        }
                    }
                    onSave(
                        entry.copy(
                            labelState = labelState,
                            expectedType = if (labelState == ExportLabelState.ACADEMIC) selectedType else null,
                            dueDateExpectation = if (labelState == ExportLabelState.ACADEMIC) dateExp else ExportDateExpectation.UNREVIEWED,
                            expectedDueDateLocal = if (labelState == ExportLabelState.ACADEMIC && dateExp == ExportDateExpectation.EXPECT_VALUE) {
                                dateInput.trim()
                            } else {
                                null
                            },
                            dueTimeExpectation = if (labelState == ExportLabelState.ACADEMIC) timeExp else ExportDateExpectation.UNREVIEWED,
                            expectedDueTimeLocal = if (labelState == ExportLabelState.ACADEMIC && timeExp == ExportDateExpectation.EXPECT_VALUE) {
                                timeInput.trim()
                            } else {
                                null
                            }
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = FigmaRed, contentColor = Color.White)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FigmaBrown)
            }
        }
    )
}

@Composable
private fun SuiteMetricsCard(suite: SimulationSuiteReport) {
    val m: ValidationMetrics = suite.aggregateMetrics
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FigmaSurface,
        border = BorderStroke(1.dp, if (suite.allPassed) FigmaGreen.copy(alpha = 0.5f) else FigmaRed.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sim_suite_metrics_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Suite Metrics (${suite.passedScenarios}/${suite.totalScenarios})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = FigmaBrown
                )
                StatusPill(
                    label = if (suite.allPassed) "ALL PASS" else "CHECK MISMATCHES",
                    tone = if (suite.allPassed) PillTone.GREEN else PillTone.RED
                )
            }
            Text(
                text = "TP=${m.truePositives}  FP=${m.falsePositives}  FN=${m.falseNegatives}  ·  " +
                    "P=${formatRate(m.precision)}  R=${formatRate(m.recall)}  F1=${formatRate(m.f1Score)}",
                style = MaterialTheme.typography.labelMedium,
                color = FigmaBrown
            )
            HorizontalDivider(thickness = 1.dp, color = FigmaLine)
            Text(
                text = "Category: ${formatRatio(m.categoryAccuracy.matched, m.categoryAccuracy.total)}  ·  " +
                    "Actionability: ${formatRatio(m.actionabilityAccuracy.matched, m.actionabilityAccuracy.total)}",
                style = MaterialTheme.typography.bodySmall,
                color = FigmaMuted
            )
            Text(
                text = "Due Date: ${formatRatio(m.dueDateAccuracy.matched, m.dueDateAccuracy.total)}  ·  " +
                    "Explicit Time: ${formatRatio(m.explicitDueTimeAccuracy.matched, m.explicitDueTimeAccuracy.total)}  ·  " +
                    "Missing Time: ${formatRatio(m.missingDueTimeAccuracy.matched, m.missingDueTimeAccuracy.total)}",
                style = MaterialTheme.typography.bodySmall,
                color = FigmaMuted
            )
            Text(
                text = "Review State: ${formatRatio(m.reviewStateAccuracy.matched, m.reviewStateAccuracy.total)}  ·  " +
                    "Traceability: ${if (m.sourceTraceabilityPassed) "PASS" else "FAIL"}  ·  " +
                    "User Edit Protect: ${if (m.userEditProtectionPassed) "PASS" else "FAIL"}",
                style = MaterialTheme.typography.bodySmall,
                color = FigmaMuted
            )
        }
    }
}

@Composable
private fun ScenarioResultCard(
    report: ScenarioRunReport,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    Surface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(14.dp),
        color = FigmaSurface,
        border = BorderStroke(1.dp, FigmaLine),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sim_result_${report.scenarioId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = report.scenarioTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = FigmaBrown,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    label = if (report.passed) "PASS" else "FAIL (${report.mismatches.size})",
                    tone = if (report.passed) PillTone.GREEN else PillTone.RED
                )
            }
            Text(
                text = "Expected: ${report.expectedItems.size} · Extracted: ${report.actualItems.size} · " +
                    "Captured: ${report.actualCapturedNotificationCount} · Sources: ${report.actualSourceRecordCount}",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = FigmaMuted
            )

            if (expanded) {
                HorizontalDivider(thickness = 1.dp, color = FigmaLine)
                Text(
                    text = "Extracted items (${report.actualItems.size}):",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = FigmaBrown
                )
                if (report.actualItems.isEmpty()) {
                    Text("None extracted.", style = MaterialTheme.typography.bodySmall, color = FigmaMuted)
                } else {
                    report.actualItems.forEach { snap ->
                        val due = listOfNotNull(snap.item.dueDateLocal, snap.item.dueTimeLocal).joinToString(" ").ifEmpty { "No date" }
                        val review = if (snap.item.needsReview) " [Review]" else ""
                        Text(
                            text = "• [${snap.item.itemType}] ${snap.item.title} · $due · ${snap.item.status}$review (${snap.linkedSources.size} src)",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = FigmaBrown
                        )
                    }
                }

                if (report.mismatches.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Mismatches (${report.mismatches.size}):",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = FigmaRed
                    )
                    report.mismatches.forEach { mm ->
                        Text(
                            text = "• ${mm.kind.name}: ${mm.explanation}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = FigmaRed
                        )
                    }
                }
            }
        }
    }
}

private fun formatRate(rate: Double?): String =
    if (rate == null) "N/A" else String.format(Locale.ROOT, "%.0f%%", rate * 100.0)

private fun formatRatio(matched: Int, total: Int): String =
    if (total == 0) "N/A" else "$matched/$total"
