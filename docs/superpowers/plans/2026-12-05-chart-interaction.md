# Chart Interaction Delta Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add TradingView-like price axis, time axis, last-price line, OHLC crosshair marker, and working pan/zoom to the existing Vico candlestick chart without new dependencies or a renderer rewrite.

**Architecture:** Keep the native Kotlin/Compose single-module app and Vico 3.4.0. Extend `CandlestickChart` with Vico axes, decoration, marker, and explicit scroll/zoom states. Keep pure helpers in `chart/` and leave domain/data/ViewModel contracts unchanged. Manual touch verification is required because Compose/Vico gestures are not covered by JVM tests.

**Tech Stack:** Kotlin, Jetpack Compose, Vico 3.4.0 (`com.patrykandpatrick.vico:compose`), JUnit 4.13.2, `adev` Gradle builds, `adb` install/screenshot for manual gestures.

**Spec:** `docs/superpowers/specs/2026-12-05-chart-interaction-delta-design.md`

## Global Constraints

- No new dependencies. Existing only: Vico 3.4.0 `com.patrykandpatrick.vico:compose`, OkHttp 5.5.1, test JUnit 4.13.2, generated AndroidX.
- No WebView/TradingView widget, no custom Compose Canvas renderer, no indicators, no order book/account/trading.
- Symbol stays `BTCUSDT.P` display / `BTCUSDT` exchange; six timeframes exactly `1m`, `5m`, `15m`, `1h`, `4h`, `1D`.
- `Candle` full shape unchanged; OHLCV `Double`; epoch-ms `Long`; volume stays in domain, not passed to Vico candlestick model.
- `StableCandleRangeProvider` must ignore `0..0`, keep range stable, expand only on new extremes, reset on empty snapshot; no zero-forced y-range, no per-tick `Intrinsic` range.
- `CartesianChartHost` must keep `animationSpec = null`, `initialAnimationSpec = null` to prevent realtime diff animation.
- `TimeframeSelector` labels must stay single-line (`maxLines=1`, `softWrap=false`).
- Show plan before changing config; verify after install; no root/adb/shizuku unless user asks (real-device smoke was explicitly authorized).
- All real-device claims require screenshot/logcat evidence; no claim without it.
- No secrets, no generated commits, no build output tracked, no test weakening.

## Review Focus

- **Empty/placeholder model `0..0`** can poison y-range and squash candles → pinned by `StableCandleRangeProviderTest.zeroRangeIsNotCached` in Task 1.
- **Realtime update animation/range rescaling** can make chart jump continuously → pinned by animation config in Task 1 + two time-lapse screenshots in Task 5.
- **Missing right price axis / bottom time axis** can leave chart unreadable → pinned by screenshots on `1m` and `5m` in Tasks 2 and 5.
- **Crosshair/OHLC marker correctness** can show wrong candle or missing fields → pinned by pure formatter/target extraction test in Task 4 + manual tap screenshot in Task 5.
- **Pan/zoom locked or cross-timeframe contamination** can occur after switching timeframe → pinned by explicit Vico state config in Task 3 + manual swipe/pinch and timeframe switch in Task 5.

---

### Task 1: Land smoke fixes and pin stability

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt`.
- Modify: `app/src/main/java/com/example/btcchart/ui/TimeframeSelector.kt`.
- Create: `app/src/main/java/com/example/btcchart/chart/StableCandleRangeProvider.kt`.
- Create: `app/src/test/java/com/example/btcchart/chart/StableCandleRangeProviderTest.kt`.

**Interfaces:** Produces `internal class StableCandleRangeProvider : CartesianLayerRangeProvider` with `@Synchronized fun reset()`, `@Synchronized internal fun adjust(minY: Double, maxY: Double): Pair<Double, Double>`, overrides `getMinY/getMaxY`. `CandlestickChart` currently calls it in `LaunchedEffect` on empty snapshot and passes it to `rememberCandlestickCartesianLayer(rangeProvider = ...)`. `animationSpec=null`, `initialAnimationSpec=null` already added. No new interfaces consumed.

- [ ] **Step 1: Verify current diff contains exact smoke fixes**

Read diff vs `ace8587`. Expected: `StableCandleRangeProvider` with `0..0` guard, `PADDING_RATIO=0.05`, `EXPAND_RATIO=0.02`; `CandlestickChart` imports `remember`, uses `remember { StableCandleRangeProvider() }`, `rangeProvider = rangeProvider`, `animationSpec=null`, `initialAnimationSpec=null`; `TimeframeSelector` label `maxLines=1`, `softWrap=false`. If any missing, restore exactly.

- [ ] **Step 2: Run focused stability test**

Run `adev ./gradlew testDebugUnitTest --tests com.example.btcchart.chart.StableCandleRangeProviderTest --console=plain`. Expected PASS; tests must include initial padding, stable-inside, expand-outside, no shrink, reset, zero-not-cached, non-finite finite range. Any failure must be fixed at root, not by deleting assertions.

- [ ] **Step 3: Commit only these four files**

`git add app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt app/src/main/java/com/example/btcchart/chart/StableCandleRangeProvider.kt app/src/main/java/com/example/btcchart/ui/TimeframeSelector.kt app/src/test/java/com/example/btcchart/chart/StableCandleRangeProviderTest.kt && git commit -m "fix: stabilize live candlestick rendering"`. No `.superpowers`, no build output.

### Task 2: Price and time axes

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt`.
- Create (if needed): `app/src/main/java/com/example/btcchart/chart/ChartAxes.kt`.
- Test: `app/src/test/java/com/example/btcchart/chart/ChartAxisFormatTest.kt`.

