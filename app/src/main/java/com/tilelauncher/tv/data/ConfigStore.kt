package com.tilelauncher.tv.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** Persists the whole home-screen layout as JSON so every edit survives a reboot. */
class ConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences("tile_tv_config", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<LauncherConfig> = _state.asStateFlow()

    private fun load(): LauncherConfig {
        val raw = prefs.getString(KEY, null) ?: return LauncherConfig()
        return runCatching { LauncherConfig.fromJson(JSONObject(raw)) }
            .getOrElse { LauncherConfig() }
    }

    fun save(config: LauncherConfig) {
        _state.value = config
        prefs.edit().putString(KEY, config.toJson().toString()).apply()
    }

    fun update(block: (LauncherConfig) -> LauncherConfig) {
        save(block(_state.value))
    }

    private companion object {
        const val KEY = "layout_v1"
    }
}
