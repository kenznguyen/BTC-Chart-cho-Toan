# Design: BTC Chart Android V1

Status: proposed

## Intent and why

Create a new Android app focused on one job: reliably viewing **BTCUSDT.P** candlestick charts with live Binance Futures data. It should feel familiar to TradingView users without cloning TradingView's full product, licensing, accounts, trading, or breadth of symbols.

The requester chose V1 as **chart viewing only**, with **Binance Futures realtime data**, **six main timeframes** (`1m`, `5m`, `15m`, `1h`, `4h`, `1D`), and **specific indicators to add later**. Keep the first implementation small and testable, but do not block future indicators behind a hard-coded chart UI.

## Goals

- Show `BTCUSDT.P` as an alias for Binance Futures `BTCUSDT` perpetual contract.
- Show OHLCV candlesticks with historical candles plus realtime updates of the current/new candle.
- Support timeframes: `1m`, `5m`, `15m`, `1h`, `4h`, `1D`.
- Support timeframe selection, pan, zoom, latest-price display, and clear connection/loading/error states.
- Keep live updates stable across pause/resume, network loss, and reconnect.
- Preserve a simple native Android experience: no web page, no TradingView widget, no account, no trading.
- Make indicator addition a later small slice; no concrete indicator list is chosen yet.
- Keep data mapping, candle merging, timeframe mapping, formatting, and later indicator calculations pure Kotlin and unit-tested.

## Non-goals

- No order entry, order book, account linking, portfolio, PnL, leverage, or exchange authentication in V1.
- No full TradingView feature parity.
- No multi-symbol watchlist, drawings, layouts, alerts, social features, backtesting, or broker integrations in V1.
- No offline trading or offline completeness; cached data may be shown if implemented, but network is required for fresh data.
- No concrete indicator list in this design; indicators are explicitly deferred.

## Anti-goals

- Do not produce a fake TradingView clone that hides unsupported features.
- Do not silently mix exchange/symbol aliases or timeframe semantics.
- Do not ship a chart that only works on seeded sample data.
- Do not require API keys, secrets, or user credentials for public market data.
- Do not let rendering code own networking or candle merging logic.
- Do not overbuild multi-module architecture, Room persistence, or custom charting plugins before needed.
- Chart rendering uses an existing Android Compose charting library; no custom renderer.

## Constraints

- Android-only V1.
- Kotlin + Jetpack Compose, single `app` module initially; package layout inside it.
- Use the AntiGem `adev-new compose` template and `adev` build wrapper.
- Android projects live under `~/AndroidProjects`, not `/sdcard`.
- Build debug APKs by default; do not clean as routine.
- Keep `.antigem/run.json` in sync for Android Development Run panel.
- Public market data only. No API keys or secrets.
- Binance Futures public REST + WebSocket is the proposed data source. Verify current official Binance docs and exact endpoints/interval strings before implementation; this document does not assume a version.
- TradingView alias `BTCUSDT.P` is UI alias; exchange symbol mapping must be explicit and tested.
- Network failure must not crash the app; show stale/last-loaded data if present plus reconnecting/error state.
- Respect Android lifecycle; stop or pause live work when appropriate and recover on resume.
- No arm64-only workaround changes unless requested; AntiGem builds arm64 by default.

## Approaches considered

### Approach A — Kotlin + Compose + custom rendering (rejected by requester)

Single Android app; Binance Futures public data; small `Candle` model; in-memory chart state; `Canvas` rendering; pure Kotlin candle merge/timeframe logic; simple connection state. Indicators can later be pure functions rendered over existing chart data.

Trade-off: no licensing or heavy charting dependency, full control and tests; chart rendering must be implemented carefully. Rejected in favor of an existing charting library.

### Approach B — Kotlin + Compose + existing charting library (chosen)

Use **Vico 3.4.0** (`com.patrykandpatrick.vico:compose`) for rendering and chart interaction. Vico is Apache-2.0 licensed, supports Jetpack Compose/Compose Multiplatform, Android `minSdk` at least 23, and has `CandlestickCartesianLayer`, `CartesianChartHost`, `CartesianChartModelProducer`, `rememberCandlestickCartesianLayer`, `rememberCartesianChart`, scroll state, and zoom state. `CartesianChartModelProducer` updates run in transactions, are generated off main thread, and should not be replaced; keep producer in `ChartViewModel`. `CartesianChartHost` handles scroll and zoom and shows placeholder when no data. Use `CandlestickCartesianLayerModel`/`candlestickModel` with explicit x/time ordering; store volume in app domain and render volume separately only if needed. Keep Binance data mapping, reconnect, candle merge, and indicator logic outside Vico.

