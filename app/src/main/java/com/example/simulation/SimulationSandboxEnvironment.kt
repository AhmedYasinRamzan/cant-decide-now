package com.example.simulation

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.model.AcademicExtractionEngine
import com.example.data.model.LocalRuleBasedAcademicExtractor
import com.example.data.repository.NotificationRepository
import kotlinx.coroutines.flow.first
import java.time.ZoneId

/**
 * Isolated simulation sandbox backed by its own dedicated Room database and repository.
 * Uses explicit dependency injection and never references production singletons,
 * WhatsAppNotificationListenerService, or production SharedPreferences.
 */
class SimulationSandboxEnvironment(
    val database: AppDatabase,
    val repository: NotificationRepository,
    val databaseName: String
) {

    suspend fun resetSandbox() {
        database.withTransaction {
            database.academicItemSourceDao().deleteAll()
            database.academicItemDao().deleteAll()
            database.academicSourceRecordDao().deleteAll()
            database.capturedNotificationDao().deleteAll()
            database.discoveredGroupDao().deleteAll()
            database.diagnosticLogDao().deleteAll()
            database.captureStatsDao().reset()
        }
    }

    suspend fun executeScenario(scenario: SimulationScenario) {
        resetSandbox()
        for (group in scenario.selectedGroups) {
            repository.ensureGroupSelectedForMonitoring(group)
        }
        for (step in scenario.steps) {
            when (step) {
                is SimulationStep.PostNotification -> {
                    repository.recordPostedNotification(
                        payload = step.payload,
                        source = "simulation:${scenario.id}"
                    )
                }

                is SimulationStep.ManualEditItem -> {
                    val target = database.academicItemDao().observeAll().first()
                        .firstOrNull { it.title.contains(step.targetTitleContains, ignoreCase = true) }
                    if (target != null) {
                        repository.updateAcademicItemManual(
                            itemId = target.id,
                            title = step.newTitle,
                            dueDateLocal = step.newDueDateLocal,
                            dueTimeLocal = step.newDueTimeLocal,
                            updateDueDate = step.updateDueDate,
                            status = step.newStatus
                        )
                    }
                }

                is SimulationStep.ToggleCompleteItem -> {
                    val target = database.academicItemDao().observeAll().first()
                        .firstOrNull { it.title.contains(step.targetTitleContains, ignoreCase = true) }
                    if (target != null) {
                        repository.toggleAcademicItemCompleted(target.id)
                    }
                }

                is SimulationStep.DeleteItem -> {
                    val target = database.academicItemDao().observeAll().first()
                        .firstOrNull { it.title.contains(step.targetTitleContains, ignoreCase = true) }
                    if (target != null) {
                        repository.deleteAcademicItem(target.id)
                    }
                }

                is SimulationStep.ClearCapturedHistory -> {
                    repository.clearCapturedWhatsAppData()
                }
            }
        }
    }

    fun close() {
        database.close()
    }
}

object SimulationSandboxFactory {

    const val SANDBOX_DB_NAME: String = "larping101_simulation_sandbox.db"

    fun create(
        context: Context,
        extractionEngine: AcademicExtractionEngine = LocalRuleBasedAcademicExtractor(),
        defaultTimezoneId: String = ZoneId.systemDefault().id,
        allowMainThreadQueries: Boolean = false
    ): SimulationSandboxEnvironment {
        val builder = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            SANDBOX_DB_NAME
        )
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)

        if (allowMainThreadQueries) {
            builder.allowMainThreadQueries()
        }

        val sandboxDb = builder.build()
        val sandboxRepo = NotificationRepository(
            notificationDao = sandboxDb.capturedNotificationDao(),
            diagnosticLogDao = sandboxDb.diagnosticLogDao(),
            statsDao = sandboxDb.captureStatsDao(),
            discoveredGroupDao = sandboxDb.discoveredGroupDao(),
            runInTransaction = { block -> sandboxDb.withTransaction { block() } },
            whitelistDryRunStorage = null,
            enforceSelectedGroupFilter = true,
            academicItemDao = sandboxDb.academicItemDao(),
            academicSourceRecordDao = sandboxDb.academicSourceRecordDao(),
            academicItemSourceDao = sandboxDb.academicItemSourceDao(),
            academicExtractionEngine = extractionEngine,
            defaultTimezoneId = defaultTimezoneId
        )

        return SimulationSandboxEnvironment(
            database = sandboxDb,
            repository = sandboxRepo,
            databaseName = SANDBOX_DB_NAME
        )
    }
}
