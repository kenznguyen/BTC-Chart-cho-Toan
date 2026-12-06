# Lightweight Charts Android Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the Vico chart layer with TradingView Lightweight Charts Android (`ChartsView`) while keeping the Binance data layer, `ChartViewModel`, and screen shell.

**Architecture:** Keep `domain`/`data`/`ui` state; delete Vico `chart/*`; add a thin `ChartsView` wrapper (AndroidView) that builds a candlestick series, pushes candles, and relies on the library for crosshair/tooltip/price line/axes/pan-zoom. Add required TradingView attribution and a bridge error listener.

**Tech Stack:** Kotlin, Jetpack Compose, `com.tradingview:lightweightcharts:5.2.1`, OkHttp 5.5.1, JUnit 4.13.2, `adev`, optional `adb`.

**Spec:** `docs/superpowers/specs/2026-12-05-lightweight-charts-android-v2-design.md`

## Global Constraints

- Dependency: `com.tradingview:lightweightcharts:5.2.1` (verified latest release on Maven Central). Remove `vico-compose` entirely.
- `minSdk 24` (library needs 23); requires WebView with ES2020; handle `ChartsView.State.Error` and `setOnErrorListener`.
- Apache-2.0: add TradingView attribution + link `https://www.tradingview.com/` visible to users.
- Keep six timeframes, `BTCUSDT.P`/`BTCUSDT`, no trading, no indicators, no order book.
- Keep `domain`/`data`/`ChartViewModel` behavior; only remove Vico producer from `ChartViewModel`/`ChartUiState`.
- arm64-v8a via `adev`; debug APK default; no clean; no secrets; no root/adb/shizuku unless user asks.
- Verify exact Lightweight Charts Kotlin API names from the AAR/docs before coding (do not guess).
- Show plan before config change; verify after; honest reporting; no claims without evidence.

## Review Focus

- **WebView missing features / wrong ES2020** → `ChartsView.State.Error` surfaced, no crash; pinned by Task 4 error-state handling + manual.
- **Bridge async error (update on removed series, malformed message)** → `setOnErrorListener` prevents crash; pinned by Task 4.
- **Empty history** → no fake candles; library placeholder/empty; pinned by Task 3 empty guard.
- **Timeframe switch stale data** → VM already cancels; chart re-renders new series; pinned by Task 3 + existing VM tests.
- **Attribution missing** → license violation; pinned by Task 5 strings check.

---

### Task 1: Swap dependency (Vico → Lightweight Charts)

