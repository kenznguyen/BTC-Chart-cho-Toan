# Lightweight Charts Rebuild Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace Vico with TradingView's official `lightweight-charts-android` wrapper and rebuild the app's chart/state/UI layers around WebView-backed chart APIs, including attribution, preflight, anchored OHLC, 80-bar default view, and conditional auto-follow.

**Architecture:** Pure domain/data contracts survive only if chart-agnostic; all Vico chart code is deleted. The new chart layer hosts `ChartsView` in Compose, adapts candle snapshots to LWC series, owns WebView error handling, attribution, crosshair overlay, and viewport behavior. App state remains outside the WebView and drives the adapter.

**Tech Stack:** Kotlin, Jetpack Compose Material3, `com.tradingview:lightweightcharts:5.2.1` (WebView ES2020), OkHttp 5.5.1, JUnit 4.13.2, `adev`, device smoke with `adb` only when authorized.

**Spec:** `docs/superpowers/specs/2026-12-06-lightweight-charts-rebuild-design.md`

## Global Constraints

- No Vico in final source, tests, or version catalog.
- Add only wrapper dependency `com.tradingview:lightweightcharts:5.2.1`; verify exact version from official README before adding.
- minSdk 24 remains; wrapper needs WebView with ES2020 support.
- Mandatory attribution: notice + link `https://www.tradingview.com/` per official README.
- WebView bridge errors must be handled via `setOnErrorListener`; never let them silently crash main thread.
- Six timeframes exactly `1m`, `5m`, `15m`, `1h`, `4h`, `1D`.
- Default/Reset view shows latest 80 candles; up to 500 remain in data for panning back.
- Conditional auto-follow: follow only while pinned to latest edge; stop after user pans away; Reset re-pins.
- Anchored OHLC label near touched candle; no bottom OHLC strip.
- No indicators in migration slice; no trading/account/order book/watchlist/drawings.
- All user-facing copy in `strings.xml`; no secrets; no fake production data.
- Build/test/lint must pass; device visual/gesture smoke required before claiming parity; ADB currently empty.

## Review Focus

- **WebView missing/old** can leave a blank chart → pinned by pure `webViewSupported(version)` preflight tests in Task 2.
- **Bridge errors can crash main thread** → pinned by error listener wiring in Task 3 + manual smoke.
- **Attribute truthfulness**: attribution notice/link must be present → pinned by Task 3 resource/UI check.
- **Viewport semantics** (80-bar default, reset, auto-follow pin) can mismatch user intent → pinned by pure `visibleRange`/`shouldFollow` helpers in Task 4.
- **Candle→LWC series mapping** can lose order/values or create fake candles → pinned by pure adapter conversion tests in Task 3.

---

### Task 1: Dependency swap + preflight helpers

