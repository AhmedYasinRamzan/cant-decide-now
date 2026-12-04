package com.example.data.repository

import com.example.data.local.AcademicItemDao
import com.example.data.local.AcademicItemEntity
import com.example.data.local.AcademicItemSourceDao
import com.example.data.local.AcademicItemSourceEntity
import com.example.data.local.AcademicSourceRecordDao
import com.example.data.local.AcademicSourceRecordEntity
import com.example.data.local.CapturedNotificationEntity
import com.example.data.model.AcademicEditedFieldMask
import com.example.data.model.AcademicExtractionEngine
import com.example.data.model.AcademicExtractionInput
import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicReviewReason
import com.example.data.model.CaptureStatus
import com.example.data.model.ExtractedAcademicCandidate
import com.example.data.model.LocalRuleBasedAcademicExtractor
import com.example.data.model.SourceRelationType
import com.example.data.model.WhatsAppGroupWhitelist
import java.security.MessageDigest
import java.time.ZoneId
import java.util.Locale

data class AcademicProcessResult(
    val createdItemIds: List<Long> = emptyList(),
    val updatedItemIds: List<Long> = emptyList(),
    val corroboratedItemIds: List<Long> = emptyList(),
    val skippedAsNonAcademic: Boolean = false
) {
    val totalAffected: Int
        get() = createdItemIds.size + updatedItemIds.size + corroboratedItemIds.size
}

data class AcademicBackfillResult(
    val scannedNotifications: Int = 0,
    val eligibleNotifications: Int = 0,
    val skippedIneligible: Int = 0,
    val createdItems: Int = 0,
    val updatedItems: Int = 0,
    val corroboratedItems: Int = 0,
    val migratedCompletions: Int = 0
)

