package com.tilelauncher.tv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One notification the launcher shows in the alert panel. */
data class AlertItem(
    val key: String,
    val packageName: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val ongoing: Boolean
)

/**
 * Bridge between [com.tilelauncher.tv.AlertListenerService] and the Compose status bar.
 * The service pushes the current notifications in; the panel can dismiss them again
 * through the listener instance.
 */
object Alerts {

    var items by mutableStateOf<List<AlertItem>>(emptyList())
        private set

    /** Set by the running listener service so the panel can dismiss notifications. */
    internal var dismissNotification: ((String) -> Unit)? = null

    fun publish(list: List<AlertItem>) {
        items = list.sortedByDescending { it.time }
    }

    fun dismiss(key: String) {
        runCatching { dismissNotification?.invoke(key) }
        items = items.filterNot { it.key == key }
    }

    fun dismissAll() {
        items.forEach { item -> runCatching { dismissNotification?.invoke(item.key) } }
        items = emptyList()
    }
}
