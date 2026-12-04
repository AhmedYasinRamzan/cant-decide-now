package com.example.data.repository

import android.util.Log
import com.example.data.local.AcademicItemDao
import com.example.data.local.AcademicItemEntity
import com.example.data.local.AcademicItemSourceDao
import com.example.data.local.AcademicLinkedSourceRow
import com.example.data.local.AcademicSourceRecordDao
import com.example.data.local.CaptureStatsDao
import com.example.data.local.CaptureStatsEntity
import com.example.data.local.CapturedNotificationDao
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.DiagnosticLogDao
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.DiscoveredGroupDao
import com.example.data.local.DiscoveredGroupEntity
import com.example.data.local.WhitelistDryRunStorage
import com.example.data.model.AcademicConfidence
import com.example.data.model.AcademicEditedFieldMask
import com.example.data.model.AcademicExtractionEngine
import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicPriority
import com.example.data.model.CaptureStatus
import com.example.data.model.DiagnosticLevel
import com.example.data.model.DueDateKind
import com.example.data.model.ExtractedMessageItem
import com.example.data.model.ExtractedNotificationPayload
import com.example.data.model.GroupDiscoveryCandidate
import com.example.data.model.GroupDiscoveryRejectionReason
import com.example.data.model.GroupDiscoveryResult
import com.example.data.model.LocalRuleBasedAcademicExtractor
import com.example.data.model.WhatsAppGroupDiscovery
import com.example.data.model.WhatsAppGroupWhitelist
import com.example.data.model.WhitelistDryRunEvaluation
import com.example.data.model.WhitelistDryRunOutcome
import com.example.data.model.WhitelistDryRunSummary
import com.example.diagnostics.DiagnosticAppInfo
import com.example.diagnostics.DiagnosticExportPayload
import com.example.diagnostics.DiagnosticSanitizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.time.ZoneId
import kotlin.math.abs