class AcademicTaskProcessor(
    private val academicItemDao: AcademicItemDao,
    private val academicSourceRecordDao: AcademicSourceRecordDao,
    private val academicItemSourceDao: AcademicItemSourceDao,
    private val engine: AcademicExtractionEngine = LocalRuleBasedAcademicExtractor()
) {

    suspend fun processCapturedNotification(
        entity: CapturedNotificationEntity,
        timezoneId: String = ZoneId.systemDefault().id,
        now: Long = System.currentTimeMillis()
    ): AcademicProcessResult {
        if (!isNotificationEligibleForAcademicProcessing(entity)) {
            return AcademicProcessResult(skippedAsNonAcademic = true)
        }

        val groupNormalized = WhatsAppGroupWhitelist.normalizeGroupTitle(entity.groupOrConversationName)
        if (groupNormalized.isEmpty()) {
            return AcademicProcessResult(skippedAsNonAcademic = true)
        }

        val input = AcademicExtractionInput(
            notificationId = entity.id.takeIf { it > 0L },
            notificationFingerprint = entity.fingerprint.takeIf { it.isNotBlank() },
            groupName = entity.groupOrConversationName,
            groupNormalizedName = groupNormalized,
            senderName = entity.senderName,
            messageText = entity.messageText,
            messageTimestamp = entity.notificationTimestamp,
            isTruncated = entity.isTruncated,
            captureStatus = entity.statusEnum(),
            category = entity.category,
            timezoneId = timezoneId
        )

        val extraction = engine.extract(input)
        if (extraction.candidates.isEmpty()) {
            return AcademicProcessResult(skippedAsNonAcademic = true)
        }

        val sourceRecordId = getOrCreateAuthoritativeSource(
            entity = entity,
            groupNormalized = groupNormalized,
            now = now
        )

        val createdIds = mutableListOf<Long>()
        val updatedIds = mutableListOf<Long>()
        val corroboratedIds = mutableListOf<Long>()

        for (candidate in extraction.candidates) {
            when (candidate.itemType) {
                AcademicItemType.DEADLINE_CHANGE -> {
                    handleDeadlineChange(
                        candidate = candidate,
                        entity = entity,
                        groupNormalized = groupNormalized,
                        sourceRecordId = sourceRecordId,
                        engineId = extraction.engineId,
                        timezoneId = timezoneId,
                        now = now,
                        createdIds = createdIds,
                        updatedIds = updatedIds
                    )
                }

                AcademicItemType.CANCELLATION -> {
                    handleCancellation(
                        candidate = candidate,
                        entity = entity,
                        groupNormalized = groupNormalized,
                        sourceRecordId = sourceRecordId,
                        engineId = extraction.engineId,
                        timezoneId = timezoneId,
                        now = now,
                        createdIds = createdIds,
                        updatedIds = updatedIds
                    )
                }

                AcademicItemType.RESOURCE -> {
                    handleResource(
                        candidate = candidate,
                        entity = entity,
                        groupNormalized = groupNormalized,
                        sourceRecordId = sourceRecordId,
                        engineId = extraction.engineId,
                        timezoneId = timezoneId,
                        now = now,
                        createdIds = createdIds,
                        updatedIds = updatedIds,
                        corroboratedIds = corroboratedIds
                    )
                }

                else -> {
                    handleStandardCandidate(
                        candidate = candidate,
                        entity = entity,
                        groupNormalized = groupNormalized,
                        sourceRecordId = sourceRecordId,
                        engineId = extraction.engineId,
                        timezoneId = timezoneId,
                        now = now,
                        createdIds = createdIds,
                        updatedIds = updatedIds,
                        corroboratedIds = corroboratedIds
                    )
                }
            }
        }

        return AcademicProcessResult(
            createdItemIds = createdIds,
            updatedItemIds = updatedIds,
            corroboratedItemIds = corroboratedIds,
            skippedAsNonAcademic = false
        )
    }

    suspend fun backfillEligibleNotifications(
        notificationsChronological: List<CapturedNotificationEntity>,
        selectedGroupNormalizedNames: Set<String>,
        legacyCompletedNotificationIds: Set<Long> = emptySet(),
        timezoneId: String = ZoneId.systemDefault().id,
        now: Long = System.currentTimeMillis()
    ): AcademicBackfillResult {
        var eligible = 0
        var skipped = 0
        var created = 0
        var updated = 0
        var corroborated = 0
        var migratedCompletions = 0

        for (entity in notificationsChronological) {
            val normalizedGroup = WhatsAppGroupWhitelist.normalizeGroupTitle(entity.groupOrConversationName)
            val isSelectedGroup = normalizedGroup.isNotEmpty() && normalizedGroup in selectedGroupNormalizedNames
            if (!isSelectedGroup || !isNotificationEligibleForAcademicProcessing(entity)) {
                skipped++
                continue
            }

            eligible++
            val result = processCapturedNotification(
                entity = entity,
                timezoneId = timezoneId,
                now = now
            )
            created += result.createdItemIds.size
            updated += result.updatedItemIds.size
            corroborated += result.corroboratedItemIds.size

            if (entity.id in legacyCompletedNotificationIds) {
                val targetIds = (result.createdItemIds + result.corroboratedItemIds).distinct()
                for (itemId in targetIds) {
                    val existing = academicItemDao.getById(itemId) ?: continue
                    if (existing.statusEnum() == AcademicItemStatus.ACTIVE && !existing.isUserEdited) {
                        val rows = academicItemDao.updateStatus(
                            id = itemId,
                            status = AcademicItemStatus.COMPLETED.name,
                            completedAt = now,
                            updatedAt = now,
                            isUserEdited = true,
                            editedMask = existing.userEditedFieldsMask or AcademicEditedFieldMask.STATUS
                        )
                        if (rows > 0) migratedCompletions++
                    }
                }
            }
        }

        return AcademicBackfillResult(
            scannedNotifications = notificationsChronological.size,
            eligibleNotifications = eligible,
            skippedIneligible = skipped,
            createdItems = created,
            updatedItems = updated,
            corroboratedItems = corroborated,
            migratedCompletions = migratedCompletions
        )
    }

    private suspend fun getOrCreateAuthoritativeSource(
        entity: CapturedNotificationEntity,
        groupNormalized: String,
        now: Long
    ): Long {
        val fp = entity.fingerprint.takeIf { it.isNotBlank() }
        if (fp != null) {
            academicSourceRecordDao.getByNotificationFingerprint(fp)?.let { return it.id }
        }
        val insertedId = academicSourceRecordDao.insertIgnore(
            AcademicSourceRecordEntity(
                notificationId = entity.id.takeIf { it > 0L },
                notificationFingerprint = fp,
                groupName = entity.groupOrConversationName,
                groupNormalizedName = groupNormalized,
                senderName = entity.senderName,
                messageText = entity.messageText,
                messageTimestamp = entity.notificationTimestamp,
                isTruncatedSource = entity.isTruncated,
                createdAt = now
            )
        )
        if (insertedId > 0L) return insertedId
        return fp?.let { academicSourceRecordDao.getByNotificationFingerprint(it)?.id }
            ?: error("Failed to resolve authoritative academic source record")
    }

    private suspend fun handleDeadlineChange(
        candidate: ExtractedAcademicCandidate,
        entity: CapturedNotificationEntity,
        groupNormalized: String,
        sourceRecordId: Long,
        engineId: String,
        timezoneId: String,
        now: Long,
        createdIds: MutableList<Long>,
        updatedIds: MutableList<Long>
    ) {
        val target = findUniqueFollowUpTarget(groupNormalized, candidate)
        if (target != null) {
            linkSource(target.id, sourceRecordId, SourceRelationType.DEADLINE_UPDATE, candidate.extractedSnippet, now)
            val canUpdateDue = (target.userEditedFieldsMask and AcademicEditedFieldMask.DUE_DATE) == 0 &&
                candidate.dateInfo.dueDateLocal != null
            val updatedEntity = if (canUpdateDue) {
                target.copy(
                    dueDateLocal = candidate.dateInfo.dueDateLocal,
                    dueTimeLocal = candidate.dateInfo.dueTimeLocal,
                    dueDateKind = candidate.dateInfo.dueDateKind.name,
                    dueTextRaw = candidate.dateInfo.dueTextRaw ?: target.dueTextRaw,
                    sourceTimezoneId = timezoneId,
                    needsReview = true,
                    reviewReason = AcademicReviewReason.UPDATED_FROM_FOLLOWUP.name,
                    updatedAt = now
                )
            } else {
                target.copy(
                    needsReview = true,
                    reviewReason = target.reviewReason ?: AcademicReviewReason.UPDATED_FROM_FOLLOWUP.name,
                    updatedAt = now
                )
            }
            academicItemDao.update(updatedEntity)
            updatedIds.add(target.id)
        } else {
            val standalone = candidate.copy(
                needsReview = true,
                reviewReason = if (entity.isTruncated) {
                    AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE
                } else {
                    AcademicReviewReason.AMBIGUOUS_UPDATE_TARGET
                }
            )
            upsertStandaloneItem(standalone, entity, groupNormalized, sourceRecordId, engineId, timezoneId, now, createdIds, mutableListOf())
        }
    }

    private suspend fun handleCancellation(
        candidate: ExtractedAcademicCandidate,
        entity: CapturedNotificationEntity,
        groupNormalized: String,
        sourceRecordId: Long,
        engineId: String,
        timezoneId: String,
        now: Long,
        createdIds: MutableList<Long>,
        updatedIds: MutableList<Long>
    ) {
        val target = findUniqueFollowUpTarget(groupNormalized, candidate)
        if (target != null) {
            linkSource(target.id, sourceRecordId, SourceRelationType.CANCELLATION, candidate.extractedSnippet, now)
            val canUpdateStatus = (target.userEditedFieldsMask and AcademicEditedFieldMask.STATUS) == 0
            val updatedEntity = if (canUpdateStatus) {
                target.copy(
                    status = AcademicItemStatus.CANCELLED.name,
                    needsReview = true,
                    reviewReason = AcademicReviewReason.UPDATED_FROM_FOLLOWUP.name,
                    updatedAt = now
                )
            } else {
                target.copy(
                    needsReview = true,
                    reviewReason = target.reviewReason ?: AcademicReviewReason.UPDATED_FROM_FOLLOWUP.name,
                    updatedAt = now
                )
            }
            academicItemDao.update(updatedEntity)
            updatedIds.add(target.id)
        } else {
            val standalone = candidate.copy(
                needsReview = true,
                reviewReason = if (entity.isTruncated) {
                    AcademicReviewReason.TRUNCATED_SOURCE_MESSAGE
                } else {
                    AcademicReviewReason.AMBIGUOUS_UPDATE_TARGET
                }
            )
            upsertStandaloneItem(standalone, entity, groupNormalized, sourceRecordId, engineId, timezoneId, now, createdIds, mutableListOf())
        }
    }

    private suspend fun handleResource(
        candidate: ExtractedAcademicCandidate,
        entity: CapturedNotificationEntity,
        groupNormalized: String,
        sourceRecordId: Long,
        engineId: String,
        timezoneId: String,
        now: Long,
        createdIds: MutableList<Long>,
        updatedIds: MutableList<Long>,
        corroboratedIds: MutableList<Long>
    ) {
        // If resource explicitly names an active deliverable anchor (e.g. "Rubric PDF for Assignment 4"), link it
        if (!candidate.anchorKey.isNullOrBlank()) {
            val target = findUniqueFollowUpTarget(groupNormalized, candidate)
            if (target != null) {
                linkSource(target.id, sourceRecordId, SourceRelationType.RESOURCE_LINK, candidate.extractedSnippet, now)
                updatedIds.add(target.id)
                return
            }
        }
        upsertStandaloneItem(candidate, entity, groupNormalized, sourceRecordId, engineId, timezoneId, now, createdIds, corroboratedIds)
    }

    private suspend fun handleStandardCandidate(
        candidate: ExtractedAcademicCandidate,
        entity: CapturedNotificationEntity,
        groupNormalized: String,
        sourceRecordId: Long,
        engineId: String,
        timezoneId: String,
        now: Long,
        createdIds: MutableList<Long>,
        updatedIds: MutableList<Long>,
        corroboratedIds: MutableList<Long>
    ) {
        val dedupKey = computeDedupKey(groupNormalized, candidate.dedupKeyHint)
        val existing = academicItemDao.getByDedupKey(dedupKey)
        if (existing != null) {
            linkSource(existing.id, sourceRecordId, SourceRelationType.CORROBORATION, candidate.extractedSnippet, now)
            // Conservatively fill missing due date if not user-edited
            val canFillDue = existing.dueDateLocal == null &&
                candidate.dateInfo.dueDateLocal != null &&
                (existing.userEditedFieldsMask and AcademicEditedFieldMask.DUE_DATE) == 0
            if (canFillDue) {
                academicItemDao.update(
                    existing.copy(
                        dueDateLocal = candidate.dateInfo.dueDateLocal,
                        dueTimeLocal = candidate.dateInfo.dueTimeLocal,
                        dueDateKind = candidate.dateInfo.dueDateKind.name,
                        dueTextRaw = candidate.dateInfo.dueTextRaw,
                        sourceTimezoneId = timezoneId,
                        needsReview = true,
                        reviewReason = AcademicReviewReason.UPDATED_FROM_FOLLOWUP.name,
                        updatedAt = now
                    )
                )
                updatedIds.add(existing.id)
            } else {
                corroboratedIds.add(existing.id)
            }
            return
        }

        upsertStandaloneItem(candidate, entity, groupNormalized, sourceRecordId, engineId, timezoneId, now, createdIds, corroboratedIds)
    }

    private suspend fun upsertStandaloneItem(
        candidate: ExtractedAcademicCandidate,
        entity: CapturedNotificationEntity,
        groupNormalized: String,
        sourceRecordId: Long,
        engineId: String,
        timezoneId: String,
        now: Long,
        createdIds: MutableList<Long>,
        corroboratedIds: MutableList<Long>
    ) {
        val dedupKey = computeDedupKey(groupNormalized, candidate.dedupKeyHint)
        val existing = academicItemDao.getByDedupKey(dedupKey)
        if (existing != null) {
            linkSource(existing.id, sourceRecordId, SourceRelationType.CORROBORATION, candidate.extractedSnippet, now)
            corroboratedIds.add(existing.id)
            return
        }

        val itemCreatedAt = entity.notificationTimestamp.takeIf { it > 0L } ?: now
        val newItem = AcademicItemEntity(
            dedupKey = dedupKey,
            originType = AcademicItemOrigin.WHATSAPP_EXTRACTED.name,
            primarySourceRecordId = sourceRecordId,
            itemType = candidate.itemType.name,
            isActionableTask = candidate.isActionableTask,
            title = candidate.title,
            details = candidate.details,
            courseOrGroupName = entity.groupOrConversationName,
            groupNormalizedName = groupNormalized,
            anchorKey = candidate.anchorKey,
            dueDateLocal = candidate.dateInfo.dueDateLocal,
            dueTimeLocal = candidate.dateInfo.dueTimeLocal,
            dueDateKind = candidate.dateInfo.dueDateKind.name,
            dueTextRaw = candidate.dateInfo.dueTextRaw,
            sourceTimezoneId = if (candidate.dateInfo.dueDateLocal != null) timezoneId else null,
            priority = candidate.priority.name,
            status = AcademicItemStatus.ACTIVE.name,
            completedAt = null,
            confidence = candidate.confidence.name,
            needsReview = candidate.needsReview,
            reviewReason = candidate.reviewReason?.name,
            isUserEdited = false,
            userEditedFieldsMask = AcademicEditedFieldMask.NONE,
            extractorId = engineId,
            createdAt = itemCreatedAt,
            updatedAt = itemCreatedAt
        )

        val insertedId = academicItemDao.insertIgnore(newItem)
        val resolvedId = if (insertedId > 0L) {
            createdIds.add(insertedId)
            insertedId
        } else {
            val raced = academicItemDao.getByDedupKey(dedupKey)?.id ?: return
            corroboratedIds.add(raced)
            raced
        }

        linkSource(
            academicItemId = resolvedId,
            sourceRecordId = sourceRecordId,
            relationType = if (insertedId > 0L) SourceRelationType.ORIGIN else SourceRelationType.CORROBORATION,
            snippet = candidate.extractedSnippet,
            now = now
        )
    }

    private suspend fun findUniqueFollowUpTarget(
        groupNormalized: String,
        candidate: ExtractedAcademicCandidate
    ): AcademicItemEntity? {
        val activeInGroup = if (candidate.targetItemTypeHint != null) {
            academicItemDao.getActiveByGroupAndType(groupNormalized, candidate.targetItemTypeHint.name)
        } else {
            academicItemDao.getActiveByGroup(groupNormalized).filter { it.isActionableTask }
        }
        if (activeInGroup.isEmpty()) return null

        val anchor = candidate.anchorKey?.trim()?.lowercase(Locale.ROOT)
        if (!anchor.isNullOrEmpty()) {
            val anchorMatches = activeInGroup.filter { item ->
                item.anchorKey?.trim()?.lowercase(Locale.ROOT) == anchor ||
                    item.title.lowercase(Locale.ROOT).contains(anchor)
            }
            if (anchorMatches.size == 1) return anchorMatches[0]
            if (anchorMatches.size > 1) return null
        }

        // Only match without an explicit anchor when there is a single unambiguous active task of that exact type
        if (candidate.targetItemTypeHint != null && activeInGroup.size == 1) {
            return activeInGroup[0]
        }
        return null
    }

    private suspend fun linkSource(
        academicItemId: Long,
        sourceRecordId: Long,
        relationType: SourceRelationType,
        snippet: String?,
        now: Long
    ) {
        academicItemSourceDao.insertIgnore(
            AcademicItemSourceEntity(
                academicItemId = academicItemId,
                sourceRecordId = sourceRecordId,
                relationType = relationType.name,
                extractedSnippet = snippet,
                linkedAt = now
            )
        )
    }

    companion object {
        private val ineligibleStatuses = setOf(
            CaptureStatus.SYSTEM_STATUS,
            CaptureStatus.EMPTY,
            CaptureStatus.HIDDEN_PREVIEW,
            CaptureStatus.UNSUPPORTED_FORMAT
        )

        private val ineligibleCategories = setOf(
            "call",
            "missed_call",
            "progress",
            "sys",
            "service",
            "status"
        )

        fun isNotificationEligibleForAcademicProcessing(entity: CapturedNotificationEntity): Boolean {
            if (!entity.isGroupConversation || entity.isGroupSummary) return false
            if (entity.statusEnum() in ineligibleStatuses) return false
            val cat = entity.category.trim().lowercase(Locale.ROOT)
            if (cat in ineligibleCategories) return false
            if (entity.messageText.isBlank()) return false
            return true
        }

        fun computeDedupKey(groupNormalized: String, dedupKeyHint: String): String {
            val raw = "ACAD|$groupNormalized|${dedupKeyHint.trim().lowercase(Locale.ROOT)}"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
