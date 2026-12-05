# Mobile Card UI + Anchored Crosshair Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restyle BTC Chart into a light mobile card dashboard with date-aware time axis, smooth native pinch zoom, reset view, and an OHLC crosshair anchored to the touched candle without a bottom OHLC strip.

**Architecture:** Keep Vico 3.4.0 for candles, axes, pinch/scroll and marker; add a Compose Material3 light card shell; capture marker target into Compose state and draw a minimal crosshair decoration; keep pure formatters/helpers testable. Domain, data, ViewModel contracts unchanged.

**Tech Stack:** Kotlin, Jetpack Compose Material3, Vico 3.4.0 (`com.patrykandpatrick.vico:compose`), JUnit 4.13.2, `adev`, optional `adb` smoke only with user authorization.

**Spec:** `docs/superpowers/specs/2026-12-05-ui-card-crosshair-delta-design.md`

## Global Constraints

- No new dependencies; existing Vico 3.4.0, OkHttp 5.5.1, JUnit 4.13.2, generated AndroidX.
- Keep six timeframes exactly `1m`, `5m`, `15m`, `1h`, `4h`, `1D`; display `15m` single-line.
- Pinch zoom stays native Vico x-axis; y-range auto from visible candles; do not add custom y-zoom or fixed y-range.
- `initialScroll=Scroll.Absolute.End` remains as the initial/reset view; `AutoScrollCondition.OnModelGrowth` is replaced by a custom follow condition that is active only while the user is at the latest edge. No snap to the leftmost/first candle; free two-way drag. No animationSpec re-enable.
- `StableCandleRangeProvider`, producer ownership, single sequential snapshot collector unchanged.
- No bottom OHLC strip (user chose crosshair + anchored label only).
- All user-facing copy in `strings.xml`; no hardcoded UI text.
- No trading/order book/indicators/WebView/Canvas rewrite.
- Show plan before config change; verify after install; no adb/root/shizuku without user authorization.
- No secrets, no generated commits, no test weakening.

## Review Focus

- **Date-aware axis can be wrong across day/month boundaries or non-finite input** → pinned by pure formatter tests in Task 1.
- **Reset view can jump to wrong interval or fail on empty state** → pinned by pure reset target helper in Task 1 and Vico state call in Task 4.
- **Chart can snap to the leftmost candle or auto-follow after user dragged away** → pinned by pure `shouldFollowLatest` helper in Task 1 and Vico custom condition in Task 4.
- **Card shell can reintroduce hardcoded strings or bottom OHLC strip** → pinned by Task 2 string/resource check.
- **Crosshair can detach from touched candle or leak stale target after timeframe switch** → pinned by state reset in Task 3 + JVM test for pure target→anchor helper.
- **Pinch/y auto can be broken by custom decoration or theme changes** → pinned by Task 4 verification with existing states; manual smoke if ADB available.

---

### Task 1: Date axis formatter + reset target helper

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/chart/ChartAxes.kt`.
- Modify: `app/src/test/java/com/example/btcchart/chart/ChartAxisFormatTest.kt`.
- Create: `app/src/main/java/com/example/btcchart/chart/ChartReset.kt`.
- Test: `app/src/test/java/com/example/btcchart/chart/ChartResetTest.kt`.

**Interfaces:** Consumes `Timeframe`, `CandleChartModel.TimeAxisExtras`, `openTimeForX`. Produces `internal fun formatAxisDateTime(openTimeMs: Long, interval: Timeframe): String` (`dd/MM HH:mm` intraday, `dd/MM` for `D1`), and `internal data class ChartResetTarget(val scroll: Scroll, val zoom: Zoom)`, `internal fun resetTarget(): ChartResetTarget`, plus `internal fun shouldFollowLatest(scrollValue: Float, maxValue: Float, userPinnedLatest: Boolean): Boolean` (true only when pinned latest and within `FOLLOW_EDGE_PX` of the latest edge). Verify Vico `Scroll.Absolute.End` / `Zoom.Content` types from official docs/AAR.

- [ ] **Step 1: Write failing tests**

`formatAxisDateTime(1_700_000_000_000, M1) == "14/11 22:13"`; non-finite/negative epoch safe; `D1 == "14/11"`; `resetTarget()` describes latest + content zoom; `shouldFollowLatest` true only when pinned latest and near the edge, false after drag away or when not pinned. Run focused `adev ./gradlew testDebugUnitTest --tests com.example.btcchart.chart.ChartAxisFormatTest --tests com.example.btcchart.chart.ChartResetTest --console=plain`; expect FAIL unresolved.

- [ ] **Step 2: Implement helpers**

Pure Kotlin, UTC, Locale.US, no Android dependency, no new dep. Keep `formatAxisTime` if still used elsewhere; replace bottom-axis usage with `formatAxisDateTime`. No fake values.

- [ ] **Step 3: Verify + commit**

Focused + full test; commit `feat: date-aware chart axis and reset helper`.

### Task 2: Light card shell + strings

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/ui/ChartScreen.kt`.
- Modify: `app/src/main/java/com/example/btcchart/ui/ChartStatusBar.kt`.
- Modify: `app/src/main/java/com/example/btcchart/ui/TimeframeSelector.kt` (only if needed for card styling).
- Modify: `app/src/main/res/values/themes.xml`.
- Modify: `app/src/main/res/values/strings.xml`.
- Modify: `app/src/main/java/com/example/btcchart/MainActivity.kt` (only if theme switch needed).