**Files:**
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`.
- Create: `app/src/main/java/com/example/btcchart/chart/lwc/WebViewPreflight.kt`.
- Create: `app/src/test/java/com/example/btcchart/chart/lwc/WebViewPreflightTest.kt`.

**Interfaces:** Consumes official README requirement WebView ES2020. Produces `internal data class WebViewStatus(val supported: Boolean, val reason: String?)` and `internal fun webViewSupported(webViewVersion: Int): Boolean` (builder sets threshold using documented ES2020 WebView version or a safe major-version check). No chart code yet.

- [ ] **Step 1: Write failing preflight tests**

Cases: known-good recent WebView version → supported; very old major → unsupported; zero/unknown → unsupported with reason non-null. Run focused `adev ./gradlew testDebugUnitTest --tests com.example.btcchart.chart.lwc.WebViewPreflightTest --console=plain`; expect FAIL unresolved.

- [ ] **Step 2: Add dependency now, remove Vico in Task 5**

Add `lightweightcharts = { group = "com.tradingview", name = "lightweightcharts", version.ref = "lightweightcharts" }` and `version = "5.2.1"`; `implementation(libs.lightweightcharts)`. Keep Vico until Task 5 deletes its chart code, otherwise intermediate tasks cannot compile. Verify from official README; no other new deps.

- [ ] **Step 3: Implement preflight helper, verify, commit**

Minimal pure Kotlin; focused test + `assembleDebug`; commit `build: swap Vico for lightweight-charts and add preflight`.

### Task 2: Preflight UI state

**Files:**
- Modify: `app/src/main/java/com/example/btcchart/ui/ChartScreen.kt`.
- Modify: `app/src/main/res/values/strings.xml`.
- Create: `app/src/test/java/com/example/btcchart/ui/ChartScreenPreflightTest.kt` if a pure status mapper is added.

**Interfaces:** Consumes `WebViewStatus`. Produces blocking state UI: `Loading`, `WebViewUnsupported(message, retry)`; chart shell not composed when unsupported.

- [ ] **Step 1: Add strings for unsupported WebView + retry**
- [ ] **Step 2: Add pure `preflightStatus(status): PreflightUiStatus` test if helper added; run RED**
- [ ] **Step 3: Wire preflight check before chart host**

Use Android `WebView.getCurrentWebViewPackage()` or documented equivalent; no root. When unsupported, show message only. Verify `assembleDebug`, focused test; commit `feat: WebView preflight state`.

### Task 3: LWC chart host + series adapter + attribution

**Files:**
- Create: `app/src/main/java/com/example/btcchart/chart/lwc/LwcChart.kt`.
- Create: `app/src/main/java/com/example/btcchart/chart/lwc/LwcCandleAdapter.kt`.
- Create: `app/src/main/java/com/example/btcchart/chart/lwc/LwcAttribution.kt`.
- Create tests: `app/src/test/java/com/example/btcchart/chart/lwc/LwcCandleAdapterTest.kt`.
- Modify: `app/src/main/res/values/strings.xml`, `app/src/main/AndroidManifest.xml` if INTERNET already present leave as-is.

**Interfaces:** Consumes `Candle`, `Timeframe`, `BtcUsdt`. Produces:
- `internal data class LwcCandle(val time: Long, val open: Double, val high: Double, val low: Double, val close: Double)`.
- `internal fun toLwcCandles(candles: List<Candle>): List<LwcCandle>` (sorted/deduped, no volume into price series).
- `internal fun latestClose(candles): Double?`.
- Composable `LwcChart(candles, onError, modifier)` hosting `ChartsView`, applying candlestick series, date-aware time scale, last-price line, error listener, attribution.

- [ ] **Step 1: Write failing adapter tests** (order, dedupe, empty, non-finite, latestClose). Run focused; expect FAIL.
- [ ] **Step 2: Implement pure adapter**
- [ ] **Step 3: Wire ChartsView via AndroidView using official README API; verify exact v5.2.1 Kotlin names from docs/AAR before coding. Set `setOnErrorListener`. Add attribution notice/link.**
- [ ] **Step 4: Verify focused + `assembleDebug`; commit `feat: LWC chart host and adapter`.**

### Task 4: Chart behaviors — crosshair, 80-bar view, auto-follow

**Files:**
- Modify: `chart/lwc/LwcChart.kt`.
- Create: `chart/lwc/ChartViewport.kt`.
- Create: `chart/lwc/AnchoredOhlcOverlay.kt`.
- Tests: `app/src/test/java/com/example/btcchart/chart/lwc/ChartViewportTest.kt`.

**Interfaces:** Produces pure `internal fun initialRange(total: Int): IntRange` → last 80 or all if fewer; `internal fun shouldFollowLatest(logicalEdge: Double, maxLogical: Double, pinned: Boolean): Boolean`; `internal fun candleAtTime(candles, time): Candle?`; composable anchored OHLC overlay driven by crosshair move. Verify exact LWC crosshair subscribe/logical scroll APIs from official docs/AAR.

- [ ] **Step 1: Write failing pure tests** (80 default, <80 case, edge/follow, candle mapping). Run RED.
- [ ] **Step 2: Implement helpers; wire LWC crosshair move → overlay + anchored OHLC label (no bottom strip).**
- [ ] **Step 3: Wire Reset to latest-80 range + re-pin; conditional auto-follow on series updates.**
- [ ] **Step 4: Verify focused + build; commit `feat: LWC viewport and crosshair behavior`.**

### Task 5: App state/UI rebuild + delete Vico

**Files:**
- Modify/rebuild: `ui/ChartScreen.kt`, `ui/ChartStatusBar.kt`, `ui/TimeframeSelector.kt`, `MainActivity.kt`.
- Delete: all Vico-specific files under `chart/` not replaced by `chart/lwc/`.
- Delete/update Vico-specific tests.
- Keep/port: `domain/`, `data/`, pure ViewModel/state logic if chart-agnostic.

**Interfaces:** App state feeds `LwcChart`; `onTimeframeSelected`, retry, pause/resume, reset remain reachable. Light card shell from UI C preserved.

- [ ] **Step 1: Remove Vico source/tests and verify no `patrykandpatrick` references remain**
- [ ] **Step 2: Rebuild shell around `LwcChart`, preserving six timeframe chips, status/retry/reset, light card theme, strings**
- [ ] **Step 3: Verify full `testDebugUnitTest` + `assembleDebug`; commit `refactor: rebuild UI around LWC`.**

### Task 6: Verification + honest handoff

**Files:** none unless checks fail.

- [ ] **Step 1: Run sequential `assembleDebug`, `testDebugUnitTest`, `lint`; expected PASS.**
- [ ] **Step 2: If ADB available and user authorizes: install, screenshot, verify 80-bar default, date axis, crosshair+anchored OHLC, pan/pinch, Reset, timeframe switch, reconnect, attribution, WebView error state. Else write `MANUAL NOT RUN`.**
- [ ] **Step 3: Final review + verification gate; no real-device claim without evidence.**

## Self-review

- **Spec coverage:** dependency, preflight, attribution, error listener, adapter, 80-bar view, auto-follow, anchored OHLC, UI rebuild, Vico removal, indicators deferred.
- **Step scan:** each step has exact files/helpers/tests/commands; LWC API verification prevents guessing signatures.
- **Type consistency:** `WebViewStatus`, `LwcCandle`, `toLwcCandles`, `initialRange`, `shouldFollowLatest`, `candleAtTime` unique.
- **Review Focus:** five items pinned by tasks/tests.
- **Proportion:** no full source transcript; this is a migration plan, not source code.
