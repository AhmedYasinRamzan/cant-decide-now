package com.example.data.repository

import android.util.Log
import com.example.data.local.CaptureStatsDao
import com.example.data.local.CaptureStatsEntity
import com.example.data.local.CapturedNotificationDao
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.DiagnosticLogDao
import com.example.data.local.DiagnosticLogEntity
import com.example.data.model.CaptureStatus
import com.example.data.model.DiagnosticLevel
import com.example.data.model.ExtractedMessageItem
import com.example.data.model.ExtractedNotificationPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import kotlin.math.abs

class NotificationRepository(
    private val notificationDao: CapturedNotificationDao,
    private val diagnosticLogDao: DiagnosticLogDao,
    private val statsDao: CaptureStatsDao,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { it() }
) {
    private val writeMutex = Mutex()

    val capturedNotifications: Flow<List<CapturedNotificationEntity>> = notificationDao.observeAll()
    val uniqueMessageCount: Flow<Int> = notificationDao.observeUniqueCount()
    val diagnosticLogs: Flow<List<DiagnosticLogEntity>> = diagnosticLogDao.observeRecent()
    val captureStats: Flow<CaptureStatsEntity> = statsDao.observeStats().map { it ?: CaptureStatsEntity() }

    fun observeNotificationById(id: Long): Flow<CapturedNotificationEntity?> =
        notificationDao.observeById(id)

    suspend fun recordPostedNotification(
        payload: ExtractedNotificationPayload,
        source: String = "onNotificationPosted"
    ) {
        writeMutex.withLock {
            runInTransaction {
                if (payload.shouldSkipAsRedundantSummary) {
                    addDiagnosticLogInternal(
                        DiagnosticLevel.INFO,
                        "CaptureRepo",
                        "[$source] pkg=${payload.packageName} notifId=${payload.notificationId} keyHash=${anonymizeKey(payload.notificationKey)} status=SKIPPED_UMBRELLA_SUMMARY"
                    )
                    return@runInTransaction
                }

                val result = persistPayloadLocked(payload)
                val currentStats = statsDao.getStats() ?: CaptureStatsEntity()
                val now = System.currentTimeMillis()

                val updatedStats = currentStats.copy(
                    totalNotificationsCaptured = currentStats.totalNotificationsCaptured + 1,
                    duplicatesFiltered = currentStats.duplicatesFiltered + result.duplicateCount,
                    updatesProcessed = currentStats.updatesProcessed + if (result.keyWasActive) 1 else 0,
                    lastCapturedAt = now
                )
                statsDao.upsert(updatedStats)

                val level = if (
                    payload.isHiddenPreview ||
                    payload.isTruncated ||
                    payload.captureStatus == CaptureStatus.EMPTY ||
                    payload.captureStatus == CaptureStatus.UNSUPPORTED_FORMAT
                ) {
                    DiagnosticLevel.WARN
                } else {
                    DiagnosticLevel.INFO
                }
                val summaryMsg = buildString {
                    append("[$source] pkg=${payload.packageName} notifId=${payload.notificationId} ")
                    append("keyHash=${anonymizeKey(payload.notificationKey)} ")
                    append("items=${result.totalItems} inserted=${result.insertedCount} dupes=${result.duplicateCount} ")
                    append("status=${payload.captureStatus.name} summary=${payload.isGroupSummary} hidden=${payload.isHiddenPreview} truncated=${payload.isTruncated}")
                }
                addDiagnosticLogInternal(level, "CaptureRepo", summaryMsg)
            }
        }
    }

    suspend fun syncActiveNotifications(payloads: List<ExtractedNotificationPayload>) {
        writeMutex.withLock {
            runInTransaction {
                var totalInserted = 0
                var totalAlreadySynced = 0
                var skippedSummaries = 0

                payloads.forEach { payload ->
                    if (payload.shouldSkipAsRedundantSummary) {
                        skippedSummaries++
                    } else {
                        val result = persistPayloadLocked(payload, isSync = true)
                        totalInserted += result.insertedCount
                        totalAlreadySynced += result.duplicateCount
                    }
                }

                if (totalInserted > 0) {
                    val currentStats = statsDao.getStats() ?: CaptureStatsEntity()
                    statsDao.upsert(
                        currentStats.copy(
                            totalNotificationsCaptured = currentStats.totalNotificationsCaptured + totalInserted,
                            lastCapturedAt = System.currentTimeMillis()
                        )
                    )
                }

                addDiagnosticLogInternal(
                    DiagnosticLevel.INFO,
                    "ListenerSync",
                    "Synced active notifications: payloads=${payloads.size}, missedInserted=$totalInserted, alreadyPresent=$totalAlreadySynced, skippedSummaries=$skippedSummaries"
                )
            }
        }
    }

    private suspend fun persistPayloadLocked(
        payload: ExtractedNotificationPayload,
        isSync: Boolean = false
    ): PersistResult {
        val keyWasActive = notificationDao.existsActiveByNotificationKey(payload.notificationKey)
        val activeRowsForKey = notificationDao.getActiveByNotificationKey(payload.notificationKey)
        val now = System.currentTimeMillis()

        var insertedCount = 0
        var duplicateCount = 0

        val itemsToPersist = if (payload.messages.isNotEmpty()) {
            payload.messages
        } else {
            listOf(
                ExtractedMessageItem(
                    senderName = payload.primarySender,
                    messageText = payload.primaryMessageText,
                    timestamp = payload.postTime
                )
            )
        }

        val msOccurrenceCounters = mutableMapOf<String, Int>()
        val fallbackOccurrenceCounters = mutableMapOf<String, Int>()

        itemsToPersist.forEachIndexed { index, item ->
            val resolvedGroup = item.groupOrConversationName?.takeIf { it.isNotBlank() }
                ?: payload.groupOrConversationName
            val resolvedIsGroup = item.isGroupConversation ?: payload.isGroupConversation
            val resolvedSender = item.senderName?.takeIf { it.isNotBlank() }
                ?: payload.primarySender?.takeIf { it.isNotBlank() }
                ?: if (resolvedIsGroup) "Unknown sender" else resolvedGroup
            val resolvedTimestamp = if (item.timestamp > 0L) item.timestamp else payload.postTime
            val normalizedText = normalizeMessageText(item.messageText)

            if (item.fromMessagingStyle) {
                if (!payload.isGroupSummary) {
                    notificationDao.deleteMatchingActiveSummarySnippet(
                        groupName = resolvedGroup,
                        senderName = resolvedSender,
                        messageText = item.messageText
                    )
                }

                val occKey = "${resolvedGroup.trim()}|${resolvedSender.trim()}|$normalizedText|$resolvedTimestamp"
                val occurrenceIndex = msOccurrenceCounters.getOrDefault(occKey, 0)
                msOccurrenceCounters[occKey] = occurrenceIndex + 1

                val fingerprint = computeMessagingStyleFingerprint(
                    groupName = resolvedGroup,
                    sender = resolvedSender,
                    messageText = item.messageText,
                    exactTimestamp = resolvedTimestamp,
                    occurrenceInTimestamp = occurrenceIndex
                )

                val status = resolveStatus(payload, keyWasActive)
                val entity = buildEntity(
                    fingerprint = fingerprint,
                    payload = payload,
                    resolvedGroup = resolvedGroup,
                    resolvedIsGroup = resolvedIsGroup,
                    resolvedSender = resolvedSender,
                    messageText = item.messageText,
                    resolvedTimestamp = resolvedTimestamp,
                    capturedAt = now,
                    status = status,
                    bundleSize = itemsToPersist.size
                )

                val rowId = notificationDao.insertIgnore(entity)
                if (rowId == -1L) {
                    duplicateCount++
                    if (!isSync) {
                        notificationDao.touchDuplicateByFingerprint(fingerprint)
                    }
                } else {
                    insertedCount++
                }
            } else {
                val occKey = "${resolvedGroup.trim()}|${resolvedSender.trim()}|$normalizedText"
                val occurrenceIndex = fallbackOccurrenceCounters.getOrDefault(occKey, 0)
                fallbackOccurrenceCounters[occKey] = occurrenceIndex + 1

                val exactFallbackFingerprint = computeFallbackFingerprint(
                    notificationKey = payload.notificationKey,
                    postTime = payload.postTime,
                    groupName = resolvedGroup,
                    sender = resolvedSender,
                    messageText = item.messageText,
                    itemIndex = index
                )

                val exactAlreadyStored = notificationDao.existsByFingerprint(exactFallbackFingerprint)
                if (exactAlreadyStored) {
                    duplicateCount++
                    if (!isSync) {
                        notificationDao.touchDuplicateByFingerprint(exactFallbackFingerprint)
                    }
                } else {
                    val matchingRecentActive = activeRowsForKey.filter { existing ->
                        existing.groupOrConversationName.trim() == resolvedGroup.trim() &&
                            existing.senderName.trim() == resolvedSender.trim() &&
                            normalizeMessageText(existing.messageText) == normalizedText &&
                            abs(resolvedTimestamp - existing.notificationTimestamp) <= RECENT_REPOST_WINDOW_MS
                    }

                    if (matchingRecentActive.size > occurrenceIndex) {
                        duplicateCount++
                        if (!isSync) {
                            notificationDao.incrementUpdateCountById(matchingRecentActive[occurrenceIndex].id)
                        }
                    } else {
                        val status = resolveStatus(payload, keyWasActive)
                        val entity = buildEntity(
                            fingerprint = exactFallbackFingerprint,
                            payload = payload,
                            resolvedGroup = resolvedGroup,
                            resolvedIsGroup = resolvedIsGroup,
                            resolvedSender = resolvedSender,
                            messageText = item.messageText,
                            resolvedTimestamp = resolvedTimestamp,
                            capturedAt = now,
                            status = status,
                            bundleSize = itemsToPersist.size
                        )
                        val rowId = notificationDao.insertIgnore(entity)
                        if (rowId == -1L) {
                            duplicateCount++
                        } else {
                            insertedCount++
                        }
                    }
                }
            }
        }

        return PersistResult(
            totalItems = itemsToPersist.size,
            insertedCount = insertedCount,
            duplicateCount = duplicateCount,
            keyWasActive = keyWasActive
        )
    }

    private fun resolveStatus(
        payload: ExtractedNotificationPayload,
        keyWasActive: Boolean
    ): CaptureStatus {
        return when {
            payload.isHiddenPreview -> CaptureStatus.HIDDEN_PREVIEW
            payload.captureStatus == CaptureStatus.SYSTEM_STATUS -> CaptureStatus.SYSTEM_STATUS
            payload.captureStatus == CaptureStatus.EMPTY -> CaptureStatus.EMPTY
            payload.captureStatus == CaptureStatus.UNSUPPORTED_FORMAT -> CaptureStatus.UNSUPPORTED_FORMAT
            payload.captureStatus == CaptureStatus.SUMMARY_ONLY -> CaptureStatus.SUMMARY_ONLY
            payload.captureStatus == CaptureStatus.TRUNCATED || payload.isTruncated -> CaptureStatus.TRUNCATED
            payload.isMultipleMessages -> CaptureStatus.MULTI_MESSAGE
            keyWasActive -> CaptureStatus.UPDATED
            else -> CaptureStatus.NEW
        }
    }

    private fun buildEntity(
        fingerprint: String,
        payload: ExtractedNotificationPayload,
        resolvedGroup: String,
        resolvedIsGroup: Boolean,
        resolvedSender: String,
        messageText: String,
        resolvedTimestamp: Long,
        capturedAt: Long,
        status: CaptureStatus,
        bundleSize: Int
    ): CapturedNotificationEntity {
        return CapturedNotificationEntity(
            fingerprint = fingerprint,
            packageName = payload.packageName,
            notificationKey = payload.notificationKey,
            notificationId = payload.notificationId,
            groupKey = payload.groupKey,
            groupOrConversationName = resolvedGroup,
            isGroupConversation = resolvedIsGroup,
            isGroupSummary = payload.isGroupSummary,
            senderName = resolvedSender,
            messageText = messageText,
            notificationTimestamp = resolvedTimestamp,
            capturedAt = capturedAt,
            category = payload.category ?: "none",
            captureStatus = status.name,
            isMultipleMessages = payload.isMultipleMessages,
            bundleMessageCount = bundleSize,
            isHiddenPreview = payload.isHiddenPreview,
            isTruncated = payload.isTruncated,
            rawExtrasJson = payload.rawExtrasJson
        )
    }

    suspend fun markNotificationRemoved(notificationKey: String, reasonLabel: String) {
        writeMutex.withLock {
            runInTransaction {
                val now = System.currentTimeMillis()
                val affectedRows = notificationDao.markRemovedByKey(notificationKey, now, reasonLabel)
                val currentStats = statsDao.getStats() ?: CaptureStatsEntity()
                statsDao.upsert(
                    currentStats.copy(
                        removalsTracked = currentStats.removalsTracked + 1,
                        lastRemovedAt = now
                    )
                )
                addDiagnosticLogInternal(
                    DiagnosticLevel.INFO,
                    "Removal",
                    "Removed keyHash=${anonymizeKey(notificationKey)} reason=$reasonLabel updatedRows=$affectedRows"
                )
            }
        }
    }

    suspend fun addDiagnosticLog(level: DiagnosticLevel, tag: String, message: String) {
        writeMutex.withLock {
            addDiagnosticLogInternal(level, tag, message)
        }
    }

    private suspend fun addDiagnosticLogInternal(level: DiagnosticLevel, tag: String, message: String) {
        when (level) {
            DiagnosticLevel.INFO -> Log.i("MyUniGroups/$tag", message)
            DiagnosticLevel.WARN -> Log.w("MyUniGroups/$tag", message)
            DiagnosticLevel.ERROR -> Log.e("MyUniGroups/$tag", message)
        }
        diagnosticLogDao.insert(
            DiagnosticLogEntity(
                timestamp = System.currentTimeMillis(),
                level = level.name,
                tag = tag,
                message = message
            )
        )
        diagnosticLogDao.trimOld()
    }

    suspend fun deleteNotificationById(id: Long) {
        writeMutex.withLock {
            notificationDao.deleteById(id)
        }
    }

    suspend fun clearAllCapturedData() {
        writeMutex.withLock {
            runInTransaction {
                notificationDao.deleteAll()
                diagnosticLogDao.deleteAll()
                statsDao.reset()
            }
        }
    }

    suspend fun clearDiagnosticLogs() {
        writeMutex.withLock {
            diagnosticLogDao.deleteAll()
        }
    }

    private data class PersistResult(
        val totalItems: Int,
        val insertedCount: Int,
        val duplicateCount: Int,
        val keyWasActive: Boolean
    )

    companion object {
        const val RECENT_REPOST_WINDOW_MS = 10_000L

        fun normalizeMessageText(text: String): String =
            text.trim().replace(Regex("\\s+"), " ")

        fun computeMessagingStyleFingerprint(
            groupName: String,
            sender: String,
            messageText: String,
            exactTimestamp: Long,
            occurrenceInTimestamp: Int
        ): String {
            val rawKey = "MS|${groupName.trim()}|${sender.trim()}|${normalizeMessageText(messageText)}|$exactTimestamp|$occurrenceInTimestamp"
            return sha256(rawKey)
        }

        fun computeFallbackFingerprint(
            notificationKey: String,
            postTime: Long,
            groupName: String,
            sender: String,
            messageText: String,
            itemIndex: Int
        ): String {
            val rawKey = "FB|$notificationKey|$postTime|${groupName.trim()}|${sender.trim()}|${normalizeMessageText(messageText)}|$itemIndex"
            return sha256(rawKey)
        }

        fun anonymizeKey(notificationKey: String): String {
            return sha256(notificationKey).take(12)
        }

        private fun sha256(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
