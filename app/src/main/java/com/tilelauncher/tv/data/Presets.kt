package com.tilelauncher.tv.data

/** Starter snippets shown by the ticker and bottom-bar editors. */
object Presets {

    /** A CSS ticker: every matching element becomes one scrolling item. */
    const val CSS_EXAMPLE = ".ticker-item"

    /** An XPath ticker: table cell 2 of every row in a table with id="gainers". */
    const val XPATH_EXAMPLE = "//table[@id='gainers']//tr/td[2]"

    /**
     * A JavaScript ticker. `html` holds the fetched body; return a string, an array of
     * strings, or objects with `label` / `value` / `change`.
     */
    val JS_EXAMPLE = """
        // Top gainers out of a JSON endpoint
        var data = JSON.parse(html);
        return (data.gainers || []).slice(0, 6).map(function (row) {
          return { label: row.symbol, value: row.last.toFixed(2), change: row.pct };
        });
    """.trimIndent()

    /** URL placeholder used by the P&L starter slot. */
    const val PNL_URL = "https://example.com/api/portfolio.json"

    /**
     * Bottom-bar P&L slot.
     *
     * Point the slot's URL at a JSON endpoint you control — Kite Connect's
     * `/portfolio/positions`, a tiny proxy on your PC, or an authenticated console API — and
     * keep the slot's auth on **Session** so the WebView cookies are sent along. The snippet
     * accepts the shapes those endpoints actually return.
     */
    val PNL_SNIPPET = """
        var d = JSON.parse(html);
        var raw = d.net;
        if (raw === undefined) raw = d.net_pnl;
        if (raw === undefined && d.data) raw = d.data.net_pnl !== undefined ? d.data.net_pnl : d.data.net;
        if (raw === undefined && d.margins) raw = d.margins.net;
        if (raw === undefined) return 'n/a';
        if (typeof raw === 'string') return raw;
        var n = Number(raw) || 0;
        var sign = n >= 0 ? '+' : '-';
        return sign + '\u20B9' + Math.abs(n).toFixed(2);
    """.trimIndent()

    /** A slot that just shows a number scraped with a CSS selector. */
    val SLOT_CSS_EXAMPLE = "#equity-total"

    fun newSlot() = MetricSlot(
        label = "P&L",
        url = PNL_URL,
        mode = SourceMode.JS,
        expression = PNL_SNIPPET,
        refreshSeconds = 60,
        auth = AuthMode.SESSION,
        prefix = "",
        suffix = ""
    )

    fun newSource() = TickerSource(
        label = "SOURCE",
        url = "https://example.com/markets",
        mode = SourceMode.CSS,
        expression = CSS_EXAMPLE,
        refreshSeconds = 300
    )
}
