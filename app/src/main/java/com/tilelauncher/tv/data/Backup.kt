package com.tilelauncher.tv.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Layout backup: the whole config is one JSON document, so export is "write it to a file"
 * and import is "parse it back". Both directions keep every page, tile, ticker source,
 * bottom-bar slot and widget script.
 */
object Backup {

    fun exportToFile(context: Context, config: LauncherConfig): File {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "tile-tv-backup-$stamp.json")
        file.writeText(config.toJson().toString(2))
        return file
    }

    fun parse(json: String): LauncherConfig? = runCatching {
        LauncherConfig.fromJson(JSONObject(json.trim()))
    }.getOrNull()

    fun summary(config: LauncherConfig): String =
        "${config.pages} page(s) · ${config.tiles.size} tiles · " +
            "${config.banner.sources.size} ticker sources · " +
            "${config.bottomBar.slots.size} bottom slots"
}
