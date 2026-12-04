package com.example.service

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.NoticeCaptureApplication
import com.example.data.model.DiagnosticLevel
import com.example.data.repository.NotificationRepository
import com.example.diagnostics.DiagnosticSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

class WhatsAppNotificationListenerService : NotificationListenerService() {

    private sealed class ListenerEvent {
        data class Connected(val activeWhatsApps: List<StatusBarNotification>) : ListenerEvent()
        data class Disconnected(val permissionGranted: Boolean) : ListenerEvent()
        data class Posted(val sbn: StatusBarNotification) : ListenerEvent()
        data class Removed(val notificationKey: String, val reasonLabel: String) : ListenerEvent()
        data class Flush(val ack: CompletableDeferred<Unit>) : ListenerEvent()
    }

    private data class ActiveShadeMeta(
        val groupKey: String?,
        val isGroupSummary: Boolean
    )

    internal var workerDispatcher: CoroutineDispatcher = Dispatchers.IO
    internal var activeNotificationsProvider: () -> Array<StatusBarNotification>? = { activeNotifications }

    private val serviceJob = SupervisorJob()
    private val serviceScope by lazy { CoroutineScope(serviceJob + workerDispatcher) }
    private val eventChannel = Channel<ListenerEvent>(Channel.UNLIMITED)
    private val activeShadeItems = mutableMapOf<String, ActiveShadeMeta>()

    @Volatile
    private var consumerJob: Job? = null

    @Volatile
    private var isShuttingDown = false

    private val app: NoticeCaptureApplication?
        get() = applicationContext as? NoticeCaptureApplication

    override fun onCreate() {
        super.onCreate()
        isShuttingDown = false
        ensureConsumerStarted()
    }