Trade-off: less rendering code, but must pin Vico version, read current docs before coding, test realtime transaction ordering, and not leak Vico types into domain/data. Existing app Android `minSdk 24` satisfies Vico requirement. No Material 2/3 Vico module is required unless requested; only add `vico-compose`. Future indicators can use Vico `CartesianLayer`s or domain outputs after concrete requirements.

Sources checked current official docs on 2026-12-05:

- `https://guide.vico.patrykandpatrick.com/getting-started.md`
- `https://guide.vico.patrykandpatrick.com/cartesian-charts/candlestickcartesianlayer.md`
- `https://guide.vico.patrykandpatrick.com/cartesian-charts/cartesiancharthost.md`
- `https://guide.vico.patrykandpatrick.com/cartesian-charts/cartesianchart.md`
- `https://guide.vico.patrykandpatrick.com/cartesian-charts/cartesianchartmodelproducer.md`
- `https://github.com/patrykandpatrick/vico` (Apache-2.0 license)
- `https://repo1.maven.org/maven2/com/patrykandpatrick/vico/compose/maven-metadata.xml` (`3.4.0` artifact present; `3.4.0-next.*` exists but stable `3.4.0` chosen; no `3.4.0` Android-specific version question because artifact is Android/Compose Multiplatform `com.patrykandpatrick.vico:compose`)

### Rejected — full TradingView clone or TradingView WebView widget

Not suitable for a small V1: larger scope, licensing/network constraints, less control, harder offline testing, and does not satisfy a native Android chart-only goal.

## Chosen how

### Project identity (builder calls)

- Project name: `btc-chart-android`.
- Location: `~/AndroidProjects/btc-chart-android`.
- Package/application id: `com.example.btcchart`; can change before scaffolding if requested.
- Display symbol: `BTCUSDT.P`; exchange symbol: `BTCUSDT`; market type: Binance USDT-margined perpetual futures.
- Template: `adev-new compose ~/AndroidProjects/btc-chart-android --package com.example.btcchart --name "BTC Chart"`.

### Architecture

Single-module Compose app with clear packages; no extra Gradle modules initially:

```text
app/src/main/java/com/example/btcchart/
  MainActivity.kt                 # Compose entry point
  ui/                             # screens, theme, reusable composables
  chart/                          # Vico Compose adapter, scroll/zoom state, chart wrapper
  domain/                         # Candle, timeframe, chart state; pure Kotlin types
  data/                           # Binance REST/WebSocket repository, DTOs, mapping, reconnect
  indicators/                     # deferred; pure calculations added after list is known
app/src/test/java/com/example/btcchart/  # JVM unit tests for pure logic and fake repository tests
app/src/androidTest/                     # deferred instrumented tests
docs/superpowers/specs/                  # design/plans
```

Key pieces:

- `Candle`: `symbol`, `interval`, `openTime`, `closeTime`, `open`, `high`, `low`, `close`, `volume`, `isClosed`. Timestamps are epoch milliseconds (`Long`); `interval` is app `Timeframe`; price/volume are `Double` for chart rendering; `isClosed` comes from exchange kline closed status. Dedupe/merge key is `(symbol, interval, openTime)`.
- `Timeframe`: explicit app enum mapped to exchange interval strings.
- `ChartViewModel`: exposes `StateFlow<ChartUiState>`; UI is stateless where practical.
- `CandleRepository`: history + live `Flow`; networking separate from rendering.
- `BinanceFuturesCandleRepository`: maps exchange DTOs to `Candle`; merges/dedupes by `openTime`; sorts; handles current candle updates; reconnects; no mutation of rendered lists.
- `CandlestickChart`: Compose wrapper around Vico `CartesianChartHost` + `CandlestickCartesianLayer`; pan/zoom via `VicoScrollState`/`VicoZoomState`; app owns timeframe, data, connection state, and latest-price display; no networking in chart composable.
- `ChartViewModel` owns `CartesianChartModelProducer`, updates it in `runTransaction { candlestickModel(...) }`; producer is not replaced; model updates derive from Vico-provided args, not side-channel reads.
- `ChartUiState`: candles, selected timeframe, loading/refreshing, connection state, error, last update time.
- Future `Indicator` pure calculation can output overlay/oscillator series from candles; no Vico types in domain/data; map app indicator outputs to Vico layers in `chart/`.
- Charting dependency: `implementation(libs.vico.compose)`, version `vico = "3.4.0"` in `gradle/libs.versions.toml`, `com.patrykandpatrick.vico:compose`. Adding this dependency is part of approved Approach B, still verify project build afterward; do not add `compose-m2`, `compose-m3`, or `compose-glance` unless needed.

