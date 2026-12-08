# Tile TV — a day-trader launcher for Android TV

A replaceable Android TV home screen (Kotlin + Jetpack Compose) built for **Android 11 (API 30)**
and every TV version from Android 7.0 up (`minSdk 24`, `targetSdk 34`).

Everything on the home screen is a **tile** you place yourself: app shortcuts, folders, live
market tiles and **HTML/JavaScript widgets you write** — including widgets that scrape any web
page and restyle the data. Around the grid sit a **status bar** with market sessions, a
**scrolling market/news ticker**, and a **bottom bar** with live network speed and your own
scraped metrics such as broker P&L.

## Feature map

| Area | What you get |
| --- | --- |
| Launcher | `category.HOME` + `LEANBACK_LAUNCHER` + `LAUNCHER`, Android 11 package-visibility queries, cleartext allowed for `http://` scrape targets |
| Home pages | 1–8 pages, page chips in the header, Page Up/Down and remote channel keys, per-tile page assignment |
| All Apps | `A` or the **Apps** chip: every launchable app, type-to-filter, TV banner when the app ships one, MENU adds it to the current page |
| Tiles | Apps, folders, market tiles, web widgets; add / remove / reorder / rename / resize (1–3 columns) / custom icon image / accent colour |
| Status bar | Clock (optional seconds), Wi-Fi/Ethernet/Mobile with signal, Bluetooth, keyboard/mouse, **market session badges** (NSE, NYSE, LSE, CRYPTO), alert count, Apps, Settings, manual refresh |
| Ticker | Smooth marquee of every source; per-source URL, refresh, **CSS / XPath / JavaScript**, RSS/JSON auto-detect, session auth, request headers, click-through URL, quote formatting with up/down colours |
| Bottom bar | Real-time ↓/↑ network speed from `TrafficStats`, plus any number of scraped slots (P&L, margin, VIX…) with **cached fallback + stale marker** |
| Widgets | HTML + JS in a WebView, 10 starter templates, widget settings popup with template picker, scrape script editor, HTML editor, **test runner** and live preview |
| Charts | TradingView public embed or GoCharting terminal, candles/bars/line/area, 1m–1W |
| Storage | One JSON document in SharedPreferences; **export to file**, copy JSON, **import from URL or pasted JSON** |
| Input | D-pad, mouse and hardware keyboard at the same time — shared focus, hand cursor, click-to-focus, single-key shortcuts that pause while typing |
| Themes | Dark, Midnight (AMOLED), Light |

## Build

```bash
# needs JDK 17 and the Android SDK (compileSdk 34, build-tools 34.0.0)
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Install on the TV:

```bash
adb connect <tv-ip>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Then pick **Tile TV Launcher** in *Settings → Device Preferences → Home screen* (or press Home
and choose it). Debug builds use the debug keystore — generate your own release keystore before
publishing.

## Screen anatomy

```
┌ status bar ───────────────────────────────────────────────────────────────┐
│ Wi-Fi 92%  ·  Bluetooth  ·  NSE OPEN  NYSE CLOSED  ·  Alerts 2  ·  Apps    │
│ Settings  Refresh                                 14:32:07  Tue 8 Dec      │
├ header ───────────────────────────────────────────────────────────────────┤
│ ■ ■ ■  TILE TV   [1] [2] [3] + −                      All apps  Customize │
├ ticker ───────────────────────────────────────────────────────────────────┤
│ LIVE │ AAPL 231.4 +0.82%  •  NSE 24,512 +0.44%  •  RBI holds repo rate …  │
├ grid (current page) ──────────────────────────────────────────────────────┤
│  [ Charts ]  [ Broker ]  [ Notes ]  [ Widget ] …                          │
├ bottom bar ───────────────────────────────────────────────────────────────┤
│ ↓ 812 KB/s ↑ 42 KB/s ● Ethernet   P&L +₹12,340   MARGIN 48%   Metrics     │
└───────────────────────────────────────────────────────────────────────────┘
```

## Remote, mouse and keyboard

All three work at the same time — focus is shared, so you can start with the remote and finish
with the mouse on the same tile.

| Input | Action |
| --- | --- |
| D-pad / arrows | move focus between chips, pages, tiles and buttons (Compose directional focus search) |
| OK / Enter / centre click | open an app, folder, widget or market tile; press any button |
| Mouse | hand cursor on hover; a click moves focus to what you clicked, then activates it |
| Mouse wheel | scroll the grid and every settings panel |
| **MENU** (or `C`) | open Settings; on a focused tile it jumps straight to that tile's editor |
| **A** | All Apps |
| **Page Up / Page Down**, channel keys | previous / next home page |
| `Esc` / Back | close the overlay on top |
| Typing | click or focus a text field and type — `C`, `A` and MENU never fire while a field is focused |