    private fun ensureConsumerStarted() {
        if (isShuttingDown || consumerJob?.isActive == true) return
        synchronized(this) {
            if (!isShuttingDown && consumerJob?.isActive != true) {
                consumerJob = serviceScope.launch {
                    for (event in eventChannel) {
                        try {
                            processEvent(event)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (err: Exception) {
                            Log.e(
                                TAG,
                                "Listener consumer caught error event=${event.javaClass.simpleName} error=${err.javaClass.simpleName}"
                            )
                        } finally {
                            if (event is ListenerEvent.Flush && !event.ack.isCompleted) {
                                event.ack.complete(Unit)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "NotificationListenerService connected")

        val application = app ?: return
        val activeWhatsApp = runCatching {
            activeNotificationsProvider()?.filter { WhatsAppNotificationExtractor.isWhatsAppNotification(it) }.orEmpty()
        }.getOrElse { emptyList() }

        application.listenerStateTracker.onServiceConnected(this, activeWhatsApp.size)
        enqueueEvent(ListenerEvent.Connected(activeWhatsApp))
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "NotificationListenerService disconnected")

        val application = app ?: return
        application.listenerStateTracker.onServiceDisconnected(this)
        val granted = ListenerStateTracker.isNotificationAccessGranted(this)
        enqueueEvent(ListenerEvent.Disconnected(granted))

        if (granted) {
            runCatching {
                requestRebind(ComponentName(this, WhatsAppNotificationListenerService::class.java))
            }.onFailure { err ->
                Log.e(TAG, "requestRebind failed: ${err.javaClass.simpleName}")
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (!WhatsAppNotificationExtractor.isWhatsAppNotification(sbn)) {
            return
        }
        val targetSbn = sbn ?: return
        enqueueEvent(ListenerEvent.Posted(targetSbn))
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int
    ) {
        if (!WhatsAppNotificationExtractor.isWhatsAppNotification(sbn)) {
            return
        }
        val targetSbn = sbn ?: return
        val reasonLabel = mapRemovalReason(reason)
        enqueueEvent(ListenerEvent.Removed(targetSbn.key, reasonLabel))
    }

    override fun onDestroy() {
        super.onDestroy()
        isShuttingDown = true
        eventChannel.close()
        val activeJob = consumerJob
        if (activeJob != null) {
            activeJob.invokeOnCompletion { serviceJob.cancel() }
        } else {
            serviceJob.cancel()
        }
        app?.listenerStateTracker?.onServiceDisconnected(this)
        Log.i(TAG, "NotificationListenerService destroyed")
    }

    private fun enqueueEvent(event: ListenerEvent) {
        if (isShuttingDown) return
        ensureConsumerStarted()
        val result = eventChannel.trySend(event)
        if (result.isFailure) {
            Log.w(
                TAG,
                "Failed to enqueue listener event type=${event.javaClass.simpleName} error=${result.exceptionOrNull()?.javaClass?.simpleName ?: "ChannelClosed"}"
            )
        }
    }

    internal suspend fun awaitQueuedEventsForTesting() {
        ensureConsumerStarted()
        val ack = CompletableDeferred<Unit>()
        val result = eventChannel.trySend(ListenerEvent.Flush(ack))
        if (result.isSuccess) {
            ack.await()
        } else {
            consumerJob?.join()
        }
    }

    private suspend fun processEvent(event: ListenerEvent) {
        val application = app ?: run {
            if (event is ListenerEvent.Flush) event.ack.complete(Unit)
            return
        }

        when (event) {
            is ListenerEvent.Connected -> {
                activeShadeItems.clear()
                event.activeWhatsApps.forEach { sbn ->
                    val isSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                    activeShadeItems[sbn.key] = ActiveShadeMeta(sbn.groupKey, isSummary)
                }
                application.listenerStateTracker.updateActiveWhatsAppCount(activeShadeItems.size)

                runCatching {
                    application.repository.addDiagnosticLog(
                        DiagnosticLevel.INFO,
                        "ListenerService",
                        "Service connected. Active com.whatsapp notifications in shade: ${event.activeWhatsApps.size}"
                    )
                }

                val payloads = event.activeWhatsApps.mapNotNull { sbn ->
                    runCatching {
                        val hasSiblingChildren = hasSiblingChildrenInShade(sbn)
                        WhatsAppNotificationExtractor.extract(sbn, hasSiblingChildNotifications = hasSiblingChildren)
                    }.onFailure { err ->
                        runCatching {
                            application.repository.addDiagnosticLog(
                                DiagnosticLevel.ERROR,
                                "Extractor",
                                "Failed extracting active notification on bind: pkg=${sbn.packageName} notifId=${sbn.id} error=${err.javaClass.simpleName}"
                            )
                        }
                    }.getOrNull()
                }
                runCatching {
                    application.repository.syncActiveNotifications(payloads)
                }.onFailure { err ->
                    val errName = DiagnosticSanitizer.sanitizeThrowable(err)
                    Log.e(TAG, "Database sync failed error=$errName")
                    runCatching {
                        application.repository.addDiagnosticLog(
                            DiagnosticLevel.ERROR,
                            "Database",
                            "Database sync failed op=syncActiveNotifications error=$errName"
                        )
                    }
                }
            }

            is ListenerEvent.Disconnected -> {
                activeShadeItems.clear()
                application.listenerStateTracker.updateActiveWhatsAppCount(0)
                runCatching {
                    application.repository.addDiagnosticLog(
                        DiagnosticLevel.WARN,
                        "ListenerService",
                        if (event.permissionGranted) {
                            "Service disconnected; requesting Android rebind"
                        } else {
                            "Service disconnected; Notification Access is disabled"
                        }
                    )
                }
            }

            is ListenerEvent.Posted -> {
                val sbn = event.sbn
                val isSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                val keyHash = NotificationRepository.anonymizeKey(sbn.key)
                activeShadeItems[sbn.key] = ActiveShadeMeta(sbn.groupKey, isSummary)
                application.listenerStateTracker.updateActiveWhatsAppCount(activeShadeItems.size)

                runCatching {
                    application.repository.addDiagnosticLog(
                        DiagnosticLevel.INFO,
                        "ListenerService",
                        "Notification received pkg=${sbn.packageName} notifId=${sbn.id} keyHash=$keyHash summary=$isSummary"
                    )
                }

                val payload = runCatching {
                    val hasSiblingChildren = isSummary && hasSiblingChildrenInShade(sbn)
                    WhatsAppNotificationExtractor.extract(
                        sbn = sbn,
                        hasSiblingChildNotifications = hasSiblingChildren
                    )
                }.getOrElse { err ->
                    val errName = DiagnosticSanitizer.sanitizeThrowable(err)
                    Log.e(TAG, "Extraction error pkg=${sbn.packageName} notifId=${sbn.id} error=$errName")
                    runCatching {
                        application.repository.addDiagnosticLog(
                            DiagnosticLevel.ERROR,
                            "Extractor",
                            "Extraction failed pkg=${sbn.packageName} notifId=${sbn.id} keyHash=$keyHash error=$errName"
                        )
                    }
                    null
                }

                if (payload != null) {
                    runCatching {
                        application.repository.recordPostedNotification(payload, source = "onNotificationPosted")
                    }.onFailure { err ->
                        val errName = DiagnosticSanitizer.sanitizeThrowable(err)
                        Log.e(TAG, "Database write error pkg=${sbn.packageName} notifId=${sbn.id} error=$errName")
                        runCatching {
                            application.repository.addDiagnosticLog(
                                DiagnosticLevel.ERROR,
                                "Database",
                                "Database write failed op=recordPostedNotification notifId=${sbn.id} keyHash=$keyHash error=$errName"
                            )
                        }
                    }
                }
            }

            is ListenerEvent.Removed -> {
                activeShadeItems.remove(event.notificationKey)
                application.listenerStateTracker.updateActiveWhatsAppCount(activeShadeItems.size)
                runCatching {
                    application.repository.markNotificationRemoved(event.notificationKey, event.reasonLabel)
                }.onFailure { err ->
                    val errName = DiagnosticSanitizer.sanitizeThrowable(err)
                    Log.e(TAG, "Database removal error error=$errName")
                    runCatching {
                        application.repository.addDiagnosticLog(
                            DiagnosticLevel.ERROR,
                            "Database",
                            "Database write failed op=markNotificationRemoved keyHash=${NotificationRepository.anonymizeKey(event.notificationKey)} error=$errName"
                        )
                    }
                }
            }

            is ListenerEvent.Flush -> {
                event.ack.complete(Unit)
            }
        }
    }

    private fun hasSiblingChildrenInShade(summarySbn: StatusBarNotification): Boolean {
        val targetGroupKey = summarySbn.groupKey
        return activeShadeItems.any { (key, meta) ->
            key != summarySbn.key &&
                !meta.isGroupSummary &&
                (targetGroupKey == null || meta.groupKey == targetGroupKey)
        }
    }

    private fun mapRemovalReason(reason: Int): String = when (reason) {
        REASON_CLICK -> "USER_CLICKED_NOTIFICATION"
        REASON_CANCEL -> "USER_DISMISSED"
        REASON_CANCEL_ALL -> "USER_CLEARED_ALL"
        REASON_ERROR -> "SYSTEM_ERROR"
        REASON_PACKAGE_CHANGED -> "PACKAGE_CHANGED"
        REASON_USER_STOPPED -> "USER_STOPPED"
        REASON_PACKAGE_BANNED -> "PACKAGE_BANNED"
        REASON_APP_CANCEL -> "WHATSAPP_CANCELED"
        REASON_APP_CANCEL_ALL -> "WHATSAPP_CLEARED_ALL"
        REASON_LISTENER_CANCEL -> "LISTENER_CANCELED"
        REASON_LISTENER_CANCEL_ALL -> "LISTENER_CANCELED_ALL"
        REASON_GROUP_SUMMARY_CANCELED -> "GROUP_SUMMARY_CANCELED"
        REASON_GROUP_OPTIMIZATION -> "GROUP_OPTIMIZATION"
        REASON_TIMEOUT -> "TIMEOUT"
        else -> "REASON_CODE_$reason"
    }

    companion object {
        private const val TAG = "WhatsAppListenerSvc"
    }
}
