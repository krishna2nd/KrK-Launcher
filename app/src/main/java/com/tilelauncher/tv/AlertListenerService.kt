package com.tilelauncher.tv

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.tilelauncher.tv.data.AlertItem
import com.tilelauncher.tv.data.Alerts

/**
 * Optional notification access, granted by the user in Settings → Notification access.
 * Every active notification is mirrored into [Alerts] so the status bar can show a count
 * and an alert panel; notifications can be dismissed from the panel too.
 */
class AlertListenerService : NotificationListenerService() {

    private val main = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        Alerts.dismissNotification = { key -> runCatching { cancelNotification(key) } }
        refresh()
    }

    override fun onDestroy() {
        Alerts.dismissNotification = null
        super.onDestroy()
    }

    override fun onListenerConnected() = refresh()

    override fun onListenerDisconnected() = Unit

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val alerts = active.mapNotNull { it.toAlert() }
        // Binder callbacks arrive off the main thread; publish where Compose reads state.
        main.post { Alerts.publish(alerts) }
    }

    private fun StatusBarNotification.toAlert(): AlertItem? {
        val notification: Notification = notification ?: return null
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null
        val extras = notification.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (
            extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            )?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return null
        val label = runCatching {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
        return AlertItem(
            key = key ?: "$packageName:$id",
            packageName = packageName,
            app = label,
            title = title,
            text = text,
            time = postTime,
            ongoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        )
    }
}