### Data behavior

- Initial load: recent history for `BTCUSDT` + selected interval.
- Live updates: update current candle or append new candle; preserve ordering; ignore duplicates; handle reconnect without duplicating candles.
- Historical paging: deferred unless needed; initial recent history only in V1.
- In-memory only in V1; no Room yet.
- Offline: show clear error/stale state; retry on resume/reconnect; no fabricated candles.
- Exact REST/WebSocket endpoint names, rate limits, reconnect backoff, and payload fields must be checked against current official Binance docs before coding.

### Commands

After scaffolding, use these from project root:

```sh
adev ./gradlew assembleDebug --console=plain
adev ./gradlew testDebugUnitTest --console=plain
adev ./gradlew lint --console=plain
```

APK output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

First build may download Gradle/Android dependencies and take 5–15 minutes on phone; run with long timeout; do not start parallel Gradle builds. Before any later install, verify output exists. Build debug first. Release only if requested. Before creating/installing anything or changing configuration, show plan and verify afterward.

### Project structure

Follow the generated template; keep generated Gradle versions from `adev-new`, use version catalog `gradle/libs.versions.toml`, and avoid invented versions. Generated AndroidX/Kotlin versions remain as generated; add only verified Vico `3.4.0`. Keep `.antigem/run.json`, normal Android `.gitignore`, and no secrets.

`.antigem/run.json` should keep generated commands, including build debug, build/install/open if template provides it, and install with Android installer. Update if app id or commands change.

### Code style

- Kotlin official style; meaningful names; no force unwraps; no magic exchange strings; no hard-coded UI copy where resources are appropriate.
- Immutable UI state; state hoisting; small composables; no networking inside chart composables.
- Domain/data logic has no Android UI or Vico dependencies; pure Kotlin where possible.
- Keep code minimal; no abstraction for hypothetical indicators beyond the actual next indicator requirements.
- Add one small test for non-trivial logic. Example shape:

```kotlin
enum class Timeframe(val exchangeInterval: String) {
    M1("1m"), M5("5m"), M15("15m"), H1("1h"), H4("4h"), D1("1d");
}

data class Candle(
    val symbol: String,
    val interval: Timeframe,
    val openTime: Long,   // epoch ms
    val closeTime: Long,  // epoch ms
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val isClosed: Boolean,
)
```

### Testing strategy

- JVM unit tests with JUnit for timeframe mapping, Binance DTO mapping, candle sorting, dedupe, current-candle merge, gap/reconnect behavior, price/volume formatting, `Candle`→Vico model conversion, transaction ordering, scroll/zoom state wiring, and later indicator calculations.
- Fake repository tests for `ChartViewModel`: initial loading, success, empty, error, retry, timeframe switch, lifecycle/reconnect.
- No network in unit tests.
- Android Compose smoke/instrumented tests deferred; manual Android check for real Binance data, pan/zoom, offline, and reconnect before completion.
- Verification commands: `assembleDebug`, `testDebugUnitTest`, `lint`; after changes, rerun relevant checks and inspect results honestly.

### Boundaries

- **Always:** show plan before changing configuration/scaffolding; verify after; run available relevant checks; no secrets; preserve user work; no trading; no unsupported claims; no hidden actions.
- **Ask first:** adding dependencies beyond approved Vico `3.4.0`, changing package/project name, release signing, persistence/Room, full TradingView licensing, trading/accounts, other symbols, other exchanges, removing scope.
- **Never:** commit secrets/API keys; fake live data in production; weaken tests; delete user files; use root/adb/shizuku unless user asks; build release unless asked; build other ABIs unless explicitly approved.

## Left to builder

- Exact Compose/Kotlin/Gradle versions generated by current `adev-new`.
- Exact UI spacing, colors, axis density, and touch sensitivity within accessible usability.
- Reconnect/backoff constants after checking Binance limits.
- Safe test fixture values and pure Kotlin test details.
- Exact indicator API after concrete indicator list arrives.
- Whether persistent cache is worth adding later.

## Open questions / deferred

- **Concrete indicators:** deferred by requester; not blocking chart V1. Need list + parameters before indicator implementation.
- Charting library chosen: Vico 3.4.0 `com.patrykandpatrick.vico:compose`, Approach B. No full TradingView licensing.
- No requirement for order book/watchlist/trading in V1.
- No requirement for persistent offline cache in V1.