Focus rules that keep the D-pad predictable:

- every interactive element is a single focusable node with a 2–3 dp focus ring and a 1.04× scale;
- the status bar, header, grid and bottom bar are four vertical focus bands, so Up/Down moves a
  band at a time and Left/Right walks within one;
- overlays take focus when they open and return it to the first tile of the current page when
  they close;
- a preview WebView is never focusable, so focus can't get trapped inside a widget; the
  full-screen widget view is the only WebView that takes D-pad focus.

## All Apps

`A`, the **Apps** chip, or *Settings* has **Add app**. The drawer lists every `LEANBACK_LAUNCHER`
and `LAUNCHER` activity, shows the TV banner (320×180) when the app ships one and the icon
otherwise, and filters as you type in the search field. **OK** launches, **MENU** adds the app to
the page you came from.

## Pages

`Settings → Pages` sets the page count (1–8) and shows what each page holds. Each tile's editor
has a **Home page** stepper, and the Pages tab also moves tiles between pages with `← P1` /
`P2 →`. Removing a page moves its tiles back to page 1 instead of deleting them.

On the home screen the page chips are focusable, and Page Up/Down (or the channel keys many TV
remotes expose) flip pages from anywhere outside a text field.

## Status bar

| Chip | Meaning |
| --- | --- |
| Wi-Fi / Ethernet / Mobile | active network, signal bars and Wi-Fi percentage or interface name; red **Offline** with no network |
| Bluetooth / BT off | adapter state (Android 12+ asks once for the permission; denial just hides it) |
| Keyboard / Mouse | shown only while such an input device is attached |
| **NSE / NYSE / LSE / CRYPTO** | trading session state: green dot + `OPEN`, or muted `CLOSED`. Weekends are closed; CRYPTO is 24/7. Chosen in `Settings → Layout → Status bar market sessions` |
| Alerts N | active notification count; OK opens the alert panel (dismiss all, open settings) |
| Apps | All Apps drawer |
| Settings | this settings hub |
| Refresh | drops cached scrape bodies and refetches tickers, markets and bottom-bar slots |
| clock | `HH:mm` or `HH:mm:ss` (Settings → Layout → *Clock with seconds*) plus the date |

Notifications need the optional *Notification access* grant; the alert panel links straight to
that setting and explains itself when the grant is missing.

## Ticker sources

`Settings → Banner` manages one list of ticker sources. Every source has its own settings:

| Field | Meaning |
| --- | --- |
| Label | short prefix shown before each item (`NIFTY`, `NEWS`, …) |
| URL | RSS/Atom feed, JSON endpoint, any web page or an API |
| Extract with | **Auto** (feed/JSON/HTML detection), **CSS** selector, **XPath**, or **JavaScript** |
| Expression | the selector / XPath / script. `Insert example` fills a working one |
| Format | `Text` or `Quote` — Quote splits `LABEL\|VALUE\|CHANGE` (or `LABEL 24512 +0.44%`) and colours the change |
| Auth | **Public**, or **Session** with `Sign in…` to log in once in a WebView; its cookies are then sent with every fetch |
| Headers | extra request headers, one `Name: value` per line (`Authorization: Bearer …`) |
| Refresh | 15 s – 1 h per source |
| Items | how many items this source contributes (1–30) |
| Click action URL | opened when a ticker item is clicked |

`Test source` runs the source immediately and shows the parsed items or the exact error.
Live market tile quotes ride along in the same ticker, so news and numbers scroll together.

XPath support (dependency-free engine in `data/XPath.kt`): `//` and `/` steps, `*`, `text()`,
`@attr`, and predicates `[n]`, `[last()]`, `[position()=n]`, `[@a]`, `[@a='v']`,
`[contains(@a,'v')]`, `[contains(text(),'v')]`, `[normalize-space()='v']`.

JavaScript support (embedded Rhino, 2.5 s abort guard, no WebView and no network inside the
script):

```js
html                  // the fetched body
url
TV.select('td.sym')   // [{ text, href, attrs }]
TV.text(node)  TV.href(node)  TV.attr(node, 'data-x')
TV.matchAll('([\\d.]+)%')     TV.match('regex')
TV.json()             // JSON.parse(html)
JSON.parse(html)      // plain JSON works natively

return TV.select('tr.gainer').map(function (row) {
  return { label: TV.text(row.querySelector ? row : row), value: '', change: 0 };
});
```

