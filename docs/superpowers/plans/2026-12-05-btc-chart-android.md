# BTC Chart Android V1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a native Android chart-only app for Binance Futures `BTCUSDT` perpetual (`BTCUSDT.P`) with realtime OHLCV candles, six timeframes, and Vico rendering; no trading.

**Architecture:** Single `app` module, Kotlin + Jetpack Compose. Pure Kotlin domain and Binance mapping; repository emits candle/stream events; `ChartViewModel` owns immutable state and Vico `CartesianChartModelProducer`; `CandlestickChart` renders via Vico; networking stays outside UI. Source spec: `/data/user/0/ai.antigem/files/usr/tmp/opencode/2026-12-05-btc-chart-android-design.md`; after scaffolding copy it to `docs/superpowers/specs/2026-12-05-btc-chart-android-design.md` and copy this plan to `docs/superpowers/plans/2026-12-05-btc-chart-android.md`.

**Tech Stack:** Kotlin, Jetpack Compose, Android minSdk 24, generated AndroidX/Kotlin/AGP/Gradle versions, Vico 3.4.0 `com.patrykandpatrick.vico:compose`, `adev-new compose`, `adev`, JUnit tests. Proposed additional dependency pending plan approval: OkHttp `com.squareup.okhttp3:okhttp:5.5.1` for REST + WebSocket; no MockWebServer/no serialization library; JSON parsing uses Android `org.json`, pure mapping separated for JVM tests.

## Global Constraints

- Standing instruction: **show plan before changing configuration/scaffolding; verify after installing/changing anything**. This plan must be reviewed before execution.
- New project path `~/AndroidProjects/btc-chart-android`; `adev-new compose` target must be empty; project `btc-chart-android`; package/applicationId `com.example.btcchart`; display name `BTC Chart`.
- Platform Android-only; Kotlin + Jetpack Compose; generated template versions unchanged except verified Vico; Java 17; `minSdk=24`; no release signing; debug APK default.
- Android-only builds arm64-v8a via AntiGem; do not add other ABIs.
- `adev-new compose ~/AndroidProjects/btc-chart-android --package com.example.btcchart --name "BTC Chart"`.
- `adev ./gradlew assembleDebug --console=plain`; `adev ./gradlew testDebugUnitTest --console=plain`; `adev ./gradlew lint --console=plain`.
- First build may download Gradle/Android dependencies and take 5–15 minutes; use long timeout; do not run parallel Gradle builds; do not clean routinely.
- `.antigem/run.json` keep generated commands; update app id/build commands if changed; no secrets.
- `INTERNET` permission required.
- Display alias `BTCUSDT.P`; exchange symbol `BTCUSDT`; Binance USDT-margined perpetual futures; no API key; public data only; no authentication; no trading/order book/watchlist.
- V1 timeframes exactly `1m`, `5m`, `15m`, `1h`, `4h`, `1D`; app names `M1`, `M5`, `M15`, `H1`, `H4`, `D1`; exchange intervals `1m`, `5m`, `15m`, `1h`, `4h`, `1d`.
- `Candle` full shape: `symbol: String`, `interval: Timeframe`, `openTime: Long`, `closeTime: Long`, `open: Double`, `high: Double`, `low: Double`, `close: Double`, `volume: Double`, `isClosed: Boolean`; epoch-ms `Long`; key `(symbol, interval, openTime)`.
- `OHLCV` includes volume in domain; Vico candlestick model uses OHLC only unless volume layer later.
- Vico only added module `com.patrykandpatrick.vico:compose`, `vico=3.4.0`; no `compose-m2`, `compose-m3`, `compose-glance`, custom renderer, or TradingView widget.
- No persistent cache/Room; in-memory only; offline shows stale/error + retry; no offline completeness; no fabricated candles.
- No concrete indicators in V1; specific indicators deferred; no extra indicator abstraction before list/parameters.
- No extra dependencies besides Vico already approved and OkHttp listed above pending plan approval; no secrets; no root/adb/shizuku unless user asks.
- Verify current official Binance Futures docs before coding exact REST/WebSocket endpoint names, interval strings, payload fields, limits, rate limits, reconnect rules; mark unverified if docs cannot be fetched. Binance `org.json` payload parsing isolated from pure mapping.
- Vico docs checked 2026-12-05: `CandlestickCartesianLayer`, `CartesianChartHost`, `CartesianChartModelProducer`, `rememberCandlestickCartesianLayer`, `rememberCartesianChart`, `VicoScrollState`, `VicoZoomState`, `candlestickModel`, `runTransaction`, minSdk 23, Apache-2.0. Keep Vico types out of domain/data.
- Use TDD for non-trivial logic; no weakening tests; no fake production data.
- Code style Kotlin official; immutable UI state; state hoisting; no force unwrap; no magic exchange strings; small files; `Double` chart values not trading precision.

