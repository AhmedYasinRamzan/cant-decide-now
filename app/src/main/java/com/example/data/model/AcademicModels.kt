package com.example.data.model

enum class AcademicItemType(
    val singularLabel: String,
    val pluralLabel: String,
    val isActionableByDefault: Boolean
) {
    ASSIGNMENT("Assignment", "Assignments", true),
    QUIZ("Quiz", "Quizzes", true),
    EXAM("Exam", "Exams", true),
    PRESENTATION("Presentation", "Presentations", true),
    PROJECT("Project", "Projects", true),
    ANNOUNCEMENT("Announcement", "Announcements", false),
    RESOURCE("Resource", "Resources", false),
    CANCELLATION("Cancellation", "Cancellations", false),
    DEADLINE_CHANGE("Deadline Change", "Deadline Changes", false)
}

enum class AcademicItemOrigin {
    WHATSAPP_EXTRACTED,
    USER_MANUAL
}

enum class AcademicItemStatus {
    ACTIVE,
    COMPLETED,
    CANCELLED,
    DISMISSED
}

enum class AcademicPriority {
    HIGH,
    MEDIUM,
    LOW
}

enum class AcademicConfidence {
    HIGH,
    MEDIUM,
    LOW
}

enum class DueDateKind {
    NONE,
    DATE_ONLY,
    DATE_AND_TIME,
    AMBIGUOUS_TEXT_ONLY
}

enum class AcademicReviewReason {
    MISSING_DUE_DATE,
    AMBIGUOUS_WEEKDAY,
    AMBIGUOUS_RELATIVE_DATE,
    TRUNCATED_SOURCE_MESSAGE,
    AMBIGUOUS_UPDATE_TARGET,
    UNCERTAIN_CLASSIFICATION,
    UPDATED_FROM_FOLLOWUP
}

enum class SourceRelationType {
    ORIGIN,
    CORROBORATION,
    DEADLINE_UPDATE,
    CANCELLATION,
    INSTRUCTION_UPDATE,
    RESOURCE_LINK
}

object AcademicEditedFieldMask {
    const val NONE: Int = 0
    const val TITLE: Int = 1 shl 0
    const val DETAILS: Int = 1 shl 1
    const val ITEM_TYPE: Int = 1 shl 2
    const val ACTIONABLE: Int = 1 shl 3
    const val DUE_DATE: Int = 1 shl 4
    const val PRIORITY: Int = 1 shl 5
    const val STATUS: Int = 1 shl 6
    const val COURSE: Int = 1 shl 7
}
