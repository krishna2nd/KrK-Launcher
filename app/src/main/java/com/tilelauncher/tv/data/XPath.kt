package com.tilelauncher.tv.data

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** One node matched by an XPath expression. */
data class XItem(val text: String, val href: String? = null)

/**
 * A pragmatic XPath subset that covers what people actually write for tickers and
 * dashboards. jsoup has no XPath engine, so this evaluates the common cases directly:
 *
 * ```
 * //div[@id='gainers']//tr/td[2]
 * //span[contains(@class,'price')]/text()
 * //a/@href
 * //table[@class="data"]/tbody/tr[1]/td[last()]
 * //div[contains(text(),'P&L')]
 * ```
 *
 * Supported: `//` descendant and `/` child steps, `*` wildcards, `text()` and `@attr`
 * node tests, and predicates `[n]`, `[last()]`, `[position()=n]`, `[@a]`, `[@a='v']`,
 * `[contains(@a,'v')]`, `[contains(text(),'v')]`, `[text()='v']`, `[normalize-space()='v']`.
 */
object XPath {

    fun select(doc: Document, expression: String): List<XItem> {
        val path = expression.trim().ifEmpty { return emptyList() }
        val steps = tokenize(path)
        if (steps.isEmpty()) return emptyList()

        var current: List<Element> = listOf(doc)
        var attributeName: String? = null

        for (step in steps) {
            val test = step.test
            if (test.startsWith("@")) {
                // Attribute node test ends the path: return the attribute values.
                attributeName = test.removePrefix("@").trim()
                break
            }
            if (test == "text()" || test == "." || test == "node()") {
                // Text of the nodes selected so far — the mapping below already does that.
                break
            }
            val matched = ArrayList<Element>()
            for (node in current) {
                val candidates = if (step.descendant) descendants(node) else node.children()
                for (element in candidates) {
                    if (matchesTest(element, test) && matchesPredicates(element, step.predicates)) {
                        matched += element
                    }
                }
            }
            current = matched
            if (current.isEmpty()) return emptyList()
        }

        val attr = attributeName
        return current.mapNotNull { element ->
            if (attr != null) {
                if (!element.hasAttr(attr)) return@mapNotNull null
                val value = element.attr(attr).trim()
                if (value.isEmpty()) null else XItem(value, hrefOf(element, attr))
            } else {
                val text = element.text().replace(Regex("\\s+"), " ").trim()
                if (text.isEmpty()) null else XItem(text, hrefOf(element, null))
            }
        }.distinctBy { it.text to it.href }
    }

    private data class Step(
        val descendant: Boolean,
        val test: String,
        val predicates: List<String>
    )

    /** Splits `//a[1]/@href` into steps, keeping predicate brackets intact. */
    private fun tokenize(path: String): List<Step> {
        val steps = ArrayList<Step>()
        var index = 0
        var pendingDescendant = path.startsWith("//")
        if (path.startsWith("/")) index = if (pendingDescendant) 2 else 1
        while (index < path.length) {
            val start = index
            var depth = 0
            while (index < path.length) {
                val ch = path[index]
                if (ch == '[') depth++
                if (ch == ']') depth--
                if (ch == '/' && depth == 0) break
                index++
            }
            val raw = path.substring(start, index).trim()
            if (raw.isNotEmpty()) {
                val bracket = raw.indexOf('[')
                val test = if (bracket >= 0) raw.substring(0, bracket).trim() else raw
                val predicates = if (bracket >= 0) {
                    Regex("\\[([^\\[\\]]*)]").findAll(raw.substring(bracket))
                        .map { it.groupValues[1].trim() }
                        .toList()
                } else {
                    emptyList()
                }
                steps += Step(pendingDescendant, test.ifEmpty { "*" }, predicates)
            }
            // Decide the axis of the next step.
            pendingDescendant = index + 1 < path.length && path[index] == '/' && path[index + 1] == '/'
            index = when {
                index >= path.length -> index
                pendingDescendant -> index + 2
                else -> index + 1
            }
        }
        return steps
    }

    /** `//x` matches at any depth, so the node itself is included for the root document. */
    private fun descendants(node: Element): List<Element> {
        val out = ArrayList<Element>()
        for (element in node.getAllElements()) out.add(element)
        // `//x` never matches the context node itself.
        if (out.isNotEmpty()) out.removeAt(0)
        return out
    }

    private fun matchesTest(element: Element, test: String): Boolean = when {
        test == "*" || test == "node()" -> true
        test == "text()" || test == "." -> true
        else -> element.tagName().equals(test, ignoreCase = true) ||
            element.tagName().equals(test.substringAfterLast(':'), ignoreCase = true)
    }

    private fun matchesPredicates(element: Element, predicates: List<String>): Boolean {
        if (predicates.isEmpty()) return true
        val siblings = element.parent()?.children() ?: return true
        for (predicate in predicates) {
            val position = siblings.indexOf(element) + 1
            if (!matchesPredicate(element, predicate, position, siblings.size)) return false
        }
        return true
    }

    private fun matchesPredicate(
        element: Element,
        predicate: String,
        position: Int,
        total: Int
    ): Boolean {
        val p = predicate.trim()
        if (p.isEmpty()) return true
        Regex("^(\\d+)$").find(p)?.let { return position == it.groupValues[1].toInt() }
        if (p == "last()") return position == total
        Regex("^position\\(\\)\\s*=\\s*(\\d+)$").find(p)?.let {
            return position == it.groupValues[1].toInt()
        }
        Regex("^@([\\w:.-]+)$").find(p)?.let { return element.hasAttr(it.groupValues[1]) }
        Regex("^@([\\w:.-]+)\\s*=\\s*(['\"])(.*)\\2$").find(p)?.let {
            return element.attr(it.groupValues[1]).trim() == it.groupValues[3]
        }
        Regex("^contains\\(\\s*@([\\w:.-]+)\\s*,\\s*(['\"])(.*)\\2\\s*\\)$").find(p)?.let {
            return element.attr(it.groupValues[1]).contains(it.groupValues[3], ignoreCase = true)
        }
        Regex("^contains\\(\\s*(?:text\\(\\)|\\.)\\s*,\\s*(['\"])(.*)\\1\\s*\\)$").find(p)?.let {
            return element.text().contains(it.groupValues[2], ignoreCase = true)
        }
        Regex("^(?:text\\(\\)|normalize-space\\(\\)|\\.)\\s*=\\s*(['\"])(.*)\\1$").find(p)?.let {
            return normalize(element.text()) == normalize(it.groupValues[2])
        }
        // Unknown predicate: don't filter everything out.
        return true
    }

    private fun normalize(value: String): String = value.replace(Regex("\\s+"), " ").trim()

    private fun hrefOf(element: Element, attribute: String?): String? {
        if (attribute == "href") return element.attr("href").takeIf { it.startsWith("http") }
        val anchor = if (element.tagName() == "a") element else element.selectFirst("a[href]")
        return anchor?.absUrl("href")?.takeIf { it.startsWith("http") }
    }
}
