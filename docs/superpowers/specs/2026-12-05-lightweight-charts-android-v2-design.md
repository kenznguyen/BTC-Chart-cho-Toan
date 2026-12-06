# Design: Chuyển sang TradingView Lightweight Charts Android — V2

Status: proposed

## Intent and why

Người dùng muốn “chuyển hẳn” sang Lightweight Charts Android để có trải nghiệm giống TradingView (crosshair, price line, trục ngày tháng, pan/zoom mượt) với ít code render tự viết hơn Vico. Giữ nguyên phần dữ liệu Binance đã có; chỉ thay lớp chart.

## Goals

- Thay `chart/*` (Vico) bằng `com.tradingview.lightweightcharts.view.ChartsView` + `SeriesApi` (candlestick).
- Giữ `domain`, `data` (Binance REST/WS), `ChartViewModel`, `ChartUiState`, `ChartScreen` shell.
- Crosshair + tooltip OHLC, price line (last price), trục giá phải, trục thời gian ngày tháng, pan/zoom native của thư viện.
- Attribution TradingView bắt buộc + link.
- `setOnErrorListener` để lỗi bridge không crash.
- Không indicators/trading; sáu timeframe; `BTCUSDT.P`/`BTCUSDT`.

## Non-goals

- Không giữ Vico song song (xóa hẳn `vico-compose`).
- Không WebView widget, không tự viết Canvas.
- Không indicators/order book/trading.

## Anti-goals

- Không giả “native thuần” — đây là WebView wrapper.
- Không bỏ attribution.
- Không dùng dữ liệu fake trong production.

## Constraints

- Dependency `com.tradingview:lightweightcharts` (pin version từ Maven Central; README mẫu 5.2.1, core 5.x ESM/ES2020).
- minSdk 24; cần WebView provider ES2020; nếu thiếu → error state rõ ràng.
- Apache-2.0 + attribution TradingView.
- arm64-v8a build qua `adev`; verify.
- Giữ Binance public data, no secrets, no root/adb/shizuku trừ khi user yêu cầu.
- Standing instruction: show plan, verify sau khi cài/đổi config.

## Approaches

### A — Thay hẳn Vico bằng Lightweight Charts (chosen)

Xóa `chart/*` Vico + `vico-compose`; thêm `ChartsView`; map `Candle`→Lightweight Charts `CandlestickData`. Trade-off: refactor lớn nhưng đúng yêu cầu “chuyển hẳn”, ít code render tự viết.

### B — Giữ Vico, thêm Lightweight song song (rejected)

Trùng lặp, tăng APK, mâu thuẫn “chuyển hẳn”.

### C — WebView widget (rejected)

Không phải app native, license/network.

## Chosen how

- `chart/LightweightChart.kt`: wrapper `ChartsView` (AndroidView), tạo candlestick series, `setData`, `update`, price line last, layout light, localization, crosshair/tooltip mặc định thư viện, `setOnErrorListener`.
- `chart/CandleMapper.kt`: `Candle`→`CandlestickData(time=..., open/high/low/close)`; epoch-ms→`Time`.
- Xóa `CandlestickChart.kt`, `CandleChartModel.kt`, `StableCandleRangeProvider.kt`, `ChartAxes.kt`, `LastPriceLine.kt`, `CandleMarkerFormatter.kt`, `CrosshairState.kt`, `ChartFormatters.kt` (Vico-specific) + tests tương ứng; giữ `ChartFormatters` volume nếu còn dùng (tách phần volume).
- `ChartScreen` dùng `LightweightChart`; `ChartViewModel` bỏ `chartModelProducer` (Vico) — thay bằng state candles; `ChartUiState` bỏ producer.
- `MainActivity` giữ `ViewModelProvider`; thêm attribution `TextView`/strings.
- `build.gradle` bỏ `vico-compose`, thêm `lightweightcharts`; pin version.
- Tests: giữ domain/data/VM; thêm pure mapper test; instrumented/manu smoke cho WebView (ADB nếu user cho phép), nếu không → ghi rõ chưa verify.
- Verify: assembleDebug/test/lint; cài APK; smoke nếu ADB.

## Open questions

- Version pin cụ thể sẽ tra Maven Central khi thực thi.
- Nếu WebView thiết bị không hỗ trợ → báo, không claim.