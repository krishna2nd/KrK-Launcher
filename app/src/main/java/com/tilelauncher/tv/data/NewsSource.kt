package com.tilelauncher.tv.data

import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class Headline(
    val title: String,
    val source: String,
    val link: String? = null
)

/**
 * Pulls headlines from RSS / Atom feeds (and any plain-JSON news API the user wants to point at).
 * Feed URLs are user editable, so a feed that is down simply contributes nothing.
 */
class NewsSource {

    private val http = HttpClient()

    suspend fun fetch(feeds: List<String>): List<Headline> = withContext(Dispatchers.IO) {
        val out = ArrayList<Headline>()
        for (feed in feeds) {
            if (feed.isBlank()) continue
            val body = runCatching { http.get(feed) }.getOrNull() ?: continue
            val source = feedHost(feed)
            val parsed = if (feed.trim().startsWith("{") || feed.contains("json", true) && body.trimStart().startsWith("{")) {
                parseJson(body, source)
            } else {
                parseXml(body, source)
            }
            out += parsed
        }
        out.distinctBy { it.title.lowercase() }.take(40)
    }

    private fun feedHost(url: String): String =
        runCatching { URL(url).host.removePrefix("www.") }.getOrDefault("news")

    private fun parseXml(xml: String, source: String): List<Headline> {
        val blocks = Regex("(?s)<item[^>]*>(.*?)</item>").findAll(xml).map { it.groupValues[1] }.toList()
            .ifEmpty {
                Regex("(?s)<entry[^>]*>(.*?)</entry>").findAll(xml).map { it.groupValues[1] }.toList()
            }
        return blocks.take(15).mapNotNull { block ->
            val title = Regex("(?s)<title[^>]*>(.*?)</title>").find(block)
                ?.groupValues?.get(1)?.let { clean(it) }?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val link = Regex("(?s)<link[^>]*>(.*?)</link>").find(block)?.groupValues?.get(1)?.trim()
                ?: Regex("(?s)<link[^>]*href=\"([^\"]+)\"").find(block)?.groupValues?.get(1)
            Headline(title = title, source = source, link = link?.takeIf { it.startsWith("http") })
        }
    }

    private fun parseJson(json: String, source: String): List<Headline> = runCatching {
        val array = Regex("\\[(.*)]", RegexOption.DOT_MATCHES_ALL).find(json)?.value ?: return emptyList()
        Regex("\"title\"\\s*:\\s*\"(.*?)\"").findAll(array).map { m ->
            Headline(clean(m.groupValues[1]), source)
        }.toList()
    }.getOrDefault(emptyList())

    private fun clean(raw: String): String {
        val noCdata = raw.replace("<![CDATA[", "").replace("]]>", "")
        return Html.fromHtml(noCdata, Html.FROM_HTML_MODE_LEGACY).toString().trim()
    }
}

/** Tiny blocking HTTP helper shared by the news and market sources. */
internal class HttpClient {

    fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 12; Android TV) TileTVLauncher/1.0"
            )
            setRequestProperty("Accept", "*/*")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code for $url")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
