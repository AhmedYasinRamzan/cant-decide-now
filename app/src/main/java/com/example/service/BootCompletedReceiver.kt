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
                } catch (err: Exception) {
                    Log.w(TAG, "Failed to record boot diagnostic event: ${err.javaClass.simpleName}")
                } finally {
                    pendingResult.finish()
                }
            }
        }

        if (granted) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(context, WhatsAppNotificationListenerService::class.java)
                )
            }.onFailure { err ->
                Log.w(TAG, "requestRebind failed: ${err.javaClass.simpleName}")
            }
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