## Review Focus

- **Malformed Binance kline payload** (missing field, non-numeric string, null, wrong array length, unknown symbol/interval): skip invalid event without crashing; keep last valid candles; pinned in Task 3 tests.
- **Duplicate/out-of-order current-candle updates** (same key repeated, older open after newer, open after closed, duplicate history + live): deterministic merge, no duplicate key, closed not overwritten by stale open; pinned in Task 2 and Task 4 tests.
- **Disconnect/reconnect/gap + offline** (WebSocket close, network failure, REST refresh after reconnect, pause/resume, no network): retain stale candles, show reconnecting/error, retry, no duplicates, reconcile history; pinned in Task 4 and Task 5 tests.
- **Empty initial history / no data** (empty REST response, no live events, invalid all rows): no fake candles; placeholder + loading/error/empty state; pinned in Task 6 and Task 7 tests.
- **Timeframe switch with in-flight old work** (switch `1m`→`4h`, old REST/live events arrive late, repeated switching): cancel old collector, ignore stale events, reset producer for selected interval, no cross-interval contamination; pinned in Task 5 tests.

---

### Task 1: Scaffold new project + verify baseline

**Files:**
- Create: `~/AndroidProjects/btc-chart-android/` via `adev-new compose`.
- Create: `~/AndroidProjects/btc-chart-android/app/src/main/java/com/example/btcchart/`.
- Create: `~/AndroidProjects/btc-chart-android/app/src/test/java/com/example/btcchart/`.
- Create: `~/AndroidProjects/btc-chart-android/docs/superpowers/specs/2026-12-05-btc-chart-android-design.md`.
- Create: `~/AndroidProjects/btc-chart-android/docs/superpowers/plans/2026-12-05-btc-chart-android.md`.
- Modify: `~/AndroidProjects/btc-chart-android/app/build.gradle.kts`.
- Modify: `~/AndroidProjects/btc-chart-android/gradle/libs.versions.toml`.
- Modify: `~/AndroidProjects/btc-chart-android/app/src/main/AndroidManifest.xml`.
- Modify: `~/AndroidProjects/btc-chart-android/.antigem/run.json`.
- Keep generated: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/wrapper/*`, `app/src/main/res/*`, `app/src/main/java/com/example/btcchart/MainActivity.kt`.

**Interfaces:** Consumes approved plan; produces empty working project + Vico dependency + `ChartViewModel` location ready. No app logic yet.

- [ ] **Step 1: Re-show plan + check setup read-only**

Print `SHOW PLAN BEFORE CONFIG`; run `bash $PREFIX/share/antigem-android/android-setup.sh status`. Expected `container=yes`, `base=yes`, `java=yes`, `sdk=yes`, `launcher=yes`, `adb=yes` where present. If missing, stop and ask before installing anything (Kotlin/Java ~1 GB; ask first).

- [ ] **Step 2: Scaffold only after user approves plan**

Ensure `~/AndroidProjects/btc-chart-android` absent or empty; run `adev-new compose ~/AndroidProjects/btc-chart-android --package com.example.btcchart --name "BTC Chart"`. Expected generated Hello World builds. Do not use `--latest`; do not invent versions. Do not overwrite existing work.

- [ ] **Step 3: Copy docs + add approved networking/dependency config**

Copy design + plan into `docs/superpowers/...`; create `app/src/test/java/com/example/btcchart/`. Add `<uses-permission android:name="android.permission.INTERNET" />`. Add `vico = "3.4.0"` + `vico-compose = { group = "com.patrykandpatrick.vico", name = "compose", version.ref = "vico" }`; `implementation(libs.vico.compose)`. Add `okhttp = "5.5.1"` + `okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }`; `implementation(libs.okhttp)` only after user plan approval explicitly allows this extra dependency. If not approved, stop before this sub-step. Keep `.antigem/run.json` generated commands; add test/lint only if preserving existing entries.

- [ ] **Step 4: Verify baseline**

Run `adev ./gradlew assembleDebug --console=plain`, `adev ./gradlew testDebugUnitTest --console=plain`, `adev ./gradlew lint --console=plain`. Expected build success; APK `app/build/outputs/apk/debug/app-debug.apk` exists; no test failures; report actual output. Then `git init` if absent; no commit secrets; commit only if user wants commits / repo configured.

### Task 2: Pure domain + deterministic candle merging (TDD)

**Files:**
- Create: `app/src/main/java/com/example/btcchart/domain/Timeframe.kt`.
- Create: `app/src/main/java/com/example/btcchart/domain/Candle.kt`.
- Create: `app/src/main/java/com/example/btcchart/domain/CandleKey.kt`.
- Create: `app/src/main/java/com/example/btcchart/domain/CandleMerger.kt`.
- Create: `app/src/main/java/com/example/btcchart/domain/BtcUsdt.kt`.
- Create test: `app/src/test/java/com/example/btcchart/domain/TimeframeTest.kt`.
- Create test: `app/src/test/java/com/example/btcchart/domain/CandleMergerTest.kt`.

**Interfaces:** Produces `Timeframe.M1/M5/M15/H1/H4/D1`; `Timeframe.exchangeInterval`; `Candle`; `CandleKey`; `CandleMerger.merge(existing: List<Candle>, incoming: List<Candle>): List<Candle>`; `BtcUsdt.EXCHANGE_SYMBOL = "BTCUSDT"`; `BtcUsdt.DISPLAY_SYMBOL = "BTCUSDT.P"`; `BtcUsdt.historyLimit = 500`. No networking/Vico in domain.

- [ ] **Step 1: Write failing timeframe test**

```kotlin
@Test fun timeframesMapToBinanceIntervals() {
    assertEquals(
        listOf("1m", "5m", "15m", "1h", "4h", "1d"),
        Timeframe.entries.map { it.exchangeInterval },
    )
}
```

Run `adev ./gradlew testDebugUnitTest --tests com.example.btcchart.domain.TimeframeTest --console=plain`. Expected FAIL `Timeframe` unresolved.

- [ ] **Step 2: Implement `Timeframe` + `Candle` + `CandleKey` + `BtcUsdt`**

```kotlin
enum class Timeframe(val exchangeInterval: String) {
    M1("1m"), M5("5m"), M15("15m"), H1("1h"), H4("4h"), D1("1d")
}
```

Use immutable `data class Candle(...)`. No `Pair` keys; `CandleKey`. No force unwrap.

- [ ] **Step 3: Write failing merger tests**

Tests: empty input; sorting by `openTime`; dedupe key `(symbol, interval, openTime)`; replace current open candle; closed candle not overwritten by stale open; closed incoming wins over open; duplicate incoming deterministic; different symbol/interval not merged; invalid candles filtered (`high < max(open,close,low)`, `low > min(open,close,high)`, negative volume, non-finite price/volume, `closeTime < openTime`) if validation implemented in Task 3 not here. Keep merge pure. Expected FAIL `CandleMerger` unresolved.

- [ ] **Step 4: Implement minimal merge**

`merge(existing, incoming)`: valid list only; `existing + incoming`; `associateBy` key with `mergeCandle(old,new)`; `mergeCandle`: if `old.isClosed && !new.isClosed` keep old; else `new`; sorted by `openTime`, then `symbol`, then `interval.name`. Closed incoming replaces. No mutable lists. Pin duplicate/closed tests. 

- [ ] **Step 5: Verify + commit if repo**

Run domain tests; `adev ./gradlew testDebugUnitTest --console=plain`. Expected PASS. `git add app/src/... && git commit -m "feat: add candle domain and merging"` only if user wants commits.

### Task 3: Binance kline DTO + pure mapping (TDD)

**Files:**
- Create: `app/src/main/java/com/example/btcchart/data/binance/BinanceKlineDto.kt`.
- Create: `app/src/main/java/com/example/btcchart/data/binance/BinanceKlineMapper.kt`.
- Create: `app/src/main/java/com/example/btcchart/data/binance/BinanceJson.kt`.
- Create test: `app/src/test/java/com/example/btcchart/data/binance/BinanceKlineMapperTest.kt`.
- Create test fixtures under `app/src/test/resources/binance/` only after checking license/source; no fake production data.

**Interfaces:** `BinanceKlineMapper.fromRestKline(symbol: String, interval: Timeframe, kline: List<Any?>, nowMs: Long): Candle?`; `BinanceKlineMapper.fromWebSocketKline(json: org.json.JSONObject, expectedSymbol: String, expectedInterval: Timeframe): Candle?`; `BinanceJson.restKlines(json: String): List<List<Any?>>`; `BinanceJson.webSocketKline(json: String): org.json.JSONObject?`. Pure mapping tests use `RestKlineFixture` values, not network. Malformed → `null`, no exception. `BinanceJson` instrumented tests deferred; pure mapper JVM tests no Android JSON dependency.

- [ ] **Step 1: Verify current official Binance docs**

Fetch exact current docs for Futures `Kline/Candlestick Data`, `Kline/Candlestick Streams`, endpoint bases, symbol `BTCUSDT`, interval `1d`, REST array shape, WS `k.t/k.T/k.o/k.h/k.l/k.c/k.v/k.x`, close status, history `limit`, rate limits, reconnect rules. Record sources in `docs/superpowers/specs/...`. If docs unreachable mark `UNVERIFIED`; do not code exact endpoints until source checked.

- [ ] **Step 2: Write failing mapping tests**

REST valid kline maps OHLCV + `openTime/closeTime` + `isClosed=closeTime < nowMs`; `symbol=BTCUSDT`, `interval=...`; numeric strings parsed safely; `"NaN"`, `"Infinity"`, `null`, blank, wrong length, invalid OHLC/volume, unknown symbol/interval → `null`; unknown extra fields ignored. WS `k.x=true/false` maps `isClosed`; `k.i=1d` maps `D1`; `k.s=BTCUSDT`; event `E` not used for candle ordering; `k.t/k.T` epoch ms; malformed `k` → `null`. Include `high/low` consistency. Expected FAIL unresolved.

- [ ] **Step 3: Implement minimal DTO/mapping**

`BinanceKlineDto` contains `symbol`, `interval`, `openTime`, `closeTime`, `open`, `high`, `low`, `close`, `volume`, `isClosed`. `fromRestKline` reads documented array positions only. `fromWebSocketKline` reads `k`. Use `toString()` then `toDoubleOrNull`, reject `!isFinite`, reject negative volume, reject invalid OHLC. Never throw on malformed payload. `BinanceJson` returns null on malformed JSON. No coroutines/network here.

- [ ] **Step 4: Verify + commit if repo**

Run mapping tests + full `testDebugUnitTest`. Expected PASS; invalid rows skipped; valid realtime semantics preserved. `git commit -m "feat: map Binance klines"` if commits enabled.

### Task 4: Binance repository + reconnect/merge (TDD)

**Files:**
- Create: `app/src/main/java/com/example/btcchart/data/CandleRepository.kt`.
- Create: `app/src/main/java/com/example/btcchart/data/CandleStreamEvent.kt`.
- Create: `app/src/main/java/com/example/btcchart/data/ConnectionState.kt`.
- Create: `app/src/main/java/com/example/btcchart/data/binance/BinanceFuturesCandleRepository.kt`.
- Create test: `app/src/test/java/com/example/btcchart/data/binance/BinanceFuturesCandleRepositoryTest.kt`.
- Create test fake: `app/src/test/java/com/example/btcchart/data/FakeCandleRepository.kt`.

**Interfaces:** `fun interface CandleRepository { fun observeCandles(symbol: String, interval: Timeframe, historyLimit: Int): Flow<CandleStreamEvent> }`; `sealed interface CandleStreamEvent` with `Candles(candles)`, `CandleUpdate(candle)`, `Connection(state)`, `Error(message, retryable)`; `ConnectionState` `LOADING`, `CONNECTED`, `RECONNECTING`, `OFFLINE`, `ERROR`, `EMPTY`. Consumes Task 2 `CandleMerger` + Task 3 mapper. `BinanceFuturesCandleRepository` uses `OkHttpClient` + REST `klines` + WebSocket stream; no fake data; `callbackFlow`; cancellation cancels WebSocket + HTTP; no networking in UI.

- [ ] **Step 1: Write failing repository tests with fake transport**

No real network in unit tests. Fake REST returns valid/invalid/malformed; fake WS emits open, update, duplicate, out-of-order, close, failure, close message; fake REST re-fetch on reconnect. Tests: initial REST history then WS; current candle update; closed then stale open; no duplicate; ordering; stale retained on error; reconnect schedules retry; cancellation closes socket; old interval events ignored after cancellation; `EMPTY` on empty history; no cross-interval mixing. Expected FAIL repository unresolved. Pin Review Focus reconnect/offline + duplicate/out-of-order here too.

- [ ] **Step 2: Implement minimal repository**

REST history first; `historyLimit` default `BtcUsdt.historyLimit`; apply `CandleMerger`; emit `Candles`; connect WS; merge `CandleUpdate`; emit stable snapshots; reconnect with bounded backoff after checking Binance limits; re-fetch REST history on reconnect to fill gaps; preserve stale snapshot; emit `Connection(RECONNECTING/OFFLINE/ERROR)`; no throw to collector; cancel work in `awaitClose`. Keep `isClosed` semantics. No Room/cache. Android lifecycle pause handled by cancellation in Task 5; repository itself cancellable.

- [ ] **Step 3: Verify unit tests; defer real network check**

Run `adev ./gradlew testDebugUnitTest --console=plain`. Expected PASS fakes. Manual real Binance check in Task 8, not unit test. `git commit -m "feat: stream Binance candles"` if commits enabled. **Do not claim real Binance integration verified until Task 8.**

### Task 5: `ChartViewModel` state + timeframe switching (TDD)

**Files:**
- Create: `app/src/main/java/com/example/btcchart/ui/ChartViewModel.kt`.
- Create: `app/src/main/java/com/example/btcchart/ui/ChartUiState.kt`.
- Create test: `app/src/test/java/com/example/btcchart/ui/ChartViewModelTest.kt`.
- Consumes test fake `FakeCandleRepository`.

**Interfaces:** `ChartUiState(symbolDisplay="BTCUSDT.P", symbolExchange="BTCUSDT", candles=emptyList(), selectedTimeframe=Timeframe.M1, loading=true, refreshing=false, connectionState=ConnectionState.LOADING, error=null, lastUpdateAt=null)`; `StateFlow<ChartUiState>`; `fun onTimeframeSelected(timeframe: Timeframe)`; `fun retry()`; `fun onResume()`; `fun onPause()`. `ChartViewModel` owns `CartesianChartModelProducer`; `fun closeModelProducer()` only in `onCleared`. No Vico in `ChartUiState`; `chartModelProducer` separate property. 

- [ ] **Step 1: Write failing ViewModel tests**

Initial loading; success updates candles + `CONNECTED` + `lastUpdateAt`; empty no fake; error + stale retained + `ERROR/OFFLINE`; retry resets error + re-collects; pause cancels; resume re-collects; timeframe switch cancels previous collector, clears old candles, resets producer, selects new interval; late old-interval event ignored; repeated same timeframe no-op; no stale result overwrites newer selection. Pin Review Focus timeframe + reconnect + empty. Expected FAIL.

- [ ] **Step 2: Implement minimal state**

Use `MutableStateFlow`; `collectionJob`; `generation` token; `collectionJob?.cancel(); collectionJob = viewModelScope.launch { repository.observe...collect {...} }`; check `selectedTimeframe == eventTimeframe && generation == current` before applying; `retry` calls current selection re-collect; `onPause` cancel + `RECONNECTING` if connected; `onResume` retry; `onCleared` cancel + `modelProducer` not replaced after close. Keep no persistence. `CartesianChartModelProducer` created once; `runTransaction` updates `candlestickModel` in Task 6 or Task 5 with Vico verified docs. No networking in Composable.

- [ ] **Step 3: Verify + commit if repo**

Run ViewModel tests + full tests. Expected PASS. `git commit -m "feat: add chart view model"` if commits enabled.

### Task 6: Vico `CandlestickChart` + chart model conversion (TDD)

**Files:**
- Create: `app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt`.
- Create: `app/src/main/java/com/example/btcchart/chart/CandleChartModel.kt`.
- Create test: `app/src/test/java/com/example/btcchart/chart/CandleChartModelTest.kt`.
- Consumes `Candle`, `CartesianChartModelProducer`.

**Interfaces:** `CandleChartModel.toVicoCandles(candles: List<Candle>): CandleChartModel.Series`; `Series(x=..., opening=..., closing=..., low=..., high=...)`; `suspend fun CartesianChartModelProducer.updateCandles(candles: List<Candle>)`. `CandlestickChart(chartModelProducer: CartesianChartModelProducer, modifier: Modifier = Modifier, isLoading: Boolean=false, isEmpty: Boolean=false, onPlaceholder...? no extra)`. Minimal no callbacks.

- [ ] **Step 1: Write failing conversion tests**

Sorted by `openTime`; duplicate key removed; stable x per timeframe using app candle order; no fake candles; `opening/closing/low/high` correct; volume not passed to Vico candlestick model; empty → empty series; `1D` uses `D1` interval; no Vico mutation from background threads; update transaction ordering. Pin empty + conversion. Expected FAIL.

- [ ] **Step 2: Implement Vico wrapper**

`rememberCandlestickCartesianLayer`, `rememberCartesianChart`, `CartesianChartHost`, `rememberVicoScrollState`, `rememberVicoZoomState`, `CartesianChartModelProducer`, `runTransaction { candlestickModel(...) }`. Verify exact Vico 3.4.0 signatures from official docs before coding. `getXStep` if needed `1.0`. `AutoScrollCondition.OnModelGrowth` only if app wants latest; default `Never` okay. No app-owned custom rendering. `CandlestickChart` shows no fake data; placeholder `No data` when empty. No networking inside. Keep `scrollState`/`zoomState`. No extra Vico module. No `Canvas`. 

- [ ] **Step 3: Verify + commit if repo**

Run model tests + `assembleDebug`. Expected PASS. Manual Compose smoke in Task 8. `git commit -m "feat: render Vico candlestick chart"` if commits enabled.

### Task 7: Chart screen + app shell (TDD-lite)

**Files:**
- Create: `app/src/main/java/com/example/btcchart/ui/ChartScreen.kt`.
- Create: `app/src/main/java/com/example/btcchart/ui/TimeframeSelector.kt`.
- Create: `app/src/main/java/com/example/btcchart/ui/ChartStatusBar.kt`.
- Modify: `app/src/main/java/com/example/btcchart/MainActivity.kt`.
- Modify: `app/src/main/AndroidManifest.xml`.
- Modify: `app/src/main/res/values/strings.xml`.
- Keep generated `app/src/main/res/values/themes.xml`.
- Create test if logic added: `app/src/test/java/com/example/btcchart/ui/ChartScreenStateTest.kt` (only for pure UI-state mapping; no snapshot framework added).

**Interfaces:** Consumes `ChartViewModel`, `CandlestickChart`. `ChartScreen(viewModel)` collects `StateFlow` as Compose state; `TimeframeSelector(selected, onSelect)` exactly six `Timeframe`s; status shows `BTCUSDT.P`, `BTCUSDT`, selected timeframe, latest close, `CONNECTED/RECONNECTING/OFFLINE/ERROR`, `lastUpdateAt`, retry; no trading controls. `MainActivity` uses generated Compose `MaterialTheme`, `setContent`, `ChartScreen`. No `webview`, no TradingView. No concrete indicators. 

- [ ] **Step 1: Add no-logic UI test first if helper added**

Test `statusLabel(connectionState, hasCandles)` pure mapping: `LOADING`, `CONNECTED`, `RECONNECTING`, `OFFLINE`, `ERROR`, `EMPTY`, no false `CONNECTED` when no data; stale shown separately. Expected FAIL helper. Skip if no helper; keep UI dumb.

- [ ] **Step 2: Implement minimal screen**

Use `collectAsState`, `stringResource`, `remember`, no state in chart renderer; `Modifier` passed; no networking; `onTimeframeSelected`, `retry`, lifecycle `onResume/onPause` wired with `DisposableEffect` or `LifecycleEventObserver`. Keep Android back/config behavior default. `BTCUSDT.P` and `BTCUSDT` strings. Add `android.permission.INTERNET`. No dangerous permissions. No account/order controls. No screenshots. 

- [ ] **Step 3: Verify + commit if repo**

Run `testDebugUnitTest`, `assembleDebug`, `lint`. Expected PASS; UI manually inspect in Task 8. `git commit -m "feat: add chart screen"` if commits enabled.

### Task 8: End-to-end verification + review

**Files:** none new except test reports under `app/build/...` (not committed); maybe `docs/superpowers/...` append verification notes (optional). No production changes unless a check fails.

**Interfaces:** Uses Task 1–7. No new APIs.

- [ ] **Step 1: Run all checks**

`adev ./gradlew assembleDebug --console=plain`, `adev ./gradlew testDebugUnitTest --console=plain`, `adev ./gradlew lint --console=plain`. Expected all PASS; APK exists; no secrets; no generated files accidentally committed. Report actual outputs; do not claim checks not run.

- [ ] **Step 2: Manual real-device smoke**

On Android device, install debug APK only after user allows install (`adb install -r app/build/outputs/apk/debug/app-debug.apk` or `termux-open`; do not use root/adb/shizuku unless user asks; `adev-new` install path not automatic here). Check network on/off; real `BTCUSDT`; `BTCUSDT.P`; six timeframes; history + realtime current candle; no duplicates; pan/zoom; latest price; reconnect; pause/resume; retry; no trading. Re-run official Binance docs check. **Only after this can claim real Binance integration.**

- [ ] **Step 3: Review + verification gate**

Use `superpowers:requesting-code-review` / `receiving-code-review` as appropriate and `superpowers:verification-before-completion`. Confirm plan spec coverage, test list, no skipped tests, no hidden config, no unapproved dependencies, no weakened checks, no fake data. Report skipped manual checks honestly. `git diff` review. No release/APK sharing unless asked. Commit only if user wants. 

## Self-review

- **Spec coverage:** chart-only `BTCUSDT.P`; Binance Futures `BTCUSDT`; public no-key; six timeframes; history+realtime; OHLCV; pan/zoom; latest price; loading/stale/error/reconnect; no trading; no order book/watchlist; no persistence; indicators deferred; Vico chosen; project scaffold; `.antigem/run.json`; Android minSdk; `adev`; verification; sources; no custom rendering. Concrete indicators have no task because user deferred list; not silently implemented.
- **Step scan:** each step has exact paths/signatures/tests/commands. Vico signatures and Binance endpoint payload checks are explicitly verification steps before implementation, not silent guesses. OkHttp extra dependency called out pending approval. No `TBD`.
- **Type consistency:** `Timeframe`, `Candle`, `CandleKey`, `CandleMerger.merge`, `CandleRepository.observeCandles`, `CandleStreamEvent`, `ConnectionState`, `ChartUiState`, `ChartViewModel`, `CartesianChartModelProducer`, `CandlestickChart`, `CandleChartModel`, `BTCUSDT`/`BTCUSDT.P` consistent.
- **Review Focus:** five items each mapped to tasks/tests; no uncovered focus item.
- **Proportion:** no full source code, no transcript; tests pin key behavior; no multi-module split; no extra abstractions.
