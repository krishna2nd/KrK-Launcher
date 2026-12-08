# Day-trader setup — worked examples

Three copy-paste setups: an XPath ticker, a JavaScript ticker, a broker P&L slot, and a custom
HTML+JS widget with its settings popup. Everything below is editable on the TV, but it is much
faster to author it on a PC and import it (see the end).

---

## 1. Ticker item from a web page (XPath)

Goal: scroll the NSE gainers table across the top of the home screen.

1. `MENU` → **Banner** → **+ Add source**.
2. Label `GAINERS`, URL `https://www.nseindia.com/markets/equity/EQReports/marketWatch`.
3. **Extract with** → `XPath`.
4. Expression:

   ```xpath
   //table[contains(@class,'marketwatch')]//tr/td[2]/text()
   ```

5. **Format** → `Quote` if each cell is `SYMBOL 2,945.10 +1.24%` (splits label, value and a
   coloured change) or `Text` to scroll the raw cell text.
6. Refresh `60s`, Items `10`, **Test source** — it shows the first six matches or the error.

XPath that the built-in engine understands:

```xpath
//div[@id='gainers']//tr/td[2]
//span[contains(@class,'price')]/text()
//table[@id="holdings"]//tr[1]/td[last()]
//a/@href
//td[contains(text(),'RELIANCE')]
```

If a page renders its numbers with JavaScript, no CSS/XPath will see them — fetch the JSON
endpoint the page itself calls, or use a JavaScript source.

## 2. Ticker item from a JSON API (JavaScript)

Goal: pull a watchlist out of an endpoint that returns
`{"gainers":[{"symbol":"TCS","last":3890.5,"pct":1.24}, …]}`.

1. **+ Add source**, Label `TOP`, URL = the endpoint.
2. **Extract with** → `JavaScript`.
3. Expression:

   ```js
   var data = JSON.parse(html);
   return (data.gainers || []).slice(0, 6).map(function (row) {
     return { label: row.symbol, value: String(row.last), change: row.pct };
   });
   ```

The script runs in an embedded Rhino engine on a background thread with a 2.5 s abort guard, so a
`while (true)` mistake cannot hang the launcher. Available helpers:

```js
html, url
TV.select('td.sym')      // [{ text, href, attrs }] — plain JS objects
TV.text(node), TV.href(node), TV.attr(node, 'data-x')
TV.matchAll('([\\d.]+)')  // every match of the regex, group 1 when present
TV.match('regex')
TV.json()                 // JSON.parse(html)
```

Return a string, an array of strings, or objects with `label` / `value` / `change`.

## 3. Bottom bar: broker P&L slot

Goal: `P&L +₹12,340.50` in the bottom bar, refreshed every minute, never blank.

1. `MENU` → **Bottom bar** → **+ P&L slot** (the starter already contains the snippet below).
2. URL: your P&L endpoint. Three realistic routes:
   - **Kite Connect / a broker API**: `https://api.kite.trade/portfolio/positions` with
     `Authorization: token api_key:access_token` in **Extra headers** and auth `Public`.
   - **An authenticated console page/API**: set auth to **Session**, press `Sign in…`, log in to
     the broker once in the WebView; its cookies are attached to every fetch afterwards.
   - **A tiny proxy on your PC** (`http://192.168.1.10:8080/pnl`) that already holds the token —
     cleartext `http://` is allowed.
3. **Extract with** → `JavaScript`, expression:

   ```js
   var d = JSON.parse(html);
   var raw = d.net;
   if (raw === undefined) raw = d.net_pnl;
   if (raw === undefined && d.data) raw = d.data.net_pnl !== undefined ? d.data.net_pnl : d.data.net;
   if (raw === undefined && d.margins) raw = d.margins.net;
   if (raw === undefined) return 'n/a';
   if (typeof raw === 'string') return raw;
   var n = Number(raw) || 0;
   return (n >= 0 ? '+' : '-') + '₹' + Math.abs(n).toFixed(2);
   ```

4. Refresh `60s`. **Test slot** shows `value: +₹12,340.50` immediately.
5. Prefer a CSS scrape? Set mode `CSS` with `#equity-total` and `Prefix ₹` instead.

Failure behaviour: if the session expires or the network drops, the last good value stays on
screen with a red `stale 12m` marker (values are cached in SharedPreferences across reboots)
instead of disappearing mid-session. `Refresh` in the status bar retries immediately.

## 4. A custom HTML + JS widget with its settings popup

Goal: a two-line card showing NIFTY and BANKNIFTY with day change.

