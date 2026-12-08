package com.tilelauncher.tv.data

import org.jsoup.Jsoup
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined

/** One value produced by a user's JavaScript snippet. */
data class JsValue(val label: String, val value: String = "", val change: Double? = null)

/**
 * Runs a user's scrape snippet in the embedded Rhino engine — no WebView, no network and no
 * DOM needed, so it stays cheap enough to run on every refresh.
 *
 * The snippet is a function body (a single expression is fine too) with these globals:
 *
 * ```js
 * html                       // the fetched page/JSON as a string
 * url                        // the URL that was fetched
 * TV.select(css)             // array of { text, href, attrs } — real JS objects
 * TV.text(node)              // the text of a TV.select() item
 * TV.href(node)              // its href
 * TV.attr(node, 'data-x')    // one attribute
 * TV.matchAll('regex')       // array of regex matches in html (group 1 when present)
 * TV.match('regex')          // first match
 * TV.json()                  // JSON.parse(html)
 * JSON.parse(html)           // plain JSON works natively
 * ```
 *
 * Return a string, an array of strings, an array of `{label, value, change}` objects, or
 * just write an expression.
 */
object JsExtractor {

    /** Hard limits so a broken script can never freeze the launcher. */
    private const val MAX_ITEMS = 40
    private const val MAX_TEXT = 400

    /** Small JS shim so snippets work with real arrays and plain objects. */
    private const val PRELUDE = """
var TV = (function () {
  function parse(text, fallback) {
    try { return JSON.parse(text); } catch (e) { return fallback; }
  }
  return {
    select: function (css) { return parse(__tileTV.selectJson(String(css)), []); },
    text: function (node) {
      if (node === null || node === undefined) return '';
      return typeof node === 'string' ? node : (node.text || '');
    },
    href: function (node) { return (node && node.href) ? node.href : ''; },
    attr: function (node, name) {
      return (node && node.attrs && node.attrs[String(name)]) ? node.attrs[String(name)] : '';
    },
    matchAll: function (pattern) { return parse(__tileTV.matchAllJson(String(pattern)), []); },
    match: function (pattern) { return __tileTV.match(String(pattern)); },
    json: function () { return parse(html, null); }
  };
})();
"""

    fun run(html: String, url: String, snippet: String): List<JsValue> {
        if (snippet.isBlank()) return emptyList()
        val cx = GuardedFactory.enterGuarded()
        return try {
            val scope = cx.initStandardObjects()
            ScriptableObject.putProperty(scope, "__tileTV", Context.javaToJS(JsBridge(html, url), scope))
            ScriptableObject.putProperty(scope, "html", html)
            ScriptableObject.putProperty(scope, "url", url)
            cx.evaluateString(scope, PRELUDE, "prelude", 1, null)
            coerce(evaluate(cx, scope, snippet)).take(MAX_ITEMS)
        } catch (failed: RhinoException) {
            // Syntax error, throw inside the snippet, or the timeout guard.
            runCatching { android.util.Log.w("TileTVWidget", "scrape script failed: ${failed.message}") }
            emptyList()
        } finally {
            Context.exit()
        }
    }

    private fun evaluate(cx: Context, scope: Scriptable, snippet: String): Any? {
        // First treat the snippet as an expression (the common case: `html.match(...)`).
        val asExpression = "(function () { return (\n$snippet\n); })()"
        return try {
            cx.evaluateString(scope, asExpression, "scraper", 1, null)
        } catch (syntax: RhinoException) {
            // Statements / multiple lines: run it as a function body and use `return`.
            cx.evaluateString(scope, "(function () {\n$snippet\n})()", "scraper", 1, null)
        }
    }

    private fun coerce(value: Any?): List<JsValue> = when (value) {
        null, is Undefined -> emptyList()
        is CharSequence -> stringItems(value.toString())
        is NativeArray -> {
            val items = ArrayList<JsValue>()
            for (index in 0 until value.length) items += coerce(value.get(index.toInt(), value))
            items
        }
        is Array<*> -> value.flatMap { coerce(it) }
        is Iterable<*> -> value.flatMap { coerce(it) }
        is NativeObject -> objectItems(value)
        is Number, is Boolean -> listOf(JsValue(value.toString()))
        is Scriptable -> listOf(JsValue(value.toString()))
        else -> stringItems(value.toString())
    }

