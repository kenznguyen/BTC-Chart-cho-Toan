# Design: Rebuild BTC Chart on TradingView Lightweight Charts Android

Status: proposed

## Intent and why

User chose to move off Vico and rebuild the app around the official TradingView `lightweight-charts-android` wrapper. Goal: use TradingView's chart engine and plugin ecosystem as the foundation, accepting WebView dependency and required attribution, while preserving the app's core job: view Binance Futures `BTCUSDT` (`BTCUSDT.P`) realtime candles with six timeframes and a mobile card UI.

## Goals

- Replace all Vico rendering with `com.tradingview:lightweightcharts` (`ChartsView` + API bridge).
- Rebuild app architecture around the wrapper's asynchronous API: app state → chart adapter → WebView chart → attribution/error handling.
- Keep public-data-only, no-auth, no-trading scope.
- Keep six timeframes `1m`, `5m`, `15m`, `1h`, `4h`, `1D`.
- Preserve user-visible capabilities already built: candlestick with date-aware time axis, right price axis, last-price line, crosshair/OHLC readout, pan/pinch, Reset view, light card shell.
- Add mandatory TradingView attribution/notice and a WebView bridge error listener.
- Make chart adapter boundaries explicit so later indicators/plugins can land without rewriting app state.

## Non-goals

- No Vico code in final app; delete `chart/` Vico classes and tests.
- No indicators in the migration slice (they are the next priority after migration).
- No drawings, alerts, multiple symbols, exchange switching, order book, trading, accounts, screenshots, replay/backtest.
- No claim of exact TradingView web feature parity.

## Anti-goals

- Do not ignore WebView errors; README says bridge errors can crash on the main thread.
- Do not omit license attribution; README requires notice + link to `https://www.tradingview.com/`.
- Do not keep a half-Vico/half-LWC chart layer.
- Do not treat wrapper calls as synchronous; they are asynchronous in WebView.
- Do not reintroduce fixed y-range or animation churn.

## Constraints

- Official README facts (checked 2026-12-06): wrapper published as `com.tradingview:lightweightcharts:5.2.1`; minSdk 23; requires installed Android System WebView/Chrome WebView with ES2020; `ChartsView` placed in layout; chart config via `charts_view.api.applyOptions { ... }`; series via `add...Series` + `setData`; errors via `setOnErrorListener`; license is Apache-2.0 plus required attribution notice/link.
- Current app minSdk 24, Java 17, Android-only, arm64 build via AntiGem.
- Build/test/lint must stay green; real-device smoke required before visual/gesture claims; ADB currently unavailable unless user reconnects.
- No existing config changes until design and plan approved.
- Domain/data logic may be reused only if it remains chart-agnostic; otherwise rewrite under the new architecture.
- No new dependency beyond the wrapper and whatever official wrapper requires; no Vico.

Sources:
- https://github.com/tradingview/lightweight-charts-android
- https://github.com/tradingview/lightweight-charts

## Approaches

### A — Full rebuild around LWC wrapper (chosen)

Replace app shell/state/chart adapter with a new architecture using `ChartsView`, AndroidView bridge, explicit adapter for candle series and options, attribution UI, and WebView error listener. Trade-off: largest change, discards Vico-specific work and many chart tests, but matches user's decision and gives a clean base for TradingView plugins/indicators.

### B — Swap renderer only, keep current app layer (rejected)

Keep `ChartViewModel`/UI and replace just `CandlestickChart`. Cheaper and lower risk, but user explicitly chose full rebuild.

### C — Keep Vico (rejected)

Already evaluated; not the user's decision.

## Chosen how (builder calls)

- Dependency: add `com.tradingview:lightweightcharts:5.2.1` via version catalog; remove all Vico artifacts.
- New structure (builder may refine exact names):
  - `domain/`: pure `Candle`, `Timeframe`, `BtcUsdt`, chart-independent value types if kept.
  - `data/`: Binance REST/WS repository, mapper, connection events — keep only if contracts survive; otherwise port to new state model.
  - `state/`: app state/coordinator replacing `ChartViewModel` if needed; must be WebView-agnostic.
  - `chart/`: LWC adapter — `ChartsView` hosting composable, candle adapter (`setData`/`update`), options (time axis date format, price scale, crosshair, last-price line), error listener, attribution contract.
  - `ui/`: light card shell rebuilt around the new adapter; strings/theme.
- WebView: create once per chart host; do not recreate on every tick; lifecycle-owned; error listener records/reports bridge failures instead of crashing silently.
- Data flow: repository emits merged snapshots; adapter translates to LWC series updates in one place; no direct repository → WebView calls.
- **Auto-follow (builder-check decision):** preserve V1.2 rule. Track visible-range edge; auto-scroll on new candles only while pinned to the latest edge; stop after user pans away; Reset re-pins. LWC logical-range/scroll tracking is required; add follow/unfollow tests where possible and manual smoke.
- **OHLC readout (decision):** preserve anchored label next to the touched candle, no bottom strip. Subscribe to crosshair move, map time/value to candle, render overlay; native axis labels alone are insufficient.
- **Initial/Reset view (decision):** show the latest **80 candles**, readable on mobile; keep up to 500 in data for panning back. Reset restores the latest-80 range and re-pins follow.
- **WebView preflight (decision):** check WebView availability/ES2020 before creating the chart; on failure show a blocking "update WebView" state with retry, not a blank chart.
- Attribution: visible notice + `https://www.tradingview.com/` link in app UI, per README.
- Indicators: leave adapter seam; do not implement in migration slice.
- Tests: port pure domain/data tests; replace Vico adapter tests with LWC adapter contract tests where possible; instrumented/manual smoke for WebView rendering, gestures, errors. No fake market data in production.
- Verification: build/test/lint; install on device when ADB available; confirm date axis, crosshair, last-price, pan/pinch, timeframe switching, reconnect, attribution, no crash on bridge errors.

## Left to builder

- Exact LWC v5.2.1 Kotlin API names for candlestick series, price line, crosshair, time formatter, logical scroll/zoom, and series update.
- Whether to retain existing `domain/` and `data/` classes verbatim or port them into the new state model.
- Exact AndroidView lifecycle ownership and WebView error reporting UI.
- Exact method for Reset view using LWC scrollToRealTime/logical range APIs.
- Device smoke evidence; no visual claim without it.
