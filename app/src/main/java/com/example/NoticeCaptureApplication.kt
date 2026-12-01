package com.example

import android.app.Application
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.ChecklistStorage
import com.example.data.local.SubjectStorage
import com.example.data.repository.NotificationRepository
import com.example.service.ListenerStateTracker

class NoticeCaptureApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    val repository: NotificationRepository by lazy {
        NotificationRepository(
            notificationDao = database.capturedNotificationDao(),
            diagnosticLogDao = database.diagnosticLogDao(),
            statsDao = database.captureStatsDao(),
            runInTransaction = { block -> database.withTransaction { block() } }
        )
    }

    val listenerStateTracker: ListenerStateTracker by lazy { ListenerStateTracker() }

    val checklistStorage: ChecklistStorage by lazy { ChecklistStorage(this) }

    val subjectStorage: SubjectStorage by lazy { SubjectStorage(this) }
}
