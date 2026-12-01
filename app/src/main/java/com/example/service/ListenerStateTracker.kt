package com.example.service

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.example.data.model.ListenerStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ListenerStateTracker {

    private val _status = MutableStateFlow(ListenerStatus())
    val status: StateFlow<ListenerStatus> = _status.asStateFlow()

    fun refreshPermissionState(context: Context) {
        val granted = isNotificationAccessGranted(context)
        _status.update { current ->
            if (granted) {
                current.copy(isPermissionGranted = true)
            } else {
                current.copy(
                    isPermissionGranted = false,
                    isServiceConnected = false,
                    activeWhatsAppNotifications = 0
                )
            }
        }
    }

    fun onServiceConnected(context: Context, activeWhatsAppCount: Int) {
        val granted = isNotificationAccessGranted(context)
        _status.update {
            it.copy(
                isPermissionGranted = granted,
                isServiceConnected = true,
                connectedAt = System.currentTimeMillis(),
                activeWhatsAppNotifications = activeWhatsAppCount
            )
        }
    }

    fun onServiceDisconnected(context: Context) {
        _status.update {
            it.copy(
                isPermissionGranted = isNotificationAccessGranted(context),
                isServiceConnected = false,
                disconnectedAt = System.currentTimeMillis(),
                activeWhatsAppNotifications = 0
            )
        }
    }

    fun updateActiveWhatsAppCount(count: Int) {
        _status.update { it.copy(activeWhatsAppNotifications = count) }
    }

    companion object {
        fun isNotificationAccessGranted(context: Context): Boolean {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            if (enabledPackages.contains(context.packageName)) return true

            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, WhatsAppNotificationListenerService::class.java)
            return flat.split(":").any {
                ComponentName.unflattenFromString(it) == component
            }
        }
    }
}