**Files:**
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`.

**Interfaces:** Produces `libs.lightweightcharts` available; removes `libs.vico.compose`.

- [ ] **Step 1: Edit catalog + module**

`gradle/libs.versions.toml`: add `lightweightcharts = "5.2.1"` and `lightweightcharts = { group = "com.tradingview", name = "lightweightcharts", version.ref = "lightweightcharts" }`; remove `vico` version + `vico-compose` library. `app/build.gradle.kts`: replace `implementation(libs.vico.compose)` with `implementation(libs.lightweightcharts)`.

- [ ] **Step 2: Verify resolution**

Run `adev ./gradlew :app:dependencies --configuration debugRuntimeClasspath --console=plain | grep -iE 'lightweightcharts|vico'`. Expected: lightweightcharts present, vico absent. Build will fail to compile until Task 2 (expected).

- [ ] **Step 3: Commit**

`git add gradle/libs.versions.toml app/build.gradle.kts && git commit -m "build: replace Vico with Lightweight Charts"`.

### Task 2: Candle → Lightweight Charts mapper (TDD)

**Files:**
- Create: `app/src/main/java/com/example/btcchart/chart/CandleMapper.kt`.
- Create: `app/src/test/java/com/example/btcchart/chart/CandleMapperTest.kt`.

**Interfaces:** Consumes `Candle`. Produces `internal fun toCandlestickData(candles: List<Candle>): List<CandlestickData>` using `Time.UTCTimeStamp(seconds)` (verify exact `Time` factory from AAR) and `CandlestickData(time, open, high, low, close)`; sorted/deduped via `CandleChartModel.orderedCandles` if still present else `CandleMerger`; empty→empty; non-finite filtered.

- [ ] **Step 1: Write failing test**

Assert mapping order, OHLC values, epoch-ms→seconds, empty→empty, non-finite skipped. Run `adev ./gradlew testDebugUnitTest --tests com.example.btcchart.chart.CandleMapperTest --console=plain`; expect FAIL unresolved.

- [ ] **Step 2: Implement mapper** using verified AAR `Time`/`CandlestickData` constructors.

- [ ] **Step 3: Verify + commit** `feat: map candles to Lightweight Charts`.

### Task 3: ChartsView wrapper

**Files:**
- Create: `app/src/main/java/com/example/btcchart/chart/LightweightChart.kt`.
- Delete Vico files: `CandlestickChart.kt`, `CandleChartModel.kt`, `StableCandleRangeProvider.kt`, `ChartAxes.kt`, `LastPriceLine.kt`, `CandleMarkerFormatter.kt`, `CrosshairState.kt`, and their tests (keep `ChartFormatters` volume helpers if reused; else delete + move `formatVolume`/`volume24h` into a small `VolumeFormat.kt`).

**Interfaces:** `@Composable fun LightweightChart(candles: List<Candle>, modifier: Modifier = Modifier, isLoading: Boolean = false, isEmpty: Boolean = false)`. Uses `AndroidView`→`ChartsView`; on ready `api.addCandlestickSeries(CandlestickSeriesOptions(...)) { series -> ... }`; `LaunchedEffect(candles)` `series.setData(toCandlestickData(candles))`; light `applyOptions`; `setOnErrorListener`; `subscribeOnChartStateChange` for error/loading. No Vico, no Canvas, no networking.

- [ ] **Step 1: Verify API names** from AAR: `CandlestickSeriesOptions`, `ChartOptions`/layout builder, `SeriesApi.setData`, `Time`.
- [ ] **Step 2: Implement wrapper** with empty guard (no `setData(empty)` crash), error listener, state handling.
- [ ] **Step 3: Build** `adev ./gradlew assembleDebug --console=plain` (compiles). Commit `feat: add Lightweight Charts view`.

### Task 4: Wire screen + remove Vico producer from ViewModel

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/ui/ChartScreen.kt`, `app/src/main/java/com/example/btcchart/ui/ChartViewModel.kt`, `app/src/main/java/com/example/btcchart/ui/ChartUiState.kt`.

**Interfaces:** `ChartUiState` drops `chartModelProducer`; `ChartViewModel` drops producer creation/close; `ChartScreen` renders `LightweightChart(candles=state.candles, isLoading=..., isEmpty=...)`. Keep timeframe/status/retry/lifecycle.

- [ ] **Step 1: Update state/VM** remove Vico producer; keep candles/state logic.
- [ ] **Step 2: Update screen** use `LightweightChart`.
- [ ] **Step 3: Verify** `assembleDebug`, `testDebugUnitTest`, `lint`; commit `feat: render chart with Lightweight Charts`.

### Task 5: Attribution + verification

**Files:**
- Modify: `app/src/main/res/values/strings.xml`, `app/src/main/java/com/example/btcchart/ui/ChartScreen.kt`.

**Interfaces:** Visible `TradingView` attribution + link text.

- [ ] **Step 1: Add attribution strings + UI** (light, non-intrusive, always visible).
- [ ] **Step 2: Verify** `assembleDebug testDebugUnitTest lint`; APK exists; grep no `vico` in gradle; grep no hardcoded UI copy.
- [ ] **Step 3: Manual smoke if ADB available** install, launch, wait for candles, tap crosshair, timeframe switch, logcat no crash; else `MANUAL NOT RUN`. Commit if changed.

## Self-review

- **Spec coverage:** dependency swap, mapper, wrapper, VM/screen, attribution, WebView/error handling, empty guard, no indicators/trading. Vico fully removed.
- **Step scan:** exact files/signatures/commands; AAR verification steps prevent guessing.
- **Type consistency:** `LightweightChart`, `toCandlestickData`, `ChartUiState` (no producer), `ChartViewModel` (no producer).
- **Review Focus:** five items pinned.
- **Proportion:** signatures/tests only; no transcript.