A snippet may return a string, an array of strings, or objects with `label` / `value` /
`change`.

## Bottom bar

`Settings → Bottom bar`:

- **Live network speed** — download/upload rate sampled once a second with `TrafficStats`
  (no permission), plus the active interface dot.
- **Metric slots** — each slot is scraped on its own schedule and shows `LABEL value`. Slot
  settings are the same shape as a ticker source (URL, CSS/XPath/JS, auth, headers, refresh,
  click URL) plus a `Prefix` / `Suffix %` shortcut.

Add **＋ P&L slot** for a broker P&L starter: it points at a JSON endpoint, reads
`net` / `net_pnl` / `data.net_pnl` / `margins.net`, formats `+₹12,340.50` and turns green/red.
Set the slot's auth to **Session**, press `Sign in…`, log in to your broker portal once — the
WebView's cookies are then attached to every slot fetch. Token-based APIs work too: put
`Authorization: enctoken …` in the headers field.

**Failure behaviour:** a failed scrape never blanks the bar or crashes the UI. The last good
value is kept (memory + SharedPreferences, so it survives a reboot) and shown with a red
`stale 12m` marker until the next success.

## Widgets and the widget settings popup

`Settings → Widgets` adds a widget from a template:

| Template | What it does |
| --- | --- |
| Clock | time and date, updates every second |
| Markets | CoinGecko price + canvas sparkline |
| **Watchlist** | Yahoo Finance rows, price and day %, green/red |
| **P&L card** | big-number card fed by a JSON endpoint |
| **Indices** | NIFTY, SENSEX, S&P 500, NASDAQ in one tile |
| Weather | open-meteo current conditions |
| **Table** | any HTML table → a compact grid (gainers, holdings, screeners) |
| Chart | TradingView / GoCharting live chart |
| Scraper | URL + CSS selector list, styled, auto-refreshing |
| Blank | minimal starter |

Opening a tile's editor (**MENU** on the tile, or *Tiles → Edit*) is the widget customiser:

1. **Starter templates** — one press replaces the code with a working template.
2. **Scrape script** — URL, then CSS / XPath / JavaScript; `Build scraper widget` bakes it into
   the widget, `Run test` fetches the page through the launcher and shows the first values or
   the exact error.
3. **HTML / JavaScript template** — the full source, monospace, multi-line.
4. **Live preview** — the widget rendered below the editor, re-loading as you type.
5. **Save** commits; **Cancel**/Back discards.

The same popup sets the label, the icon image (system file picker), the accent colour, the
column span and the home page.

## Widget JavaScript bridge

Widgets run in a WebView with `tileTV` injected:

```js
tileTV.fetchText('https://example.com/prices', 120)   // cache seconds, CORS-free
tileTV.fetchJson('https://api.example.com/data')
tileTV.scrape('https://news.ycombinator.com/', '.titleline > a')  // array of elements
tileTV.text(node)  tileTV.html(htmlString)
window.TileTV.openApp('com.netflix.ninja')
window.TileTV.log('debug')                            // logcat tag TileTVWidget
```

Fetches happen in the launcher process, so a widget is not limited by the target's CORS headers.
Each widget is its own WebView and its own JS realm, so one broken script cannot take down the
launcher; widget errors land in logcat under `TileTVWidget`.

## Chart tiles

`Settings → Widgets → Trading charts`: Source (TradingView public embed — no key, or GoCharting
terminal), Symbol (`NSE:NIFTY`, `NASDAQ:AAPL`, `BINANCE:BTCUSDT`, `SP:SPX`…), interval
(1m–1W) and style (candles/bars/line/area). Presets add BTC/USD, S&P 500 and NIFTY 50 in one
press. Open a chart tile for the full-screen chart where pan, zoom, crosshair, indicators and the
drawing toolbar are available; the small tile hides toolbars automatically.

## Live market tiles

Crypto from CoinGecko, stocks/ETFs/indices from Yahoo Finance — no API keys. Price, day change
and a sparkline, refreshed every 15–600 s (`Settings → Layout`).

## Backup and restore

`Settings → Backup`:

- **Export to file** writes `tile-tv-backup-YYYYmmdd-HHmmss.json` to the app's external files dir
  (`Android/data/com.tilelauncher.tv/files/`) and shows the path — `adb pull` it off the TV.
