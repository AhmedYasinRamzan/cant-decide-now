package com.example.diagnostics

import android.content.Context
import android.net.Uri
import com.example.data.local.CaptureStatsEntity
import com.example.data.local.DiagnosticLogEntity
import com.example.data.model.CaptureStatus
import com.example.data.model.WhitelistDryRunSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class DiagnosticAppInfo(
    val applicationId: String,
    val appVersionName: String,
    val appVersionCode: Long,
    val androidVersion: String,
    val sdkInt: Int,
    val manufacturer: String,
    val model: String,
    val notificationAccessGranted: Boolean,
    val listenerConnected: Boolean,
    val listenerConnectedAt: Long?,
    val listenerDisconnectedAt: Long?,
    val activeWhatsAppShadeCount: Int,
    val databaseStatus: String
)

data class DiagnosticExportPayload(
    val appInfo: DiagnosticAppInfo,
    val captureStats: CaptureStatsEntity,
    val uniqueStoredNotifications: Int,
    val statusCounts: Map<CaptureStatus, Int>,
    val categoryCounts: Map<String, Int>,
    val diagnosticLogs: List<DiagnosticLogEntity>,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val whitelistDryRunSummary: WhitelistDryRunSummary = WhitelistDryRunSummary(),
    val discoveredGroupCount: Int = 0,
    val selectedGroupCount: Int = 0
)

object DiagnosticExporter {

    const val ENTRY_DIAGNOSTICS = "diagnostics.json"
    const val ENTRY_CAPTURE_STATS = "capture_stats.json"
    const val ENTRY_CAPTURE_SUMMARY = "capture_summary.json"
    const val ENTRY_APP_INFO = "app_info.json"

