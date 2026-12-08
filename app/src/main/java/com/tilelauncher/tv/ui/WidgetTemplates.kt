package com.tilelauncher.tv.ui

import android.content.Context

/** Ships the starter web widgets; users can copy, edit and add their own. */
object WidgetTemplates {

    /** Asset file name -> human label. */
    val all: List<Pair<String, String>> = listOf(
        "Clock" to "clock.html",
        "Markets" to "markets.html",
        "Weather" to "weather.html",
        "Blank" to "blank.html"
    )

    fun load(context: Context, name: String): String {
        val file = all.firstOrNull { it.first == name }?.second ?: "blank.html"
        return runCatching {
            context.assets.open("widgets/$file").bufferedReader().use { it.readText() }
        }.getOrElse { BLANK }
    }

    val BLANK = """
        <!doctype html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <style>
            html,body{margin:0;height:100%;background:transparent;color:#E8EEFB;
              font-family:system-ui,sans-serif;overflow:hidden}
            .wrap{height:100%;display:flex;align-items:center;justify-content:center;
              flex-direction:column;gap:6px}
            h1{font-size:20px;margin:0}
            p{font-size:12px;opacity:.6;margin:0}
          </style>
        </head>
        <body>
          <div class="wrap">
            <h1 id="title">Hello TV</h1>
            <p>Edit this widget in Customize → Tiles</p>
          </div>
          <script>
            // window.TileTV.openApp('com.example.app') opens an app from JS
            document.getElementById('title').textContent = 'Hello TV ' + new Date().getHours();
          </script>
        </body>
        </html>
    """.trimIndent()
}