- **Copy JSON** puts the same document on the clipboard.
- **Import from URL** fetches a backup (host it anywhere).
- **Import pasted JSON** restores from a pasted document.

The file contains pages, tiles, widget scripts, ticker sources and bottom-bar slots. Session
cookies and notification data are never included.

## Project layout

```
app/src/main/java/com/tilelauncher/tv/
  MainActivity.kt              HOME activity, Bluetooth permission, theme
  LauncherState.kt             config + apps + ticker/market/slot loops + backup helpers
  AlertListenerService.kt      optional notification listener for the Alerts chip
  data/
    Model.kt                   Tile, TickerSource, MetricSlot, Banner/BottomBar, LauncherConfig
    ConfigStore.kt             JSON in SharedPreferences
    ScrapeEngine.kt            HTTP/session/cached fetcher + CSS/XPath/JS extraction
    XPath.kt                   dependency-free XPath subset over jsoup
    JsExtractor.kt             Rhino sandbox + jsoup bridge (TV.select, TV.matchAll, …)
    NewsSource.kt              RSS/Atom/JSON/HTML auto parsing
    MarketSource.kt            CoinGecko + Yahoo Finance quotes
    NetworkSpeed.kt            TrafficStats sampler
    MarketSession.kt           NSE/NYSE/LSE/CRYPTO open/closed
    DeviceStatus.kt            network, Bluetooth, input devices
    Alerts.kt                  notification store shared with the status bar
    AppsRepository.kt          installed apps, icons, banners, launching
    Backup.kt                  export/import helpers
    Presets.kt                 starter ticker/slot snippets
    WidgetImport.kt            widgets.json pack import
  ui/
    HomeScreen.kt              status bar, page tabs, grid, bottom bar, overlays
    StatusBar.kt               chips, market sessions, alerts panel
    BottomBar.kt               network speed + metric slots
    NewsBanner.kt              multi-item coloured marquee
    Tiles.kt                   app/folder/market/web tiles
    AppDrawerOverlay.kt        All Apps with search and banners
    Components.kt              TvTile/TvButton/StepperRow/TvTextField, pointerTap, TextInputState
    CustomizeOverlay.kt        the settings hub (Layout/Pages/Tiles/Banner/Bottom/Widgets/Backup)
    SourceForms.kt             ticker source + slot editors, session sign-in overlay
    TileEditorOverlay.kt       widget customiser (templates, scrape, test runner, preview)
    ChartControls.kt           chart provider/symbol/interval/style pickers
    WidgetTemplates.kt         generated starter widgets
    FolderOverlay.kt           folder contents
    AppPickerOverlay.kt        multi-select app picker
    Theme.kt                   Dark / Midnight / Light palettes
  web/WebWidget.kt             WebView host + tileTV bridge
app/src/main/assets/widgets/   clock, markets, weather, blank HTML starters
docs/day-trader-setup.md       worked examples: XPath ticker, JS ticker, P&L slot, custom widget
widgets.example.json           widget pack sample
```

## Android 11 TV gotchas this launcher handles

- **Package visibility** — `queryIntentActivities` is filtered on API 30+; the manifest declares
  `<queries>` for `LAUNCHER`, `LEANBACK_LAUNCHER` and `HOME` (plus `QUERY_ALL_PACKAGES` for TV
  boxes that hide launcher activities).
- **Cleartext HTTP** — `usesCleartextTraffic="true"`, so `http://192.168.x.x:8080/api` scrape
  targets work. Use HTTPS for anything credential-bearing.
- **WebView lifetime** — one WebView per widget, destroyed in `onRelease`; previews are not
  focusable; cookies are shared through a single `CookieManager`.
- **Background throttling** — all refresh work runs in coroutine loops owned by the activity's
  composition, on `Dispatchers.IO`, with 8–15 s timeouts and cached fallbacks.
- **Keys** — `DPAD_CENTER`/`ENTER` select, `MENU` opens context actions, `BACK` closes the top
  overlay; single-key shortcuts are suspended while a text field has focus.
- **Remote typing is slow** — that's why every source can be tested on-screen, widget packs can
  be imported from a URL, and layouts can be restored from a URL or clipboard.

## Verification status

`gradle :app:assembleDebug` builds the APK. The XPath engine, the Rhino JS extractor (including
the timeout guard) and the generated widget scripts were exercised outside the UI with a JVM
harness and `node --check`. The Compose UI, WebView widgets, status bar polling, session login
and the scrapers themselves have **not** been run on a TV or emulator in this environment.