**Interfaces:** Consumes `Candle`, `Timeframe`, `StableCandleRangeProvider`. Produces pure `internal fun formatAxisPrice(value: Double): String` using locale-stable `String.format(Locale.US, "%.2f", value)` (or verified equivalent); `internal fun formatAxisTime(openTimeMs: Long, interval: Timeframe): String` mapping epoch-ms to a short label. `CandlestickChart` passes `endAxis = VerticalAxis.rememberEnd(...)`, `bottomAxis = HorizontalAxis.rememberBottom(...)` into `rememberCartesianChart`. Verify exact Vico 3.4.0 signatures from official docs/AAR before coding.

- [ ] **Step 1: Write failing formatter tests**

`formatAxisPrice(43282.4) == "43282.40"`; negative/NaN/Infinity produce safe placeholder, no crash; `formatAxisTime` uses `Timeframe` anyway for future formatting but must return finite length <= 8 chars for epoch-ms values. Run focused `adev ./gradlew testDebugUnitTest --tests com.example.btcchart.chart.ChartAxisFormatTest --console=plain`, expect FAIL unresolved.

- [ ] **Step 2: Implement formatters**

Minimal pure Kotlin, no Android dependency; reject non-finite input as `"--"`; no fake market data. Time label can be UTC `HH:mm` for intraday and `dd/MM` for `D1` if `android.text.format` unavailable in JVM; use `java.time`/`Calendar` with explicit UTC and document as builder call. Avoid locale-dependent flakiness in tests.

- [ ] **Step 3: Wire Vico end/bottom axes**

Use `VerticalAxis.rememberEnd()` and `HorizontalAxis.rememberBottom()` in `rememberCartesianChart`; set label formatter to the pure functions if signature allows. Keep candles rendered with OHLC only; no volume layer. Verify official docs/AAR; do not guess argument names.

- [ ] **Step 4: Verify and commit**

Run focused + `assembleDebug`; report output. Commit `feat: add chart axes`. Manual screenshot in Task 5 confirms visual presence.

### Task 3: Last-price line

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt`.
- Create if needed: `app/src/main/java/com/example/btcchart/chart/LastPriceLine.kt`.
- Test: `app/src/test/java/com/example/btcchart/chart/LastPriceLineTest.kt`.

**Interfaces:** Consumes `CandleChartModel.toVicoCandles` or direct `candles.lastOrNull()`. Produces pure `internal fun lastPrice(candles: List<Candle>): Double?` returning `lastOrNull()?.close` after same ordering/dedupe used by chart model; `null` for empty. Wires a Vico `HorizontalLine` decoration at that value with color derived from last candle `close >= open` (green/red) and optional label via axis formatter. Verify decoration API from official docs/AAR.

- [ ] **Step 1: Write failing `lastPrice` tests**

Empty→null; one candle→close; unordered list picks max `openTime`; duplicate key deterministic; `NaN`/Infinity ignored. Run focused test, expect FAIL unresolved.

- [ ] **Step 2: Implement `lastPrice` + Vico `HorizontalLine`**

No fake price; no new dependency; decoration value updated with same snapshot flow as candles; no animation. If Vico `HorizontalLine` requires a label component, use existing axis formatter; no placeholder candles.

- [ ] **Step 3: Verify and commit**

Focused test + `assembleDebug`; commit `feat: add last-price line`. Manual screenshot in Task 5.

### Task 4: OHLC crosshair marker

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt`.
- Create: `app/src/main/java/com/example/btcchart/chart/CandleMarkerFormatter.kt`.
- Test: `app/src/test/java/com/example/btcchart/chart/CandleMarkerFormatterTest.kt`.