## Verification checkpoints

1. Scaffold new project, inspect generated files, check Android setup status, show plan, build empty app once, rerun relevant checks after changes.
2. Add `Candle`/timeframe mapping tests; render fake candles; verify no network in unit tests.
3. Verify official Binance docs; integrate public REST history + WebSocket realtime for `BTCUSDT`; test mapping/merge/reconnect with real data manually.
4. Verify timeframe switching, pan/zoom, latest price, offline/error/retry, Android pause/resume, and no duplicate candles.
5. Add concrete indicator slice only after user supplies list/parameters; test pure calculations and rendering.

## Task 3 Binance verification (checked 2026-12-05)

Scope: official Binance sources only (`developers.binance.com`, official `binance/*` GitHub repos, live public `fapi.binance.com`). No blogs/StackOverflow. No endpoint implementation in Task 3.

### Sources actually read

- `https://developers.binance.com/docs/derivatives/usds-margined-futures/general-info.md` — official USDⓈ-M Futures General Info raw markdown: REST base `https://fapi.binance.com`; testnet `https://demo-fapi.binance.com`; testnet WS `wss://demo-fstream.binance.com`; all timestamps in **milliseconds**; responses ascending oldest-first; `429` on rate-limit breach; `X-MBX-USED-WEIGHT-(intervalNum)(intervalLetter)` headers; recommendation to prefer WebSocket market data over REST polling.
- `https://developers.binance.com/en/docs/products/derivatives-trading-usds-futures/websocket-market-streams/Connect.md` — official USDⓈ-M Futures market-stream Connect raw markdown: WS base `wss://fstream.binance.com` (routed `/market` for regular market data; kline streams are market data); `ws` mode `/ws/<streamName>` and `stream` mode `/stream?streams=...`; **stream symbols are lowercase**; combined wrapper `{"stream":...,"data":...}`; connection valid 24 h; server ping every 3 min / pong within 10 min; 10 incoming messages/s per connection; max 1024 streams/connection.
- `https://developers.binance.com/en/docs/llms.txt` — official docs catalogue: USDⓈ-M Futures REST endpoint `GET /fapi/v1/klines` ("Kline/Candlestick Data") and WS market stream `POST /{symbol}@kline_{interval}` ("Kline/Candlestick Streams") exist in the current docs.
- `https://raw.githubusercontent.com/binance/binance-spot-api-docs/master/rest-api.md` — official Binance docs repo: Kline/Candlestick data `GET /api/v3/klines`; interval enum includes `1m`, `5m`, `15m`, `1h`, `4h`, `1d` (case-sensitive); `limit` default 500 / max 1000 (Spot); documented 12-field array: `[0]` open time ms, `[1]` open, `[2]` high, `[3]` low, `[4]` close, `[5]` volume, `[6]` close time ms, `[7]` quote volume, `[8]` trades, `[9..11]` taker/ignore; timestamps in ms.
- `https://raw.githubusercontent.com/binance/binance-spot-api-docs/master/web-socket-streams.md` — official Binance docs repo: stream `<symbol>@kline_<interval>`; payload `e` event type, `E` event time, `s` symbol, `k` object with `k.t` start ms, `k.T` close ms, `k.s` symbol, `k.i` interval, `k.o/k.c/k.h/k.l/k.v` OHLCV strings, `k.x` "Is this kline closed?", plus `n/q/V/Q/B`; `1d` is a supported interval; update speed 2000 ms for non-`1s` intervals.
- `https://raw.githubusercontent.com/binance/binance-api-postman/master/collections/Binance%20Derivatives%20Trading%20USDS%20Futures%20API.json` — official Postman collection: USDⓈ-M `{{url}}/fapi/v1/klines` with query params `symbol=BTCUSDT`, `interval=1m`, `limit`.
- `https://raw.githubusercontent.com/binance/binance-futures-connector-java/main/src/test/java/examples/um_futures/market/Klines.java` and `.../websocket/KlineStream.java` — official connector examples: `symbol=BTCUSDT`, `interval=1m`; WS `klineStream("btcusdt", "1h", ...)` (lowercase symbol URL).
- Live official public endpoint `https://fapi.binance.com/fapi/v1/klines?symbol=BTCUSDT&interval=1d&limit=1` returned HTTP 200 with a 12-element kline array: `[1796428800000,"...","...","...","...","...",1796515199999,...]` — confirms Futures REST array positions/epoch-ms and that `BTCUSDT` + `1d` are valid. Values are only verification evidence; **not** used as app/test fixtures.

### Verified for mapping

