package com.tilelauncher.tv.data

import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL

data class Headline(
    val title: String,
    val source: String,
    val link: String? = null
)

/**
 * Pulls headlines for the scrolling banner. A source line can be:
 *
 * - an RSS / Atom feed:            `https://site.com/rss.xml`
 * - a JSON news API:               `https://site.com/api/news`
 * - any plain web page:            `https://site.com/news`
 * - a web page plus a CSS selector: `https://site.com/news :: article h2 a`
 *
 * Feed URLs are user editable, so a source that is down simply contributes nothing.
 */
class NewsSource {

    private val http = HttpClient()

    suspend fun fetch(sources: List<String>): List<Headline> = withContext(Dispatchers.IO) {
        val out = ArrayList<Headline>()
        for (entry in sources) {
            val trimmed = entry.trim()
            if (trimmed.isEmpty()) continue
            val (url, selector) = splitEntry(trimmed)
            if (!url.startsWith("http")) continue
            val body = runCatching { http.get(url) }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: continue
            val source = feedHost(url)
            out += when {
                selector != null -> parseSelected(body, url, selector, source)
                looksLikeFeed(body) -> parseXml(body, source)
                looksLikeJson(body) -> parseJson(body, source)
                else -> parseWebPage(body, url, source)
            }
        }
        out.distinctBy { it.title.lowercase() }.take(40)
    }

    /**
     * AUTO mode for a ticker/bottom-bar source: RSS/Atom, JSON or a plain web page.
     * CSS/XPath/JS sources go through their own extractor instead.
     */
    fun parseAuto(body: String, url: String): List<Headline> {
        val source = feedHost(url)
        return when {
            looksLikeFeed(body) -> parseXml(body, source)
            looksLikeJson(body) -> parseJson(body, source)
            else -> parseWebPage(body, url, source)
        }
    }

    /** `url :: css selector` — everything after the last separator is the selector. */
    private fun splitEntry(entry: String): Pair<String, String?> {
        val index = entry.indexOf(" :: ")
        if (index <= 0) return entry to null
        val url = entry.substring(0, index).trim()
        val selector = entry.substring(index + 4).trim().takeIf { it.isNotEmpty() }
        return url to selector
    }

    private fun feedHost(url: String): String =
        runCatching { URL(url).host.removePrefix("www.") }.getOrDefault("news")

    private fun looksLikeFeed(body: String): Boolean {
        val head = body.take(2000).lowercase()
        return head.contains("<rss") || head.contains("<feed") || head.contains("<rdf")
    }

    private fun looksLikeJson(body: String): Boolean {
        val head = body.trimStart()
        return head.startsWith("{") || head.startsWith("[")
    }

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

    /**
     * Explicit CSS selector: every matching element becomes one ticker item.
     * Works with any page, e.g. `https://news.ycombinator.com/ :: .titleline > a`.
     */
    private fun parseSelected(
        body: String,
        url: String,
        selector: String,
        source: String
    ): List<Headline> {
        val doc = runCatching { Jsoup.parse(body, url) }.getOrNull() ?: return emptyList()
        val nodes = runCatching { doc.select(selector) }.getOrNull() ?: return emptyList()
        return nodes.take(20).mapNotNull { node ->
            val text = node.text().replace(Regex("\\s+"), " ").trim()
            if (text.isBlank()) return@mapNotNull null
            val href = if (node.tagName() == "a") {
                node.absUrl("href")
            } else {
                node.select("a[href]").firstOrNull()?.absUrl("href")
            }
            Headline(text.take(160), source, href?.takeIf { it.startsWith("http") })
        }
    }

    /** Plain web page: use headings first, then article/title links, then any link. */
    private fun parseWebPage(body: String, url: String, source: String): List<Headline> {
        val doc = runCatching { Jsoup.parse(body, url) }.getOrNull() ?: return emptyList()
        doc.select("script,style,noscript,svg,form,nav,footer,header,aside").remove()

        val picked = LinkedHashMap<String, Headline>()
        fun add(raw: String, link: String?) {
            val text = raw.replace(Regex("\\s+"), " ").trim()
            if (text.length < 12 || text.length > 200) return
            val key = text.lowercase()
            if (key in picked) return
            picked[key] = Headline(text, source, link?.takeIf { it.startsWith("http") })
        }

        doc.select("h1 a[href], h2 a[href], h3 a[href]").forEach { add(it.text(), it.absUrl("href")) }
        doc.select("h1, h2, h3").forEach { add(it.text(), null) }
        doc.select("[class*=headline] a[href], [class*=title] a[href], article a[href], main a[href]")
            .forEach { add(it.text(), it.absUrl("href")) }
        if (picked.size < 5) {
            doc.select("a[href]").forEach { add(it.text(), it.absUrl("href")) }
        }
        return picked.values.take(15)
    }

    private fun clean(raw: String): String {
        val noCdata = raw.replace("<![CDATA[", "").replace("]]>", "")
        return Html.fromHtml(noCdata, Html.FROM_HTML_MODE_LEGACY).toString().trim()
    }
}

/** Tiny blocking HTTP helper shared by the news, market and widget sources. */
internal class HttpClient {

    fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 11; Android TV) TileTVLauncher/1.0"
            )
            setRequestProperty(
                "Accept",
                "text/html,application/xhtml+xml,application/rss+xml,application/json;q=0.9,*/*;q=0.8"
            )
            setRequestProperty("Accept-Language", "en-US,en;q=0.8")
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
