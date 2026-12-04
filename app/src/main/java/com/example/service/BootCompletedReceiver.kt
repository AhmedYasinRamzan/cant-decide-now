package com.example.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.util.Log
import com.example.NoticeCaptureApplication
import com.example.data.model.DiagnosticLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val granted = ListenerStateTracker.isNotificationAccessGranted(context)
        Log.i(TAG, "Received $action; permissionGranted=$granted")

        val rebindFailure = if (granted) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(context, WhatsAppNotificationListenerService::class.java)
                )
            }.exceptionOrNull()
        } else {
            null
        }
        if (rebindFailure != null) {
            Log.w(TAG, "requestRebind failed: ${rebindFailure.javaClass.simpleName}")
        }

        val app = context.applicationContext as? NoticeCaptureApplication
        if (app != null) {
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    app.repository.addDiagnosticLog(
                        DiagnosticLevel.INFO,
                        "BootReceiver",
                        "Event $action received. NotificationAccess=$granted"
                    )
                    if (rebindFailure != null) {
                        app.repository.addDiagnosticLog(
                            DiagnosticLevel.WARN,
                            "BootReceiver",
                            "Boot rebind request failed error=${rebindFailure.javaClass.simpleName}"
                        )
                    }
                } catch (err: Exception) {
                    Log.w(TAG, "Failed to record boot diagnostic event: ${err.javaClass.simpleName}")
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