    private val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC)

    fun defaultExportFileName(timestampMs: Long = System.currentTimeMillis()): String {
        val compact = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneOffset.UTC)
            .format(Instant.ofEpochMilli(timestampMs))
        return "my_uni_groups_diagnostics_$compact.zip"
    }

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        payload: DiagnosticExportPayload
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Unable to open destination stream")
            stream.use { out ->
                writeZipToStream(payload, out)
            }
            payload.diagnosticLogs.size
        }
    }

    fun writeZipToStream(
        payload: DiagnosticExportPayload,
        outputStream: OutputStream
    ) {
        val files = buildJsonFiles(payload)
        ZipOutputStream(outputStream).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    fun buildJsonFiles(payload: DiagnosticExportPayload): Map<String, String> {
        return linkedMapOf(
            ENTRY_DIAGNOSTICS to buildDiagnosticsJson(payload),
            ENTRY_CAPTURE_STATS to buildCaptureStatsJson(payload),
            ENTRY_CAPTURE_SUMMARY to buildCaptureSummaryJson(payload),
            ENTRY_APP_INFO to buildAppInfoJson(payload)
        )
    }

    private fun buildDiagnosticsJson(payload: DiagnosticExportPayload): String {
        val sanitizedLogs = payload.diagnosticLogs.map { DiagnosticSanitizer.sanitizeLogEntry(it) }
        val eventsArray = JSONArray()
        sanitizedLogs.forEach { entry ->
            eventsArray.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("timestamp", entry.timestamp)
                    put("utcIso", formatIso(entry.timestamp))
                    put("level", entry.level)
                    put("tag", entry.tag)
                    put("message", entry.message)
                }
            )
        }

        return JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtEpochMs", payload.exportedAtMs)
            put("exportedAtUtc", formatIso(payload.exportedAtMs))
            put("eventCount", sanitizedLogs.size)
            put(
                "privacyPolicy",
                "Sanitized operational metadata only. Message bodies, sender names, group names, phone numbers, raw keys, and notification extras are strictly excluded."
            )
            put("events", eventsArray)
        }.toString(2)
    }

    private fun buildCaptureStatsJson(payload: DiagnosticExportPayload): String {
        val stats = payload.captureStats
        return JSONObject().apply {
            put("totalNotificationsCaptured", stats.totalNotificationsCaptured)
            put("duplicatesFiltered", stats.duplicatesFiltered)
            put("updatesProcessed", stats.updatesProcessed)
            put("removalsTracked", stats.removalsTracked)
            put("uniqueStoredNotifications", payload.uniqueStoredNotifications)
            put("lastCapturedAt", stats.lastCapturedAt ?: JSONObject.NULL)
            put("lastCapturedAtUtc", stats.lastCapturedAt?.let(::formatIso) ?: JSONObject.NULL)
            put("lastRemovedAt", stats.lastRemovedAt ?: JSONObject.NULL)
            put("lastRemovedAtUtc", stats.lastRemovedAt?.let(::formatIso) ?: JSONObject.NULL)
        }.toString(2)
    }

    private fun buildCaptureSummaryJson(payload: DiagnosticExportPayload): String {
        val statusObj = JSONObject()
        CaptureStatus.entries.forEach { status ->
            statusObj.put(status.name, payload.statusCounts[status] ?: 0)
        }

        val categoryObj = JSONObject()
        payload.categoryCounts.entries
            .sortedBy { it.key }
            .forEach { (category, count) ->
                val safeCategory = DiagnosticSanitizer.sanitizeText(category).ifBlank { "none" }
                categoryObj.put(safeCategory, count)
            }

        val dryRun = payload.whitelistDryRunSummary
        val slotBreakdownObj = JSONObject()
        dryRun.groupBreakdown.forEach { group ->
            slotBreakdownObj.put(
                "G${group.slot}",
                JSONObject().apply {
                    put("slot", group.slot)
                    put("totalMatches", group.totalMatches)
                    put("exactMatches", group.exactMatches)
                    put("normalizedMatches", group.normalizedMatches)
                    put("postedMatches", group.postedMatches)
                    put("syncMatches", group.syncMatches)
                    put("shortcutIdSeenCount", group.shortcutIdSeenCount)
                    put("distinctShortcutHashCount", group.distinctShortcutHashCount)
                    put("tagSeenCount", group.tagSeenCount)
                    put("distinctTagHashCount", group.distinctTagHashCount)
                }
            )
        }

        val dryRunObj = JSONObject().apply {
            put("mode", "DRY_RUN_OBSERVATION_ONLY")
            put("totalEvaluated", dryRun.totalEvaluated)
            put("postedEvaluated", dryRun.postedEvaluated)
            put("syncEvaluated", dryRun.syncEvaluated)
            put("matchedApprovedGroupCount", dryRun.matchedApprovedGroupCount)
            put("matchedExactRawCount", dryRun.matchedExactRawCount)
            put("matchedNormalizedCount", dryRun.matchedNormalizedCount)
            put("rejectedNonWhitelistedGroupCount", dryRun.rejectedNonWhitelistedGroupCount)
            put("rejectedDirectChatCount", dryRun.rejectedDirectChatCount)
            put("skippedSummaryCount", dryRun.skippedSummaryCount)
            put("ignoredNonConversationCount", dryRun.ignoredNonConversationCount)
            put("shortcutIdPresentCount", dryRun.shortcutIdPresentCount)
            put("tagPresentCount", dryRun.tagPresentCount)
            put("messagingStyleGroupTrueCount", dryRun.messagingStyleGroupTrueCount)
            put("messagingStyleGroupFalseCount", dryRun.messagingStyleGroupFalseCount)
            put("extraIsGroupTrueCount", dryRun.extraIsGroupTrueCount)
            put("extraIsGroupFalseCount", dryRun.extraIsGroupFalseCount)
            put("titleOnlyGroupAmbiguityCount", dryRun.titleOnlyGroupAmbiguityCount)
            put("matchedWithoutExplicitGroupFlagCount", dryRun.matchedWithoutExplicitGroupFlagCount)
            put("lastEvaluatedAt", dryRun.lastEvaluatedAt ?: JSONObject.NULL)
            put("approvedGroupSlotBreakdown", slotBreakdownObj)
        }

        val groupDiscoveryObj = JSONObject().apply {
            val unselectedCount = (payload.discoveredGroupCount - payload.selectedGroupCount).coerceAtLeast(0)
            put("discoveredGroupCount", payload.discoveredGroupCount)
            put("selectedGroupCount", payload.selectedGroupCount)
            put("unselectedGroupCount", unselectedCount)
        }

        return JSONObject().apply {
            put("totalStoredNotifications", payload.uniqueStoredNotifications)
            put("statusBreakdown", statusObj)
            put("categoryBreakdown", categoryObj)
            put("groupDiscovery", groupDiscoveryObj)
            put("whitelistDryRun", dryRunObj)
        }.toString(2)
    }

    private fun buildAppInfoJson(payload: DiagnosticExportPayload): String {
        val info = payload.appInfo
        return JSONObject().apply {
            put("applicationId", info.applicationId)
            put("appVersionName", info.appVersionName)
            put("appVersionCode", info.appVersionCode)
            put("androidVersion", info.androidVersion)
            put("sdkInt", info.sdkInt)
            put("manufacturer", info.manufacturer)
            put("model", info.model)
            put("notificationAccessGranted", info.notificationAccessGranted)
            put("listenerConnected", info.listenerConnected)
            put("listenerConnectedAt", info.listenerConnectedAt ?: JSONObject.NULL)
            put("listenerConnectedAtUtc", info.listenerConnectedAt?.let(::formatIso) ?: JSONObject.NULL)
            put("listenerDisconnectedAt", info.listenerDisconnectedAt ?: JSONObject.NULL)
            put("listenerDisconnectedAtUtc", info.listenerDisconnectedAt?.let(::formatIso) ?: JSONObject.NULL)
            put("activeWhatsAppShadeCount", info.activeWhatsAppShadeCount)
            put("databaseStatus", DiagnosticSanitizer.sanitizeText(info.databaseStatus))
            put("exportedAtEpochMs", payload.exportedAtMs)
            put("exportedAtUtc", formatIso(payload.exportedAtMs))
        }.toString(2)
    }

    private fun formatIso(epochMs: Long): String {
        return isoFormatter.format(Instant.ofEpochMilli(epochMs))
    }
}