- REST kline is a positional 12-element array; open time `Long` ms at index 0, OHLCV numeric strings at 1–5, close time `Long` ms at index 6; extra trailing fields are ignored.
- WS kline event: `E` is event time and must **not** order candles; candle times are `k.t`/`k.T` epoch ms; `k.s`/`k.i` identify symbol/interval; OHLCV are `k.o/k.h/k.l/k.c/k.v`; `k.x` is the closed flag; interval `1d` maps to app `D1`.
- Futures REST base `https://fapi.binance.com`; Futures market-data WS base `wss://fstream.binance.com` with lowercase symbol in stream names; 24 h connection lifetime, ping/pong, 10 msg/s, 1024 streams per connection — reconnect/backoff constants are Task 4's concern, no endpoint is coded here.
- `BTCUSDT.P` is a display alias only; exchange symbol is exactly `BTCUSDT` (Postman + connector + live endpoint).

### UNVERIFIED (explicit)

- The USDⓈ-M Futures prose pages `Kline/Candlestick Data` and `Kline/Candlestick Streams` on `developers.binance.com` returned an anti-bot challenge/SPA shell (no raw `.md` for those routes). Futures-specific wording for REST `limit` maximum/weight and WS field prose were **not read directly**; the mapping relies on the equivalent official Spot docs schema plus the Futures live response. Do not assert a Futures `limit` maximum or weight in code/comments.
- No reconnect backoff/retry timing numbers were present in the read pages; Task 4 must choose conservative constants and re-check the official reconnect guidance before adding networking.

## Task 4 Binance re-check (2026-12-05, official sources only)

Re-checked before writing repository code. Sources actually read:

- `https://developers.binance.com/docs/derivatives/usds-margined-futures/general-info.md` — REST base `https://fapi.binance.com`; responses ascending oldest-first; all timestamps in milliseconds; `429` on rate-limit breach; `Retry-After` header and "must back off" guidance; IP bans for repeated violations.
- `https://developers.binance.com/en/docs/products/derivatives-trading-usds-futures/websocket-market-streams/Connect.md` — WS base `wss://fstream.binance.com` with **routed** `/public`, `/market`, `/private` entry points; `ws` mode `/ws/<streamName>`; lowercase stream symbols; kline is a `/market` channel; 24 h connection lifetime; server ping every 3 min with pong required within 10 min; 10 incoming messages/s; 1024 streams per connection.
- `https://developers.binance.com/en/docs/products/derivatives-trading-usds-futures/websocket-market-streams/Important-WebSocket-Change-Notice.md` — kline stream `<symbol>@kline_<interval>` is explicitly listed under `/market`; legacy unrouted URLs receive only `/public` after 2026-04-23, so the repository uses `wss://fstream.binance.com/market/ws/btcusdt@kline_<interval>`.
- `https://developers.binance.com/en/docs/llms.txt` — current catalogue lists `GET /fapi/v1/klines` and `POST /{symbol}@kline_{interval}` for USDⓈ-M Futures.
- `https://raw.githubusercontent.com/binance/binance-api-postman/master/collections/Binance%20Derivatives%20Trading%20USDS%20Futures%20API.json` — official collection: `/fapi/v1/klines` with `symbol=BTCUSDT`, `interval`, `limit`.
- `https://raw.githubusercontent.com/binance/binance-spot-api-docs/master/rest-api.md` — kline array positions 0/1–5/6, ms times, intervals `1m,5m,15m,1h,4h,1d`, `limit` default 500 / max 1000 (**Spot**), `429`/`Retry-After` back-off rule.
- `https://raw.githubusercontent.com/binance/binance-spot-api-docs/master/web-socket-streams.md` — `<symbol>@kline_<interval>` payload fields including `k.x` closed flag, `k.t`/`k.T` ms; stream symbols lowercase.

Verified for the repository: REST base/path, symbol/interval query names, epoch-ms, 12-field row shape, lowercase WS stream name, `/market` route, `k.x`, and the requirement to back off on `429`. Not asserted from docs: Futures-specific `limit` max/weight (Spot value is not reused), and any fixed reconnect/backoff duration. The implemented 1 s → 30 s capped exponential backoff is an **app policy**, not a Binance-documented number.

UNVERIFIED remains (same as Task 3): the Futures prose pages `Kline/Candlestick Data` and `Kline/Candlestick Streams` still serve an SPA shell / raw `.md` is unavailable, so Futures-specific `limit` maximum, weight, and field prose were not read directly. No real Binance integration is claimed until Task 8; unit tests use only a fake transport.
