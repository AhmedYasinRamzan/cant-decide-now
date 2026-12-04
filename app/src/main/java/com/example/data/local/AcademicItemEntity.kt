package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.AcademicConfidence
import com.example.data.model.AcademicEditedFieldMask
import com.example.data.model.AcademicItemOrigin
import com.example.data.model.AcademicItemStatus
import com.example.data.model.AcademicItemType
import com.example.data.model.AcademicPriority
import com.example.data.model.AcademicReviewReason
import com.example.data.model.DueDateKind

@Entity(
    tableName = "academic_items",
    foreignKeys = [
        ForeignKey(
            entity = AcademicSourceRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["primarySourceRecordId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["dedupKey"], unique = true),
        Index(value = ["primarySourceRecordId"]),
        Index(value = ["status"]),
        Index(value = ["isActionableTask"]),
        Index(value = ["dueDateLocal"]),
        Index(value = ["groupNormalizedName"]),
        Index(value = ["needsReview"])
    ]
)
data class AcademicItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dedupKey: String,
    val originType: String = AcademicItemOrigin.WHATSAPP_EXTRACTED.name,
    val primarySourceRecordId: Long? = null,
    val itemType: String,
    val isActionableTask: Boolean,
    val title: String,
    val details: String? = null,
    val courseOrGroupName: String,
    val groupNormalizedName: String,
    val anchorKey: String? = null,
    val dueDateLocal: String? = null,
    val dueTimeLocal: String? = null,
    val dueDateKind: String = DueDateKind.NONE.name,
    val dueTextRaw: String? = null,
    val sourceTimezoneId: String? = null,
    val priority: String = AcademicPriority.MEDIUM.name,
    val status: String = AcademicItemStatus.ACTIVE.name,
    val completedAt: Long? = null,
    val confidence: String = AcademicConfidence.MEDIUM.name,
    val needsReview: Boolean = false,
    val reviewReason: String? = null,
    val isUserEdited: Boolean = false,
    val userEditedFieldsMask: Int = AcademicEditedFieldMask.NONE,
    val extractorId: String = "local_rules_v1",
    val createdAt: Long,
    val updatedAt: Long
) {
    fun itemTypeEnum(): AcademicItemType =
        runCatching { AcademicItemType.valueOf(itemType) }.getOrDefault(AcademicItemType.ANNOUNCEMENT)

    fun originTypeEnum(): AcademicItemOrigin =
        runCatching { AcademicItemOrigin.valueOf(originType) }.getOrDefault(AcademicItemOrigin.WHATSAPP_EXTRACTED)

    fun statusEnum(): AcademicItemStatus =
        runCatching { AcademicItemStatus.valueOf(status) }.getOrDefault(AcademicItemStatus.ACTIVE)

    fun priorityEnum(): AcademicPriority =
        runCatching { AcademicPriority.valueOf(priority) }.getOrDefault(AcademicPriority.MEDIUM)

    fun confidenceEnum(): AcademicConfidence =
        runCatching { AcademicConfidence.valueOf(confidence) }.getOrDefault(AcademicConfidence.MEDIUM)

    fun dueDateKindEnum(): DueDateKind =
        runCatching { DueDateKind.valueOf(dueDateKind) }.getOrDefault(DueDateKind.NONE)

    fun reviewReasonEnum(): AcademicReviewReason? =
        reviewReason?.let { raw -> runCatching { AcademicReviewReason.valueOf(raw) }.getOrNull() }
}