**Interfaces:** Consumes `CandlestickCartesianLayerMarkerTarget` from Vico and `Candle`. Produces pure `internal fun formatMarker(target: CandlestickCartesianLayerMarkerTarget): String` with `O/H/L/C` and time if available via extras; safe fallback on missing fields. Wires `marker = rememberDefaultCartesianMarker(...)` into `rememberCartesianChart`, with `rememberToggleOnTap` if required for persistent inspect; vertical line from default marker, horizontal crosshair via minimal custom `Decoration` only if default cannot show it. Verify exact Vico 3.4.0 target fields from official docs/AAR before coding.

- [ ] **Step 1: Write failing pure formatter test**

Construct or fake the minimal target shape available without Android; assert formatted string contains `O`, `H`, `L`, `C`, correct numeric values, stable ordering, and safe output for empty/unknown. Run focused, expect FAIL unresolved.

- [ ] **Step 2: Implement formatter + marker wiring**

Use Vico-provided target values only; never read from "latest transaction" side channel (docs warning). No fake values; no `TBD`; no new dependency. Crosshair decoration drawn from marker target if supported; otherwise report as limitation, do not claim full crosshair.

- [ ] **Step 3: Verify and commit**

Focused test + `assembleDebug`; commit `feat: add OHLC chart marker`. Manual tap screenshot in Task 5.

### Task 5: Pan/zoom configuration + real-device smoke

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt`.
- No production changes unless a check fails.

**Interfaces:** Consumes Vico `VicoScrollState`/`VicoZoomState`, `Scroll.Absolute`, `Zoom.Content`, `AutoScrollCondition.Never`. Must preserve `StableCandleRangeProvider`, axes, last-price line, marker, producer ownership, and no animation.

- [ ] **Step 1: Configure explicit states**

`rememberVicoScrollState(scrollEnabled = true, initialScroll = Scroll.Absolute.Start, autoScrollCondition = AutoScrollCondition.Never)`; `rememberVicoZoomState(zoomEnabled = true, initialZoom = Zoom.Content, minZoom = Zoom.Content)`. Verify signatures from official docs/AAR. Reset scroll/zoom on timeframe change only if Vico API supports it without a new dependency; otherwise document builder call and keep default behavior. No app-owned gesture interception.

- [ ] **Step 2: Build, test, lint, install**

Run sequential `adev ./gradlew assembleDebug --console=plain`, `adev ./gradlew testDebugUnitTest --console=plain`, `adev ./gradlew lint --console=plain`; expected PASS; APK exists. Then `adb install -r ...` and start app (user already authorized real-device smoke). No root; no parallel Gradle; no clean.

- [ ] **Step 3: Manual gesture verification with evidence**

Capture screenshots at minimum: `1m` with axes + last-price line; `5m` unchanged after 10s (no continuous jump); tap a candle showing OHLC marker; after horizontal swipe chart pans; after pinch chart zooms; after timeframe switch data matches selected timeframe and no stale candles. Save to `$TMPDIR/opencode/` and inspect. `adb logcat -d -t 300 --pid=$(adb shell pidof -s com.example.btcchart)` must show no `FATAL`/`Exception`.

- [ ] **Step 4: Honest verification gate**

Report exactly which gestures were verified. Do not claim "pan/zoom works" if only `input swipe` was possible; pinch may need explicit support. If a check fails, return to Task root cause investigation, not a cosmetic tweak. Commit only if verification changed code; otherwise no commit. Use `verification-before-completion` before any success claim.

## Self-review

- **Spec coverage:** all five user-specified gaps mapped (price axis, time axis, last-price line, pan/zoom, OHLC cursor). Smoke fixes included. No indicators, no rewrite, no widget. No new deps.
- **Step scan:** each step is one action with a concrete file/command/assertion. Vico API verification steps prevent guessing signatures. Manual smoke steps have evidence requirements.
- **Type consistency:** `StableCandleRangeProvider`, `formatAxisPrice`, `formatAxisTime`, `lastPrice`, `formatMarker` unique and traceable; `Candle`, `Timeframe`, `CandlestickChart` unchanged in contract.
- **Review Focus:** five items each pinned by a task/test/screenshot.
- **Proportion:** no full source transcript; signatures/tests/commands only.