1. `MENU` → **Widgets** → **+ Watchlist** (or **+ Blank** for an empty editor).
2. `MENU` on the new tile → **Edit** opens the widget settings popup.
3. **Starter templates** → pick `Watchlist`, or paste this into **HTML / JavaScript template**:

   ```html
   <!doctype html>
   <html>
   <head>
     <meta name="viewport" content="width=device-width,initial-scale=1">
     <style>
       html,body{margin:0;height:100%;background:transparent;color:#EAF0FA;
         font-family:system-ui,sans-serif}
       .wrap{height:100%;display:flex;flex-direction:column;justify-content:center;gap:6px;
         padding:10px 12px;box-sizing:border-box}
       .row{display:flex;align-items:baseline;gap:8px;font-size:13px}
       .sym{font-weight:700;width:40%}
       .px{margin-left:auto;font-variant-numeric:tabular-nums}
       .pct{width:64px;text-align:right;font-variant-numeric:tabular-nums}
       .up{color:#3ED598}.down{color:#F2557B}
     </style>
   </head>
   <body>
     <div class="wrap" id="rows"></div>
     <script>
       var SYMBOLS = ['^NSEI', '^NSEBANK'];
       function quoteUrl(s) {
         return 'https://query1.finance.yahoo.com/v8/finance/chart/' +
           encodeURIComponent(s) + '?range=1d&interval=5m';
       }
       function row(symbol) {
         var el = document.createElement('div');
         el.className = 'row';
         el.innerHTML = '<span class="sym"></span><span class="px">—</span><span class="pct"></span>';
         el.querySelector('.sym').textContent = symbol.replace('^', '');
         document.getElementById('rows').appendChild(el);
         return el;
       }
       function load() {
         SYMBOLS.forEach(function (symbol) {
           var el = row(symbol);
           tileTV.fetchJson(quoteUrl(symbol), 60).then(function (json) {
             var meta = json.chart.result[0].meta;
             var price = meta.regularMarketPrice;
             var prev = meta.chartPreviousClose || meta.previousClose || price;
             var change = prev ? ((price - prev) / prev) * 100 : 0;
             el.querySelector('.px').textContent = price.toFixed(2);
             var pct = el.querySelector('.pct');
             pct.textContent = (change >= 0 ? '+' : '') + change.toFixed(2) + '%';
             pct.className = 'pct ' + (change >= 0 ? 'up' : 'down');
           });
         });
       }
       load();
       setInterval(load, 60000);
     </script>
   </body>
   </html>
   ```

4. **Live preview** renders it under the editor; edit and it reloads.
5. To scrape instead of calling an API: fill **Scrape script** (URL + CSS/XPath/JS) and press
   **Run test** — it fetches through the launcher (no CORS) and prints the values or the error.
   `Build scraper widget` bakes your URL and selector into a fresh template.
6. Set **Width in columns** 2–3, **Home page**, an accent colour or a custom icon, then **Save**.

Widget JS has the `tileTV` bridge: `fetchText`, `fetchJson`, `scrape`, `text`, `html`,
`TileTV.openApp`, `TileTV.log` (logcat tag `TileTVWidget`). Each widget is its own WebView/JS
realm, so a broken script only blanks that tile.

## 5. Layouts: export, edit on the PC, import

`MENU` → **Backup**:

- **Export to file** → path shown; `adb pull /sdcard/Android/data/com.tilelauncher.tv/files/<name>.json`
- **Copy JSON** → paste into an editor, change pages/tiles/sources, host it.
- **Import from URL** or **Import pasted JSON** restores it.

Shape (abridged):

```json
{
  "pages": 2, "rows": 2, "theme": "DARK", "clockSeconds": true,
  "sessions": ["NSE", "NYSE"],
  "banner": {
    "enabled": true, "speedDp": 60,
    "sources": [
      { "label": "GAINERS", "url": "https://…", "mode": "XPATH",
        "expression": "//table//tr/td[2]", "format": "QUOTE",
        "refreshSeconds": 60, "auth": "SESSION", "headers": "", "maxItems": 8 }
    ]
  },
  "bottomBar": {
    "enabled": true, "showNetworkSpeed": true,
    "slots": [
      { "label": "P&L", "url": "https://…", "mode": "JS", "expression": "…",
        "refreshSeconds": 60, "auth": "SESSION", "prefix": "", "suffix": "" }
    ]
  },
  "tiles": [
    { "kind": "WEB", "label": "Chart", "html": "<!doctype html>…", "span": 3, "page": 0 },
    { "kind": "APP", "label": "Kite", "packageName": "com.zerodha.kite3", "page": 1 }
  ]
}
```

## Keys worth taping to the remote

| Key | Action |
| --- | --- |
| `MENU` / `C` | Settings hub (or the focused tile's editor) |
| `A` | All Apps |
| Page Up/Down, channel keys | previous/next home page |
| `OK` | open / activate |
| `Back` | close the overlay |

## When a scrape stops working

1. `Test source` / `Test slot` — the error is shown verbatim (`HTTP 403`, `nothing matched`, …).
2. `HTTP 403`/redirect to a login page → the session expired: `Sign in…` again.
3. `nothing matched` → the site changed its markup; open the page in a browser, copy a new CSS
   selector or XPath, retest.
4. Widget blank with a working source → check `adb logcat -s TileTVWidget`; a blocked host
   (TradingView, GoCharting) is a network issue, not a launcher one.
