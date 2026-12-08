package com.tilelauncher.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Widget packs let you author HTML/JS on a PC and push it to the TV:
 *
 * ```json
 * { "widgets": [ { "title": "Crypto", "span": 2, "html": "<!doctype html>..." } ] }
 * ```
 *
 * Host that file anywhere (gist, your own server) and paste the URL in
 * Customize -> Widgets -> Import.
 */
object WidgetImport {

    fun parse(json: String): List<Tile> {
        val trimmed = json.trim()
        val array: JSONArray = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            JSONObject(trimmed).optJSONArray("widgets") ?: JSONArray()
        }
        return (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val html = obj.optString("html")
            if (html.isBlank()) return@mapNotNull null
            Tile.web(
                label = obj.optString("title", "Widget").ifBlank { "Widget" },
                html = html,
                span = obj.optInt("span", 2).coerceIn(1, 3)
            )
        }
    }

    suspend fun fetch(url: String): List<Tile> = withContext(Dispatchers.IO) {
        parse(HttpClient().get(url))
    }
}
