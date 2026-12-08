# Tile TV — an Android TV launcher with tiles, widgets and a news banner

A replaceable Android TV home screen (Kotlin + Jetpack Compose, `minSdk 24`, `targetSdk 34`).
Everything on the home screen is a **tile** you place yourself: app shortcuts, folders,
live market tiles, and **HTML/JavaScript widgets you write**.

## What it does

| Feature | Where |
| --- | --- |
| App tiles, folder tiles | Home grid |
| Live market tiles (crypto + stocks) with sparkline, auto-refresh | Home grid |
| Web/JS widget tiles (WebView, full DOM + JS + network) | Home grid |
| Moving news banner (RSS/Atom feeds + your own lines + live quotes) | Top of home screen |
| Rows 1–6, icon size 60–200 %, reorder / delete / add tiles | Customize → Layout / Tiles |
| Themes: Dark (default), Midnight (AMOLED black), Light | Customize → Layout |
| Widget pack import from a URL (`widgets.json`) | Customize → Widgets |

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

Then pick **Tile TV Launcher** in *Settings → Device Preferences → Home screen*
(or press Home and choose it). The app declares `category.HOME` + `category.LEANBACK_LAUNCHER`.

Debug builds are signed with the debug keystore — fine for sideloading, generate your own
release keystore before publishing.

## Using it with a remote

| Key | Action |
| --- | --- |
| D-pad | move focus between tiles |
| OK / Enter | open app, folder, widget or market tile |
| MENU (or `C`) | open Customize; on a focused tile it jumps straight to that tile's editor |
| Back | close the overlay on top |

## Customizing

**Customize → Layout** — rows visible (1–6, extra tiles scroll), icon size (the grid reflows to
fewer columns as icons grow), theme, labels on/off, clock on/off, market refresh interval.

**Customize → Tiles** — add an app, a folder, a market tile or a web widget; reorder with ◀ ▶;
**Edit** changes the label, how many columns a widget spans, the market symbols, the folder
contents, or the widget's HTML/JS.

**Customize → Banner** — paste any RSS/Atom feed URLs (one per line), add your own ticker lines,
set the scroll speed and refresh interval. Live market quotes are appended to the same ticker.

**Customize → Widgets** — start from a template (Clock, Markets, Weather, Blank) or import a
widget pack URL.

## Writing your own widgets

A widget is one HTML document with inline CSS/JS. It runs in a WebView with JavaScript, DOM
storage and network access enabled, on a transparent background, so it blends into the tile.

- `clock.html` — time/date, updates every second
- `markets.html` — CoinGecko price + canvas sparkline, refreshes each minute
- `weather.html` — open-meteo current conditions (change `LAT` / `LON`)
- `blank.html` — minimal starter

Edit them in **Customize → Tiles → Edit**, with a live preview under the editor.

Bridge exposed to widgets:

```js
window.TileTV.openApp('com.netflix.ninja');  // launch an app from JS
window.TileTV.log('debug message');          // shows up in logcat as TileTVWidget
```

Press OK on a widget tile to open it full screen where the remote can interact with it.

### Importing widgets you author on a PC

Host a JSON file (see [`widgets.example.json`](widgets.example.json)) anywhere:

```json
{ "widgets": [ { "title": "Crypto", "span": 2, "html": "<!doctype html>…" } ] }
```

then **Customize → Widgets → Import widgets** with its URL. Widgets with the same title are
replaced, new ones are added — that is the practical editing loop for TV (typing code with a
remote is slow).

## Data sources (no API keys)

- Headlines: RSS/Atom, parsed with a tolerant extractor (`NewsSource.kt`)
- Crypto: `api.coingecko.com` markets endpoint (price, 24 h change, 7 d sparkline)
- Stocks/ETFs/indices: `query1.finance.yahoo.com` chart endpoint (`AAPL`, `NVDA`, `^GSPC`)

Everything degrades to "—" or "offline" when the network is down; the launcher never blocks.

## Project layout

```
app/src/main/java/com/tilelauncher/tv/
  MainActivity.kt            launcher activity (HOME intent)
  LauncherState.kt           config + apps + news/market refresh loops
  data/                      models, JSON persistence, apps, RSS, markets, widget import
  ui/                        home screen, tiles, banner, customize panel, editors
  web/WebWidget.kt           WebView host + JS bridge
app/src/main/assets/widgets/ starter widget HTML
widgets.example.json         widget pack sample
```

State is a single JSON document in SharedPreferences (`tile_tv_config` / `layout_v1`), so a
layout can be backed up or restored by copying that value.