**Interfaces:** Consumes `ChartViewModel.uiState`, `ChartUiState`, `CandlestickChart`, six `Timeframe.entries`. Produces card layout: summary card (`BTCUSDT.P`, price, 24h Vol placeholder-free if unavailable), chart card, control/reset card. No OHLC strip. Keep `ChartScreen(viewModel, modifier)`.

- [ ] **Step 1: Add string resources first**

Add `chart_volume`, `chart_reset`, `chart_card_summary`, date/status labels where needed. No hardcoded text in composables. Run `assembleDebug` to verify resources resolve; expect FAIL only if strings missing.

- [ ] **Step 2: Implement light Material3 card layout**

Use existing generated Material3; light theme in `themes.xml`/Compose theme; preserve all six timeframe chips, status/retry, `CandlestickChart(... candles=state.candles, isLoading=..., isEmpty=...)`. Remove any OHLC bottom strip if present; do not add one. Keep `collectAsState`, lifecycle observer, no state in chart renderer.

- [ ] **Step 3: Verify + commit**

`assembleDebug`, `testDebugUnitTest`; grep composables for hardcoded user-facing strings; commit `feat: light card chart shell`.

### Task 3: Anchored crosshair + marker state

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt`.
- Modify: `app/src/main/java/com/example/btcchart/chart/CandleMarkerFormatter.kt`.
- Create: `app/src/main/java/com/example/btcchart/chart/CrosshairState.kt`.
- Test: `app/src/test/java/com/example/btcchart/chart/CrosshairStateTest.kt`.

**Interfaces:** Consumes `CartesianMarkerVisibilityListener`, `CandlestickCartesianLayerMarkerTarget`, `Decoration`, `ExtraStore`. Produces `internal data class CrosshairAnchor(val x: Double, val y: Double, val candle: Candle?)` and pure `internal fun anchorFromTarget(target, extras): CrosshairAnchor?`; Compose state set by visibility listener and cleared on hide/empty/timeframe change. Vertical line remains Vico marker; horizontal crosshair is a minimal `Decoration` at anchor y; label uses existing `formatMarkerValues` anchored near target candle.

- [ ] **Step 1: Write failing anchor tests**

Target x→openTime via `openTimeForX`; missing target → null; stale target cleared; finite y check. Run focused test; expect FAIL unresolved.

- [ ] **Step 2: Implement anchor helper + Vico listener/decoration**

Use Vico-documented marker visibility listener; no reading latest transaction channel; decoration only while anchor active; no fake candle; no custom renderer; no new dependency. Label remains near candle, not bottom strip.

- [ ] **Step 3: Verify + commit**

Focused + full tests + `assembleDebug`; commit `feat: anchored chart crosshair`. Manual screenshot deferred to Task 4 if ADB.

### Task 4: Reset view + final verification

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/chart/CandlestickChart.kt` (or expose reset callback to `ChartScreen`).
- Modify: `app/src/main/java/com/example/btcchart/ui/ChartScreen.kt` (wire reset button).
- No production changes unless checks fail.

**Interfaces:** Consumes `resetTarget()` and `shouldFollowLatest` from Task 1, `VicoScrollState`, `VicoZoomState`, custom `AutoScrollCondition`, `Scroll.Absolute.End`, `Zoom.Content`. Reset button returns chart to latest candles with content zoom and re-pins follow; does not clear data or change timeframe. Drag is two-way and must not snap back to the leftmost candle; auto-follow stops when the user drags away.

- [ ] **Step 1: Wire reset button**

Replace `AutoScrollCondition.OnModelGrowth` with a custom condition using `shouldFollowLatest(scrollState.value, scrollState.maxValue, userPinnedLatest.value)`; observe `scrollState.value` to clear `userPinnedLatest` when dragged away and restore it on Reset. Call `scrollState.scroll(resetTarget().scroll)` and `zoomState.zoom(resetTarget().zoom)` (or documented suspend equivalents) from Compose callback. Verify exact Vico 3.4.0 signatures from docs/AAR; no new state replacement. No producer replacement.

- [ ] **Step 2: Build/test/lint**

Run sequential `adev ./gradlew assembleDebug --console=plain`, `adev ./gradlew testDebugUnitTest --console=plain`, `adev ./gradlew lint --console=plain`; expected PASS; APK exists. No clean, no parallel Gradle.

- [ ] **Step 3: Manual smoke with evidence if ADB available**

If `adb devices` has a device and user authorization is still valid: install, screenshot card UI at `1m`, check date axis, tap candle for crosshair + anchored OHLC, pinch, reset button, no jump after 10s, logcat no exception. If ADB unavailable, write `MANUAL NOT RUN` and do not claim visual verification.

- [ ] **Step 4: Honest finish**

Use `verification-before-completion`; report exact checks run and what remains unverified. Commit only if verification changed code; otherwise no commit.

## Self-review

- **Spec coverage:** C card UI, date axis, pinch-x/y auto, reset, anchored crosshair + OHLC, no bottom strip; no indicators/trading/deps.
- **Step scan:** each step has exact files, signatures, tests/commands. Vico signature verification prevents guessing.
- **Type consistency:** `formatAxisDateTime`, `resetTarget`, `shouldFollowLatest`, `CrosshairAnchor`, `anchorFromTarget` unique; `Candle`, `Timeframe`, `ChartViewModel` unchanged.
- **Review Focus:** five items pinned by tasks/tests/screenshots.
- **Proportion:** no full source transcript; signatures and assertions only.