class NotificationRepository(
    private val notificationDao: CapturedNotificationDao,
    private val diagnosticLogDao: DiagnosticLogDao,
    private val statsDao: CaptureStatsDao,
    private val discoveredGroupDao: DiscoveredGroupDao? = null,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { it() },
    private val whitelistDryRunStorage: WhitelistDryRunStorage? = null,
    private val enforceSelectedGroupFilter: Boolean = false,
    private val academicItemDao: AcademicItemDao? = null,
    private val academicSourceRecordDao: AcademicSourceRecordDao? = null,
    private val academicItemSourceDao: AcademicItemSourceDao? = null,
    private val academicExtractionEngine: AcademicExtractionEngine = LocalRuleBasedAcademicExtractor(),
    private val defaultTimezoneId: String = ZoneId.systemDefault().id
) {
    private val writeMutex = Mutex()

    private val academicProcessor: AcademicTaskProcessor? =
        if (academicItemDao != null && academicSourceRecordDao != null && academicItemSourceDao != null) {
            AcademicTaskProcessor(
                academicItemDao = academicItemDao,
                academicSourceRecordDao = academicSourceRecordDao,
                academicItemSourceDao = academicItemSourceDao,
                engine = academicExtractionEngine
            )
        } else {
            null
        }

    val capturedNotifications: Flow<List<CapturedNotificationEntity>> = notificationDao.observeAll()
    val uniqueMessageCount: Flow<Int> = notificationDao.observeUniqueCount()
    val diagnosticLogs: Flow<List<DiagnosticLogEntity>> = diagnosticLogDao.observeRecent()
    val captureStats: Flow<CaptureStatsEntity> = statsDao.observeStats().map { it ?: CaptureStatsEntity() }
    val discoveredGroups: Flow<List<DiscoveredGroupEntity>> =
        discoveredGroupDao?.observeAll() ?: flowOf(emptyList())
    val selectedGroupCount: Flow<Int> =
        discoveredGroupDao?.observeSelectedCount() ?: flowOf(0)
    val discoveredGroupCount: Flow<Int> =
        discoveredGroupDao?.observeTotalCount() ?: flowOf(0)
    val academicItems: Flow<List<AcademicItemEntity>> =
        academicItemDao?.observeAll() ?: flowOf(emptyList())
    val actionableAcademicTasks: Flow<List<AcademicItemEntity>> =
        academicItemDao?.observeActionableTasks() ?: flowOf(emptyList())
    val informationalAcademicItems: Flow<List<AcademicItemEntity>> =
        academicItemDao?.observeInformationalItems() ?: flowOf(emptyList())
    val needsReviewAcademicCount: Flow<Int> =
        academicItemDao?.observeNeedsReviewCount() ?: flowOf(0)

    fun observeAcademicItemById(id: Long): Flow<AcademicItemEntity?> =
        academicItemDao?.observeById(id) ?: flowOf(null)

    fun observeSourcesForAcademicItem(itemId: Long): Flow<List<AcademicLinkedSourceRow>> =
        academicItemSourceDao?.observeSourcesForItem(itemId) ?: flowOf(emptyList())

    val statusBreakdown: Flow<Map<CaptureStatus, Int>> = notificationDao.observeStatusBreakdown().map { rows ->
        val rawMap = rows.associate { it.captureStatus to it.count }
        CaptureStatus.entries.associateWith { status -> rawMap[status.name] ?: 0 }
    }

    val categoryBreakdown: Flow<Map<String, Int>> = notificationDao.observeCategoryBreakdown().map { rows ->
        rows.associate { it.category to it.count }
    }

    val whitelistDryRunSummary: Flow<WhitelistDryRunSummary> =
        whitelistDryRunStorage?.summary ?: flowOf(WhitelistDryRunSummary())

    fun observeNotificationById(id: Long): Flow<CapturedNotificationEntity?> =
        notificationDao.observeById(id)

    suspend fun recordPostedNotification(
        payload: ExtractedNotificationPayload,
        source: String = "onNotificationPosted"
    ) {
        val dryRunEval = WhatsAppGroupWhitelist.evaluateDryRun(payload)
        val discoveryResult = WhatsAppGroupDiscovery.evaluateCandidate(payload)
        var newlyPersistedEntities: List<CapturedNotificationEntity> = emptyList()
        writeMutex.withLock {
            try {
                runInTransaction {
                    val dryRunSuffix = formatDryRunLogSuffix(dryRunEval)
                    val now = System.currentTimeMillis()
                    if (payload.shouldSkipAsRedundantSummary) {
                        addDiagnosticLogInternal(
                            DiagnosticLevel.INFO,
                            "CaptureRepo",
                            "[$source] pkg=${payload.packageName} notifId=${payload.notificationId} keyHash=${anonymizeKey(payload.notificationKey)} strategy=${payload.extractionStrategy} status=${payload.captureStatus.name} outcome=SKIPPED_UMBRELLA_SUMMARY $dryRunSuffix"
                        )
                        return@runInTransaction
                    }

                    val isGroupSelected = when (discoveryResult) {
                        is GroupDiscoveryResult.Discovered -> {
                            recordGroupDiscoveryLocked(
                                candidate = discoveryResult.candidate,
                                source = source,
                                now = now
                            )
                        }
                        is GroupDiscoveryResult.Rejected -> false
                    }

                    if (enforceSelectedGroupFilter) {
                        val shouldIgnore = discoveryResult !is GroupDiscoveryResult.Discovered || !isGroupSelected
                        if (shouldIgnore) {
                            val filterOutcome = when (discoveryResult) {
                                is GroupDiscoveryResult.Discovered ->
                                    "DISCOVERED_GROUP_UNSELECTED groupHash=${WhatsAppGroupWhitelist.anonymizeIdentifier(discoveryResult.candidate.normalizedName)}"
                                is GroupDiscoveryResult.Rejected -> when (discoveryResult.reason) {
                                    GroupDiscoveryRejectionReason.MISSING_EXPLICIT_GROUP_METADATA -> "IGNORED_PERSONAL_OR_DIRECT"
                                    GroupDiscoveryRejectionReason.SUMMARY_NOTIFICATION -> "IGNORED_SUMMARY"
                                    GroupDiscoveryRejectionReason.CALL_NOTIFICATION -> "IGNORED_CALL"
                                    GroupDiscoveryRejectionReason.NON_CONVERSATION_STATUS -> "IGNORED_NON_CONVERSATION"
                                    GroupDiscoveryRejectionReason.GENERIC_OR_BLANK_TITLE -> "IGNORED_GENERIC_TITLE"
                                }
                            }
                            addDiagnosticLogInternal(
                                DiagnosticLevel.INFO,
                                "GroupFilter",
                                "[$source] pkg=${payload.packageName} notifId=${payload.notificationId} keyHash=${anonymizeKey(payload.notificationKey)} status=${payload.captureStatus.name} outcome=$filterOutcome $dryRunSuffix"
                            )
                            return@runInTransaction
                        }
                    }

                    val result = persistPayloadLocked(payload)
                    newlyPersistedEntities = result.insertedEntities
                    val currentStats = statsDao.getStats() ?: CaptureStatsEntity()
                    val resolvedStatus = resolveStatus(payload, result.keyWasActive)
                    val outcome = when {
                        result.insertedCount > 0 && result.duplicateCount > 0 -> "MIXED"
                        result.insertedCount > 0 && result.keyWasActive -> "UPDATED"
                        result.insertedCount > 0 -> "INSERTED"
                        result.duplicateCount > 0 -> "DUPLICATE_FILTERED"
                        else -> "NO_CHANGE"
                    }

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
                        resolvedStatus == CaptureStatus.EMPTY ||
                        resolvedStatus == CaptureStatus.UNSUPPORTED_FORMAT
                    ) {
                        DiagnosticLevel.WARN
                    } else {
                        DiagnosticLevel.INFO
                    }
                    val summaryMsg = buildString {
                        append("[$source] pkg=${payload.packageName} notifId=${payload.notificationId} ")
                        append("keyHash=${anonymizeKey(payload.notificationKey)} ")
                        append("strategy=${payload.extractionStrategy} status=${resolvedStatus.name} outcome=$outcome ")
                        append("items=${result.totalItems} inserted=${result.insertedCount} dupes=${result.duplicateCount} ")
                        append("summary=${payload.isGroupSummary} hidden=${payload.isHiddenPreview} truncated=${payload.isTruncated} ")
                        append(dryRunSuffix)
                    }
                    addDiagnosticLogInternal(level, "CaptureRepo", summaryMsg)
                }
                whitelistDryRunStorage?.recordEvaluation(dryRunEval, isSync = false)
                if (newlyPersistedEntities.isNotEmpty()) {
                    processAcademicEntitiesSafelyLocked(newlyPersistedEntities, source)
                }
            } catch (err: Exception) {
                Log.e("MyUniGroups/Database", "Transaction failed op=recordPostedNotification error=${DiagnosticSanitizer.sanitizeThrowable(err)}")
                throw err
            }
        }
    }

    suspend fun syncActiveNotifications(payloads: List<ExtractedNotificationPayload>) {
        val dryRunEvaluations = payloads.map { WhatsAppGroupWhitelist.evaluateDryRun(it) }
        val discoveryEvaluations = payloads.map { WhatsAppGroupDiscovery.evaluateCandidate(it) }
        val newlyPersistedEntities = mutableListOf<CapturedNotificationEntity>()
        writeMutex.withLock {
            runInTransaction {
                val now = System.currentTimeMillis()
                var totalInserted = 0
                var totalAlreadySynced = 0
                var skippedSummaries = 0
                var ignoredUnselectedGroups = 0
                var ignoredPersonalOrOther = 0
                var discoveredGroupsEvaluated = 0

                payloads.forEachIndexed { index, payload ->
                    if (payload.shouldSkipAsRedundantSummary) {
                        skippedSummaries++
                    } else {
                        val discoveryResult = discoveryEvaluations[index]
                        val isGroupSelected = when (discoveryResult) {
                            is GroupDiscoveryResult.Discovered -> {
                                discoveredGroupsEvaluated++
                                recordGroupDiscoveryLocked(
                                    candidate = discoveryResult.candidate,
                                    source = "syncActiveNotifications",
                                    now = now
                                )
                            }
                            is GroupDiscoveryResult.Rejected -> false
                        }

                        val shouldPersist = !enforceSelectedGroupFilter ||
                            (discoveryResult is GroupDiscoveryResult.Discovered && isGroupSelected)

                        if (shouldPersist) {
                            val result = persistPayloadLocked(payload, isSync = true)
                            newlyPersistedEntities.addAll(result.insertedEntities)
                            totalInserted += result.insertedCount
                            totalAlreadySynced += result.duplicateCount
                        } else if (discoveryResult is GroupDiscoveryResult.Discovered) {
                            ignoredUnselectedGroups++
                        } else {
                            ignoredPersonalOrOther++
                        }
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

                val matchedCount = dryRunEvaluations.count { it.outcome == WhitelistDryRunOutcome.MATCHED_APPROVED_GROUP }
                val nonWhitelistGroupCount = dryRunEvaluations.count { it.outcome == WhitelistDryRunOutcome.REJECTED_NON_WHITELISTED_GROUP }
                val directChatCount = dryRunEvaluations.count { it.outcome == WhitelistDryRunOutcome.REJECTED_DIRECT_OR_PERSONAL_CHAT }
                val summaryOutcomeCount = dryRunEvaluations.count { it.outcome == WhitelistDryRunOutcome.SKIPPED_UMBRELLA_OR_SUMMARY }
                val otherOutcomeCount = dryRunEvaluations.count { it.outcome == WhitelistDryRunOutcome.IGNORED_NON_CONVERSATION }

                addDiagnosticLogInternal(
                    DiagnosticLevel.INFO,
                    "ListenerSync",
                    "Synced active notifications: payloads=${payloads.size}, missedInserted=$totalInserted, alreadyPresent=$totalAlreadySynced, skippedSummaries=$skippedSummaries, " +
                        "discoveredGroups=$discoveredGroupsEvaluated, ignoredUnselectedGroups=$ignoredUnselectedGroups, ignoredOther=$ignoredPersonalOrOther, " +
                        "dryRunMatched=$matchedCount, dryRunNonWhitelistGrp=$nonWhitelistGroupCount, dryRunDirect=$directChatCount, dryRunSummary=$summaryOutcomeCount, dryRunOther=$otherOutcomeCount"
                )
            }
            whitelistDryRunStorage?.recordBatch(dryRunEvaluations, isSync = true)
            if (newlyPersistedEntities.isNotEmpty()) {
                processAcademicEntitiesSafelyLocked(newlyPersistedEntities, "syncActiveNotifications")
            }
        }
    }

    private suspend fun recordGroupDiscoveryLocked(
        candidate: GroupDiscoveryCandidate,
        source: String,
        now: Long
    ): Boolean {
        val dao = discoveredGroupDao ?: return false
        val existing = dao.getByNormalizedName(candidate.normalizedName)
        return if (existing == null) {
            dao.insertIgnore(
                DiscoveredGroupEntity(
                    normalizedName = candidate.normalizedName,
                    displayName = candidate.displayName,
                    isSelected = false,
                    firstDiscoveredAt = now,
                    lastSeenAt = now,
                    seenNotificationCount = 1,
                    shortcutIdHash = candidate.shortcutIdHash,
                    tagHash = candidate.tagHash,
                    lastDiscoverySource = source
                )
            )
            false
        } else {
            dao.touchDiscoveredGroup(
                normalizedName = candidate.normalizedName,
                displayName = candidate.displayName,
                lastSeenAt = now,
                shortcutIdHash = candidate.shortcutIdHash,
                tagHash = candidate.tagHash,
                source = source
            )
            existing.isSelected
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
        val insertedEntities = mutableListOf<CapturedNotificationEntity>()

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
                    insertedEntities.add(entity.copy(id = rowId))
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
                            insertedEntities.add(entity.copy(id = rowId))
                        }
                    }
                }
            }
        }

        return PersistResult(
            totalItems = itemsToPersist.size,
            insertedCount = insertedCount,
            duplicateCount = duplicateCount,
            keyWasActive = keyWasActive,
            insertedEntities = insertedEntities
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
        val safeTag = DiagnosticSanitizer.sanitizeTag(tag)
        val safeMessage = DiagnosticSanitizer.sanitizeText(message)
        when (level) {
            DiagnosticLevel.INFO -> Log.i("MyUniGroups/$safeTag", safeMessage)
            DiagnosticLevel.WARN -> Log.w("MyUniGroups/$safeTag", safeMessage)
            DiagnosticLevel.ERROR -> Log.e("MyUniGroups/$safeTag", safeMessage)
        }
        diagnosticLogDao.insert(
            DiagnosticLogEntity(
                timestamp = System.currentTimeMillis(),
                level = level.name,
                tag = safeTag,
                message = safeMessage
            )
        )
        diagnosticLogDao.trimOld()
    }

    suspend fun checkDatabaseHealth(): String {
        return runCatching {
            val stored = notificationDao.getUniqueCount()
            val logs = diagnosticLogDao.getCount()
            val groups = discoveredGroupDao?.getTotalCount() ?: 0
            val selected = discoveredGroupDao?.getSelectedCount() ?: 0
            val academicCount = academicItemDao?.getCount() ?: 0
            statsDao.getStats()
            "Healthy · SQLite WAL ($stored stored, $selected/$groups groups, $academicCount academic, $logs logs)"
        }.getOrElse { err ->
            "Error (${DiagnosticSanitizer.sanitizeThrowable(err)})"
        }
    }

    suspend fun buildDiagnosticExportPayload(
        appInfoProvider: (databaseStatus: String) -> DiagnosticAppInfo
    ): DiagnosticExportPayload {
        val dbHealth = checkDatabaseHealth()
        val stats = statsDao.getStats() ?: CaptureStatsEntity()
        val uniqueCount = notificationDao.getUniqueCount()
        val rawStatuses = notificationDao.getStatusBreakdown().associate { it.captureStatus to it.count }
        val statusCounts = CaptureStatus.entries.associateWith { status -> rawStatuses[status.name] ?: 0 }
        val categoryCounts = notificationDao.getCategoryBreakdown().associate { it.category to it.count }
        val logs = diagnosticLogDao.getRecentSnapshot().map { DiagnosticSanitizer.sanitizeLogEntry(it) }
        val totalGroups = discoveredGroupDao?.getTotalCount() ?: 0
        val selectedGroups = discoveredGroupDao?.getSelectedCount() ?: 0

        return DiagnosticExportPayload(
            appInfo = appInfoProvider(dbHealth),
            captureStats = stats,
            uniqueStoredNotifications = uniqueCount,
            statusCounts = statusCounts,
            categoryCounts = categoryCounts,
            diagnosticLogs = logs,
            whitelistDryRunSummary = whitelistDryRunStorage?.snapshot() ?: WhitelistDryRunSummary(),
            discoveredGroupCount = totalGroups,
            selectedGroupCount = selectedGroups
        )
    }

    suspend fun setGroupSelected(groupId: Long, selected: Boolean) {
        val dao = discoveredGroupDao ?: return
        writeMutex.withLock {
            runInTransaction {
                val updated = dao.setSelectedById(groupId, selected)
                addDiagnosticLogInternal(
                    DiagnosticLevel.INFO,
                    "GroupSelection",
                    "Updated monitored group selection groupId=$groupId selected=$selected rows=$updated"
                )
            }
        }
    }

    suspend fun ensureGroupSelectedForMonitoring(
        displayName: String,
        shortcutIdHash: String? = null,
        tagHash: String? = null
    ) {
        val dao = discoveredGroupDao ?: return
        val cleanDisplay = WhatsAppGroupDiscovery.sanitizeDisplayName(displayName)
        val normalized = WhatsAppGroupWhitelist.normalizeGroupTitle(cleanDisplay)
        if (cleanDisplay.isEmpty() || normalized.isEmpty()) return
        writeMutex.withLock {
            runInTransaction {
                val now = System.currentTimeMillis()
                val existing = dao.getByNormalizedName(normalized)
                if (existing == null) {
                    dao.insertIgnore(
                        DiscoveredGroupEntity(
                            normalizedName = normalized,
                            displayName = cleanDisplay,
                            isSelected = true,
                            firstDiscoveredAt = now,
                            lastSeenAt = now,
                            seenNotificationCount = 0,
                            shortcutIdHash = shortcutIdHash,
                            tagHash = tagHash,
                            lastDiscoverySource = "manualOrTestSelection"
                        )
                    )
                } else if (!existing.isSelected) {
                    dao.setSelectedById(existing.id, true)
                }
            }
        }
    }

    suspend fun clearDiscoveredGroups() {
        val dao = discoveredGroupDao ?: return
        writeMutex.withLock {
            dao.deleteAll()
        }
    }

    suspend fun deleteNotificationById(id: Long) {
        writeMutex.withLock {
            notificationDao.deleteById(id)
        }
    }

    suspend fun clearAllCapturedData() {
        clearCapturedWhatsAppData()
    }

    /**
     * Clears captured WhatsApp notification history, diagnostic logs, counters, and dry-run stats
     * while preserving discovered groups and all academic items (manual and extracted) along with
     * their authoritative source records.
     */
    suspend fun clearCapturedWhatsAppData() {
        writeMutex.withLock {
            runInTransaction {
                academicSourceRecordDao?.detachFromCapturedNotifications()
                notificationDao.deleteAll()
                diagnosticLogDao.deleteAll()
                statsDao.reset()
            }
            whitelistDryRunStorage?.clearAll()
        }
    }

    /**
     * Explicitly destructive operation that deletes all academic items, source links, and
     * authoritative source records. Preserves discovered groups, captured notification history,
     * and diagnostic logs.
     */
    suspend fun clearAllAcademicData() {
        val itemDao = academicItemDao ?: return
        val sourceDao = academicSourceRecordDao ?: return
        val linkDao = academicItemSourceDao ?: return
        writeMutex.withLock {
            runInTransaction {
                linkDao.deleteAll()
                itemDao.deleteAll()
                sourceDao.deleteAll()
                addDiagnosticLogInternal(
                    DiagnosticLevel.INFO,
                    "AcademicRepo",
                    "Cleared all academic items and source records via explicit destructive action"
                )
            }
        }
    }

    suspend fun runHistoricalAcademicBackfill(
        legacyCompletedNotificationIds: Set<Long> = emptySet(),
        timezoneId: String = ZoneId.systemDefault().id
    ): AcademicBackfillResult {
        val processor = academicProcessor ?: return AcademicBackfillResult()
        val gDao = discoveredGroupDao ?: return AcademicBackfillResult()
        return writeMutex.withLock {
            var result = AcademicBackfillResult()
            runInTransaction {
                val selectedNormalized = gDao.getSelected()
                    .map { it.normalizedName }
                    .filter { it.isNotBlank() }
                    .toSet()
                val chronological = notificationDao.getAllChronological()
                result = processor.backfillEligibleNotifications(
                    notificationsChronological = chronological,
                    selectedGroupNormalizedNames = selectedNormalized,
                    legacyCompletedNotificationIds = legacyCompletedNotificationIds,
                    timezoneId = timezoneId
                )
                addDiagnosticLogInternal(
                    DiagnosticLevel.INFO,
                    "AcademicBackfill",
                    "Backfill finished scanned=${result.scannedNotifications} eligible=${result.eligibleNotifications} " +
                        "skipped=${result.skippedIneligible} created=${result.createdItems} updated=${result.updatedItems} " +
                        "corroborated=${result.corroboratedItems} migratedDone=${result.migratedCompletions}"
                )
            }
            result
        }
    }

    suspend fun toggleAcademicItemCompleted(itemId: Long) {
        val itemDao = academicItemDao ?: return
        writeMutex.withLock {
            runInTransaction {
                val existing = itemDao.getById(itemId) ?: return@runInTransaction
                val now = System.currentTimeMillis()
                val nextStatus = if (existing.statusEnum() == AcademicItemStatus.COMPLETED) {
                    AcademicItemStatus.ACTIVE
                } else {
                    AcademicItemStatus.COMPLETED
                }
                val completedAt = if (nextStatus == AcademicItemStatus.COMPLETED) now else null
                itemDao.updateStatus(
                    id = itemId,
                    status = nextStatus.name,
                    completedAt = completedAt,
                    updatedAt = now,
                    isUserEdited = true,
                    editedMask = existing.userEditedFieldsMask or AcademicEditedFieldMask.STATUS
                )
            }
        }
    }

    suspend fun markAcademicItemReviewed(itemId: Long) {
        val itemDao = academicItemDao ?: return
        writeMutex.withLock {
            itemDao.markReviewed(itemId, System.currentTimeMillis())
        }
    }

    suspend fun createManualAcademicItem(
        title: String,
        itemType: AcademicItemType,
        courseOrGroupName: String = "Manual",
        details: String? = null,
        dueDateLocal: String? = null,
        dueTimeLocal: String? = null,
        dueDateKind: DueDateKind = when {
            dueDateLocal != null && dueTimeLocal != null -> DueDateKind.DATE_AND_TIME
            dueDateLocal != null -> DueDateKind.DATE_ONLY
            else -> DueDateKind.NONE
        },
        priority: AcademicPriority = AcademicPriority.MEDIUM,
        isActionableTask: Boolean = itemType.isActionableByDefault
    ): Long {
        val itemDao = academicItemDao ?: return -1L
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return -1L
        val now = System.currentTimeMillis()
        val cleanCourse = courseOrGroupName.trim().ifEmpty { "Manual" }
        val normalizedCourse = WhatsAppGroupWhitelist.normalizeGroupTitle(cleanCourse).ifEmpty { "manual" }
        val manualDedupKey = sha256("MANUAL|$normalizedCourse|$cleanTitle|$now")
        return writeMutex.withLock {
            itemDao.insertIgnore(
                AcademicItemEntity(
                    dedupKey = manualDedupKey,
                    originType = AcademicItemOrigin.USER_MANUAL.name,
                    primarySourceRecordId = null,
                    itemType = itemType.name,
                    isActionableTask = isActionableTask,
                    title = cleanTitle,
                    details = details?.trim()?.takeIf { it.isNotEmpty() },
                    courseOrGroupName = cleanCourse,
                    groupNormalizedName = normalizedCourse,
                    dueDateLocal = dueDateLocal,
                    dueTimeLocal = dueTimeLocal,
                    dueDateKind = dueDateKind.name,
                    priority = priority.name,
                    status = AcademicItemStatus.ACTIVE.name,
                    confidence = AcademicConfidence.HIGH.name,
                    needsReview = false,
                    reviewReason = null,
                    isUserEdited = true,
                    userEditedFieldsMask = AcademicEditedFieldMask.TITLE or
                        AcademicEditedFieldMask.ITEM_TYPE or
                        AcademicEditedFieldMask.DUE_DATE or
                        AcademicEditedFieldMask.PRIORITY or
                        AcademicEditedFieldMask.STATUS or
                        AcademicEditedFieldMask.COURSE,
                    extractorId = "user_manual",
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun updateAcademicItemManual(
        itemId: Long,
        title: String? = null,
        details: String? = null,
        updateDetails: Boolean = false,
        itemType: AcademicItemType? = null,
        isActionableTask: Boolean? = null,
        dueDateLocal: String? = null,
        dueTimeLocal: String? = null,
        dueDateKind: DueDateKind? = null,
        updateDueDate: Boolean = false,
        priority: AcademicPriority? = null,
        status: AcademicItemStatus? = null,
        courseOrGroupName: String? = null
    ) {
        val itemDao = academicItemDao ?: return
        writeMutex.withLock {
            runInTransaction {
                val existing = itemDao.getById(itemId) ?: return@runInTransaction
                val now = System.currentTimeMillis()
                var mask = existing.userEditedFieldsMask

                val nextTitle = title?.trim()?.takeIf { it.isNotEmpty() }?.also {
                    mask = mask or AcademicEditedFieldMask.TITLE
                } ?: existing.title

                val nextDetails = if (updateDetails) {
                    mask = mask or AcademicEditedFieldMask.DETAILS
                    details?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    existing.details
                }

                val nextType = itemType?.also {
                    mask = mask or AcademicEditedFieldMask.ITEM_TYPE
                }?.name ?: existing.itemType

                val nextActionable = isActionableTask?.also {
                    mask = mask or AcademicEditedFieldMask.ACTIONABLE
                } ?: existing.isActionableTask

                val nextDueDate = if (updateDueDate) {
                    mask = mask or AcademicEditedFieldMask.DUE_DATE
                    dueDateLocal
                } else {
                    existing.dueDateLocal
                }
                val nextDueTime = if (updateDueDate) dueTimeLocal else existing.dueTimeLocal
                val nextDueKind = if (updateDueDate) {
                    (dueDateKind ?: when {
                        dueDateLocal != null && dueTimeLocal != null -> DueDateKind.DATE_AND_TIME
                        dueDateLocal != null -> DueDateKind.DATE_ONLY
                        else -> DueDateKind.NONE
                    }).name
                } else {
                    existing.dueDateKind
                }

                val nextPriority = priority?.also {
                    mask = mask or AcademicEditedFieldMask.PRIORITY
                }?.name ?: existing.priority

                val nextStatus = status?.also {
                    mask = mask or AcademicEditedFieldMask.STATUS
                }?.name ?: existing.status

                val nextCompletedAt = when (status) {
                    AcademicItemStatus.COMPLETED -> existing.completedAt ?: now
                    null -> existing.completedAt
                    else -> null
                }

                val nextCourse = courseOrGroupName?.trim()?.takeIf { it.isNotEmpty() }?.also {
                    mask = mask or AcademicEditedFieldMask.COURSE
                } ?: existing.courseOrGroupName

                val nextGroupNormalized = if (courseOrGroupName != null) {
                    WhatsAppGroupWhitelist.normalizeGroupTitle(nextCourse).ifEmpty { existing.groupNormalizedName }
                } else {
                    existing.groupNormalizedName
                }

                itemDao.update(
                    existing.copy(
                        title = nextTitle,
                        details = nextDetails,
                        itemType = nextType,
                        isActionableTask = nextActionable,
                        dueDateLocal = nextDueDate,
                        dueTimeLocal = nextDueTime,
                        dueDateKind = nextDueKind,
                        priority = nextPriority,
                        status = nextStatus,
                        completedAt = nextCompletedAt,
                        courseOrGroupName = nextCourse,
                        groupNormalizedName = nextGroupNormalized,
                        needsReview = false,
                        reviewReason = null,
                        isUserEdited = true,
                        userEditedFieldsMask = mask,
                        updatedAt = now
                    )
                )
            }
        }
    }

    suspend fun deleteAcademicItem(itemId: Long): Int {
        val itemDao = academicItemDao ?: return 0
        return writeMutex.withLock {
            itemDao.deleteItemAndCleanupOrphans(itemId)
        }
    }

    private suspend fun processAcademicEntitiesSafelyLocked(
        entities: List<CapturedNotificationEntity>,
        source: String
    ) {
        val processor = academicProcessor ?: return
        runCatching {
            var created = 0
            var updated = 0
            var corroborated = 0
            runInTransaction {
                for (entity in entities) {
                    val res = processor.processCapturedNotification(entity, timezoneId = defaultTimezoneId)
                    created += res.createdItemIds.size
                    updated += res.updatedItemIds.size
                    corroborated += res.corroboratedItemIds.size
                }
            }
            if (created > 0 || updated > 0 || corroborated > 0) {
                addDiagnosticLogInternal(
                    DiagnosticLevel.INFO,
                    "AcademicProcessor",
                    "[$source] processed=${entities.size} created=$created updated=$updated corroborated=$corroborated"
                )
            }
        }.onFailure { err ->
            val errName = DiagnosticSanitizer.sanitizeThrowable(err)
            Log.w("MyUniGroups/Academic", "Academic extraction skipped due to error=$errName")
            runCatching {
                addDiagnosticLogInternal(
                    DiagnosticLevel.WARN,
                    "AcademicProcessor",
                    "[$source] Academic extraction failed safely error=$errName"
                )
            }
        }
    }

    suspend fun clearDiagnosticLogs() {
        writeMutex.withLock {
            diagnosticLogDao.deleteAll()
        }
    }

    suspend fun resetWhitelistDryRunStats() {
        writeMutex.withLock {
            whitelistDryRunStorage?.clearAll()
        }
    }

    private fun formatDryRunLogSuffix(eval: WhitelistDryRunEvaluation): String {
        val slotLabel = eval.titleMatch.entry?.let { "G${it.slot}" } ?: "none"
        val shortcutHash = eval.shortcutIdHash ?: "none"
        val tagHash = eval.tagHash ?: "none"
        return "dryRun=${eval.outcome.name} slot=$slotLabel match=${eval.titleMatch.matchKind.name} " +
            "msGrp=${eval.messagingStyleIsGroupConversation} extraGrp=${eval.extraIsGroupConversation} " +
            "shortcutHash=$shortcutHash tagHash=$tagHash"
    }

    private data class PersistResult(
        val totalItems: Int,
        val insertedCount: Int,
        val duplicateCount: Int,
        val keyWasActive: Boolean,
        val insertedEntities: List<CapturedNotificationEntity> = emptyList()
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
