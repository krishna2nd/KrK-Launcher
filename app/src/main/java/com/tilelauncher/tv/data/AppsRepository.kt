package com.tilelauncher.tv.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Installed launchable apps plus icon/launch helpers. */
class AppsRepository(private val context: Context) {

    data class AppEntry(val packageName: String, val label: String)

    private val pm: PackageManager = context.packageManager
    private val iconCache = HashMap<String, ImageBitmap>()
    private val bannerCache = HashMap<String, ImageBitmap?>()
    private val customIconCache = HashMap<String, ImageBitmap?>()

    fun loadApps(): List<AppEntry> {
        val found = LinkedHashMap<String, String>()
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            @Suppress("DEPRECATION")
            val infos = pm.queryIntentActivities(intent, 0)
            for (info in infos) {
                val pkg = info.activityInfo.packageName
                if (pkg == context.packageName) continue
                val label = info.loadLabel(pm).toString().ifBlank { pkg }
                found.putIfAbsent(pkg, label)
            }
        }
        return found.map { (pkg, label) -> AppEntry(pkg, label) }
            .sortedBy { it.label.lowercase() }
    }

    fun labelOf(packageName: String, fallback: String = ""): String =
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString() }
            .getOrDefault(fallback.ifEmpty { packageName.substringAfterLast('.') })

    fun icon(packageName: String): ImageBitmap? {
        iconCache[packageName]?.let { return it }
        val bitmap = runCatching {
            pm.getApplicationIcon(packageName).toBitmap(144, 144).asImageBitmap()
        }.getOrNull() ?: return null
        iconCache[packageName] = bitmap
        return bitmap
    }

    /**
     * TV banner (320×180) for the All Apps grid, when the app ships one.
     * Null means "use the icon" — phone-only apps have no banner.
     */
    fun banner(packageName: String): ImageBitmap? {
        if (bannerCache.containsKey(packageName)) return bannerCache[packageName]
        val bitmap = runCatching {
            @Suppress("DEPRECATION")
            val info = pm.getApplicationInfo(packageName, 0)
            if (info.banner == 0) return@runCatching null
            pm.getDrawable(packageName, info.banner, info)?.toBitmap(320, 180)?.asImageBitmap()
        }.getOrNull()
        bannerCache[packageName] = bitmap
        return bitmap
    }

    /** A user-picked icon image (content:// URI) for a tile. */
    fun iconFromUri(uri: String): ImageBitmap? {
        if (uri.isBlank()) return null
        if (customIconCache.containsKey(uri)) return customIconCache[uri]
        val bitmap = runCatching {
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
        customIconCache[uri] = bitmap
        return bitmap
    }

    /** Prefer the TV (leanback) entry point, then the phone one. */
    fun launchIntent(packageName: String): Intent? =
        runCatching { pm.getLeanbackLaunchIntentForPackage(packageName) }.getOrNull()
            ?: runCatching { pm.getLaunchIntentForPackage(packageName) }.getOrNull()

    fun launch(packageName: String): Boolean {
        val intent = launchIntent(packageName) ?: return false
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    suspend fun loadAppsAsync(): List<AppEntry> = withContext(Dispatchers.IO) { loadApps() }
}
