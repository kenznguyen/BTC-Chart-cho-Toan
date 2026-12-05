# Delta Design: TradingView-like chart interaction — V1.1

Status: proposed

## Intent and why

Sau smoke trên máy, chart đã có nến thật nhưng thiếu các thao tác cơ bản mà người dùng kỳ vọng khi đối chiếu TradingView: thang giá bên phải, đường giá hiện tại, kéo/thu phóng, và con trỏ đọc dữ liệu nến. Mục tiêu là bổ sung các tương tác này mà không bỏ Vico hay viết lại renderer.

## Goals

- Có **trục giá bên phải** (`endAxis`) và **trục thời gian dưới** (`bottomAxis`) với nhãn dễ đọc.
- Có **đường giá hiện tại** nằm ngang, màu theo chiều tăng/giảm, với nhãn giá tại trục phải.
- Chart **kéo ngang được** (pan) và **thu phóng được** (pinch), không bị “khoá cứng”.
- Có **con trỏ/chạm vào nến** hiển thị đầy đủ `O/H/L/C`, thời gian, và đường crosshair dọc/ngang.
- Giữ nguyên realtime, sáu timeframe, symbol `BTCUSDT.P`, không giao dịch.
- Không làm chart nhảy khi nến realtime cập nhật.

## Non-goals

- Không chuyển sang WebView/TradingView widget.
- Không viết lại bằng Compose Canvas.
- Không thêm indicator cụ thể (vẫn defer theo V1).
- Không thêm order book, watchlist, account, alert, drawing tool.

## Anti-goals

- Không dùng y-range mặc định của Vico (đưa 0 vào range) hay `Intrinsic` thuần (bám từng tick) vì cả hai làm chart sai/nhảy.
- Không bật animation diff cho mỗi transaction realtime.
- Không thêm dependency mới.

## Constraints

- Kotlin + Jetpack Compose, single `app` module; Vico `3.4.0` (`com.patrykandpatrick.vico:compose`) đã được approve; OkHttp `5.5.1`, test JUnit `4.13.2`.
- Source docs Vico 3.4.0 đã kiểm tra: `VerticalAxis.rememberEnd`, `HorizontalAxis.rememberBottom`; `CartesianMarker`/`DefaultCartesianMarker`, `CandlestickCartesianLayerMarkerTarget`; `Decoration`/`HorizontalLine`; `CartesianChartHost(animationSpec, initialAnimationSpec)`; `rememberVicoScrollState(scrollEnabled=true, initialScroll=Scroll.Absolute.Start, autoScrollCondition=AutoScrollCondition.Never)`; `rememberVicoZoomState(zoomEnabled=true, initialZoom=Zoom.Content, minZoom=Zoom.Content, maxZoom=...)`.
- `Candle` full shape, epoch-ms, OHLCV `Double`; `x` hiện là chronological index, chưa có time formatter thật.
- Các sửa chưa commit từ smoke phải được đưa vào delta này: `StableCandleRangeProvider`, `animationSpec=null`, `initialAnimationSpec=null`, `15m` không wrap.
- Không secrets, không root/adb/shizuku trừ khi user yêu cầu (smoke đã được user cho phép).
- Standing instruction: show plan before changing config, verify after install.

## Approaches

### A — Giữ Vico + bổ sung native (chosen)

Dùng API có sẵn của Vico: `endAxis`, `bottomAxis`, `HorizontalLine`, `DefaultCartesianMarker` (hoặc custom `CartesianMarker` nếu cần OHLC), cấu hình `VicoScrollState`/`VicoZoomState`. Trade-off: crosshair kiểu TradingView đầy đủ có thể cần custom `Decoration`; marker mặc định thiên về tooltip. Vẫn testable, không dependency mới.

### B — Compose Canvas tự vẽ (rejected)

Toàn quyền crosshair/axis/zoom. Trade-off: bỏ Vico, viết lại renderer, tests, rủi ro cao; không cần cho 5 tính năng này.

### C — TradingView WebView (rejected)

Giao diện gần nhất nhưng license/network, không native, không offline, không kiểm soát domain/data.

## Chosen how (builder calls)

- `chart/CandlestickChart.kt`:
  - truyền `endAxis = VerticalAxis.rememberEnd(...)`, `bottomAxis = HorizontalAxis.rememberBottom(...)` vào `rememberCartesianChart`.
  - dùng `HorizontalLine` decoration hoặc layer tương đương cho last close, lấy từ `candles.lastOrNull()?.close`.
  - cấu hình `marker` với `rememberDefaultCartesianMarker` + `ValueFormatter`/`CandlestickCartesianLayerMarkerTarget` để đọc `opening/closing/low/high`; nếu default marker không đủ crosshair ngang, thêm `Decoration` tối giản.
  - `rememberVicoScrollState(scrollEnabled=true, initialScroll=Scroll.Absolute.Start, autoScrollCondition=AutoScrollCondition.Never)`, `rememberVicoZoomState(zoomEnabled=true, initialZoom=Zoom.Content, minZoom=Zoom.Content)`; explicit `initialScroll` mỗi lần đổi timeframe nếu cần reset.
- `chart/StableCandleRangeProvider.kt` giữ nguyên; reset khi `candles.isEmpty()`.
- `chart/CandleChartModel.kt` tiếp tục `x=index`; nếu cần nhãn thời gian, map `index -> openTime` qua formatter/ExtraStore thay vì đổi domain.
- `ui/TimeframeSelector.kt` giữ `maxLines=1`.
- Không thay đổi `Candle`, repository, ViewModel contract.
- Tests JVM cho: range provider, model conversion, marker formatter/value extraction nếu tách pure; instrumented/manual smoke cho pan/zoom/crosshair vì Compose/Vico touch không test JVM.
- Verification: build/test/lint; cài APK; screenshot ít nhất `1m`, `5m`; thao tác kéo, pinch, chạm nến; kiểm tra last-price line và axes; logcat no exception. Không claim visual nếu chưa screenshot.

## Open questions

- Không còn open question blocking; user chose OHLC đầy đủ cho marker.
- Time-axis label chính xác theo `openTime` có thể làm trong slice này nếu đơn giản; nếu không, ghi rõ deferred và không giả vờ đã có.
