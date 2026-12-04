package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.SourceRelationType

@Entity(
    tableName = "academic_item_sources",
    foreignKeys = [
        ForeignKey(
            entity = AcademicItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["academicItemId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AcademicSourceRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceRecordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["academicItemId", "sourceRecordId", "relationType"], unique = true),
        Index(value = ["academicItemId"]),
        Index(value = ["sourceRecordId"])
    ]
)
data class AcademicItemSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val academicItemId: Long,
    val sourceRecordId: Long,
    val relationType: String = SourceRelationType.ORIGIN.name,
    val extractedSnippet: String? = null,
    val linkedAt: Long
) {
    fun relationTypeEnum(): SourceRelationType =
        runCatching { SourceRelationType.valueOf(relationType) }.getOrDefault(SourceRelationType.ORIGIN)
}
