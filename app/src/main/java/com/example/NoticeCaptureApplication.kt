package com.example

import android.app.Application
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.ChecklistStorage
import com.example.data.local.SubjectStorage
import com.example.data.local.TaskCompletionStorage
import com.example.data.local.WhitelistDryRunStorage
import com.example.data.repository.NotificationRepository
import com.example.service.ListenerStateTracker

class NoticeCaptureApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    val whitelistDryRunStorage: WhitelistDryRunStorage by lazy { WhitelistDryRunStorage(this) }

    val repository: NotificationRepository by lazy {
        NotificationRepository(
            notificationDao = database.capturedNotificationDao(),
            diagnosticLogDao = database.diagnosticLogDao(),
            statsDao = database.captureStatsDao(),
            discoveredGroupDao = database.discoveredGroupDao(),
            runInTransaction = { block -> database.withTransaction { block() } },
            whitelistDryRunStorage = whitelistDryRunStorage,
            enforceSelectedGroupFilter = true,
            academicItemDao = database.academicItemDao(),
            academicSourceRecordDao = database.academicSourceRecordDao(),
            academicItemSourceDao = database.academicItemSourceDao()
        )
    }

    val listenerStateTracker: ListenerStateTracker by lazy { ListenerStateTracker() }

    val checklistStorage: ChecklistStorage by lazy { ChecklistStorage(this) }

    val subjectStorage: SubjectStorage by lazy { SubjectStorage(this) }

    val taskCompletionStorage: TaskCompletionStorage by lazy { TaskCompletionStorage(this) }
}
