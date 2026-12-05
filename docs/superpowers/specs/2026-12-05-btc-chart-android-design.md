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
