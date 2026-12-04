package com.example.data.model

import com.example.data.local.CapturedNotificationEntity

enum class AcademicCategory(val pluralLabel: String, val singularLabel: String) {
    ASSIGNMENT("Assignments", "Assignment"),
    QUIZ("Quizzes", "Quiz"),
    EXAM("Exams", "Exam"),
    PRESENTATION("Presentations", "Presentation"),
    OTHER("Other", "Notice")
}

data class AcademicTaskItem(
    val notificationId: Long,
    val category: AcademicCategory,
    val title: String,
    val courseOrGroup: String,
    val senderName: String,
    val timestamp: Long,
    val priorityLabel: String,
    val isUrgent: Boolean,
    val isCompleted: Boolean
)

object AcademicClassifier {

    private val examKeywords = listOf(
        "midterm", "mid term", "mid-term", "final exam", "finals", "exam", "viva", "practical exam", "datesheet", "date sheet"
    )
    private val quizKeywords = listOf(
        "quiz", "pop quiz", "mcq", "class test", "surprise test"
    )
    private val presentationKeywords = listOf(
        "presentation", "present ", "slides", "ppt", "seminar", "demo day", "project defense"
    )
    private val assignmentKeywords = listOf(
        "assignment", "homework", "hw ", "submission", "submit", "deadline", "lab report", "lab task", "project report", "upload"
    )
    private val urgentKeywords = listOf(
        "today", "tomorrow", "tonight", "urgent", "extended", "last date", "due ", "deadline"
    )

    fun classify(entity: CapturedNotificationEntity): AcademicCategory {
        val haystack = "${entity.groupOrConversationName} ${entity.messageText}".lowercase()
        return when {
            examKeywords.any { haystack.contains(it) } -> AcademicCategory.EXAM
            quizKeywords.any { haystack.contains(it) } -> AcademicCategory.QUIZ
            presentationKeywords.any { haystack.contains(it) } -> AcademicCategory.PRESENTATION
            assignmentKeywords.any { haystack.contains(it) } -> AcademicCategory.ASSIGNMENT
            else -> AcademicCategory.OTHER
        }
    }

    fun extractAcademicTasks(
        notifications: List<CapturedNotificationEntity>,
        completedIds: Set<Long>
    ): List<AcademicTaskItem> {
        return notifications.mapNotNull { entity ->
            val category = classify(entity)
            if (category == AcademicCategory.OTHER) return@mapNotNull null

            val lowerText = entity.messageText.lowercase()
            val isUrgent = urgentKeywords.any { lowerText.contains(it) } || category == AcademicCategory.EXAM
            val priority = if (isUrgent || category == AcademicCategory.EXAM || category == AcademicCategory.ASSIGNMENT) {
                "High"
            } else {
                "Medium"
            }
            val firstSentence = entity.messageText
                .lineSequence()
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.take(84)
                ?: category.singularLabel

            AcademicTaskItem(
                notificationId = entity.id,
                category = category,
                title = firstSentence,
                courseOrGroup = entity.groupOrConversationName,
                senderName = entity.senderName,
                timestamp = entity.notificationTimestamp,
                priorityLabel = priority,
                isUrgent = isUrgent,
                isCompleted = completedIds.contains(entity.id)
            )
        }
    }
}