    private fun objectItems(value: NativeObject): List<JsValue> {
        val label = ScriptableObject.getProperty(value, "label")
        val number = ScriptableObject.getProperty(value, "value")
        val change = ScriptableObject.getProperty(value, "change")
        if (label != Undefined.instance || number != Undefined.instance ||
            change != Undefined.instance
        ) {
            return listOf(
                JsValue(
                    label = string(label).ifBlank { "value" },
                    value = string(number),
                    change = number(change)
                )
            )
        }
        // A plain object: show it as key/value pairs so nothing is silently lost.
        return value.ids.mapNotNull { id ->
            val name = id.toString()
            val raw = ScriptableObject.getProperty(value, name)
            if (raw == Undefined.instance) null else JsValue(name, string(raw))
        }
    }

    private fun stringItems(text: String): List<JsValue> {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "undefined") return emptyList()
        val lines = if (trimmed.contains('\n')) trimmed.lines() else listOf(trimmed)
        return lines.map { it.trim().take(MAX_TEXT) }
            .filter { it.isNotEmpty() && it != "null" && it != "undefined" }
            .map { JsValue(it) }
    }

    private fun string(value: Any?): String = when (value) {
        null, is Undefined -> ""
        is Scriptable -> value.toString()
        else -> value.toString()
    }.trim().take(MAX_TEXT)

    private fun number(value: Any?): Double? {
        if (value == null || value is Undefined || value == Undefined.instance) return null
        val raw = string(value).replace("%", "").replace(",", "").trim()
        return raw.toDoubleOrNull()
    }

    /**
     * Interpreter-mode context with an instruction observer, so an endless `while (true)`
     * in a user script aborts after a couple of seconds instead of hanging a refresh.
     */
    private object GuardedFactory : ContextFactory() {
        private val started = ThreadLocal<Long>()

        override fun makeContext(): Context = super.makeContext().apply {
            optimizationLevel = -1
            instructionObserverThreshold = 20_000
            languageVersion = Context.VERSION_ES6
        }

        override fun observeInstructionCount(cx: Context, instructionCount: Int) {
            val start = started.get() ?: 0L
            if (start > 0 && System.currentTimeMillis() - start > 2_500) {
                throw EvaluatorException("scraper timed out after 2.5s")
            }
        }

        fun enterGuarded(): Context {
            started.set(System.currentTimeMillis())
            return enter()
        }
    }
}

/**
 * Java side of the JS bridge. Every method returns a JSON string, which the JS prelude
 * parses, so snippets see ordinary JS arrays and objects instead of Java wrappers.
 */
class JsBridge(private val html: String, private val url: String) {

    fun selectJson(css: String): String {
        val doc = runCatching { Jsoup.parse(html, url) }.getOrNull() ?: return "[]"
        val nodes = runCatching { doc.select(css) }.getOrNull() ?: return "[]"
        val out = StringBuilder("[")
        var first = true
        for (element in nodes) {
            val text = element.text().replace(Regex("\\s+"), " ").trim()
            if (text.isEmpty()) continue
            val anchor = if (element.tagName() == "a") element else element.selectFirst("a[href]")
            if (!first) out.append(',')
            first = false
            out.append("{\"text\":").append(quote(text))
                .append(",\"href\":").append(quote(anchor?.absUrl("href").orEmpty()))
                .append(",\"attrs\":{")
            var firstAttr = true
            element.attributes().forEach { attribute ->
                if (!firstAttr) out.append(',')
                firstAttr = false
                out.append(quote(attribute.key)).append(':').append(quote(attribute.value))
            }
            out.append("}}")
        }
        return out.append(']').toString()
    }

    fun matchAllJson(pattern: String): String {
        val regex = runCatching { Regex(pattern, RegexOption.DOT_MATCHES_ALL) }.getOrNull()
            ?: return "[]"
        return regex.findAll(html).take(80).joinToString(prefix = "[", postfix = "]", separator = ",") { match ->
            quote(if (match.groupValues.size > 1) match.groupValues[1] else match.value)
        }
    }

    fun match(pattern: String): String {
        val regex = runCatching { Regex(pattern, RegexOption.DOT_MATCHES_ALL) }.getOrNull()
            ?: return ""
        val found = regex.find(html) ?: return ""
        return if (found.groupValues.size > 1) found.groupValues[1] else found.value
    }

    private fun quote(raw: String): String {
        val out = StringBuilder("\"")
        for (ch in raw) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch < ' ') out.append("\\u").append(String.format("%04x", ch.code))
                else out.append(ch)
            }
        }
        return out.append('"').toString()
    }
}
