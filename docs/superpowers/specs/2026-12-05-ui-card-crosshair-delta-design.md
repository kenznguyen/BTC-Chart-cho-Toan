# Delta Design: Mobile card UI + anchored crosshair — V1.2

Status: proposed

## Intent and why

Sau smoke, chart đã có nến, trục giá, last-price line, marker OHLC và pan/zoom nhưng người dùng đánh giá UI quá tối giản, thu/phóng chưa mượt, trục thời gian thiếu ngày tháng, nhãn OHLC không nằm sát nến và thiếu con trỏ xác định nến đang chỉ. Mục tiêu là làm chart dễ đọc trên điện thoại theo hướng **C — thẻ thông tin rõ ràng**, giữ Vico và không thêm dependency.

## Goals

- Giao diện sáng kiểu mobile dashboard: thẻ tóm tắt `BTCUSDT.P`, giá hiện tại, `24h Vol`; chart nằm trong thẻ riêng.
- Timeframe chips giữ nguyên sáu mốc, dễ bấm.
- Trục thời gian hiển thị **ngày tháng + giờ** (`dd/MM HH:mm` hoặc tương đương), không chỉ `HH:mm`.
- Pinch thu/phóng theo **trục thời gian**; trục giá tự co giãn theo nến trong view; có nút **Reset view**.
- **Kéo thả tự do**: chart không bị khoá vào nến đầu tiên bên trái, không tự snap về trái. Auto-follow chỉ bật khi user đang ở đầu nến mới nhất; sau khi kéo đi nơi khác thì giữ nguyên vị trí cho đến khi bấm Reset.
- Khi chạm nến: crosshair dọc + ngang đi theo nến, nhãn OHLC **nằm ngay cạnh nến**. Không dùng dải OHLC dưới chart.
- Last-price line vẫn hiển thị, màu theo hướng tăng/giảm, nhãn ở trục giá phải.
- Không làm chart nhảy khi realtime cập nhật; giữ tất cả bug fix V1.1.

## Non-goals

- Không dải OHLC dưới chart (user đã chọn bỏ).
- KhôngWebview/TradingView widget, không Canvas rewrite.
- Không thêm indicator, order book, trading, account, watchlist, alerts.
- Không thêm dependency.

## Anti-goals

- Không tạo y-range cố định cản pinching; y tự co theo nến visible.
- Không dùng auto-follow khi user đã kéo rời khỏi đầu nến mới nhất; không ép chart snap về nến đầu bên trái.
- Không dùng hardcoded UI copy;strings.xml.
- Không làm crosshair chỉ là tooltip mờ; phải biết đang chỉ nến nào.

## Constraints

- Kotlin + Jetpack Compose, single `app`; Vico `3.4.0`, OkHttp `5.5.1`, JUnit `4.13.2`; minSdk 24; Java 17.
- Vico APIs đã kiểm tra: `CartesianMarkerVisibilityListener`, `Decoration`, `VerticalAxis.rememberEnd`, `HorizontalAxis.rememberBottom`, `CartesianValueFormatter`, `VicoScrollState`/`VicoZoomState`, `rememberCartesianChart(decorations, marker, markerVisibilityListener)`.
- Pinch-x dùng Vico native; y-range do `StableCandleRangeProvider` + intrinsic range của nến visible; không custom y-zoom.
- `Candle`, `CandleRepository`, `ChartViewModel` contracts giữ nguyên; chỉ UI/chart adapter + strings/theme.
- Standing instruction: show plan before changing config; verify after install; adb chỉ khi user authorize.

## Approaches

### A — Giữ Vico + shell Compose theo C (chosen)

Dùng Vico native cho pinch-x/scroll, trục và marker; custom `Decoration` cho crosshair ngang + nhãn OHLC neo theo marker target; Compose Material3 light card theme cho shell. Trade-off: crosshair implementation cần custom decoration/state, nhưng không rewrite renderer, không dependency mới.

### B — Canvas tự vẽ (rejected)

Kiểm soát crosshair tuyệt đối nhưng bỏ Vico, viết lại renderer/test/gesture; rủi ro và phạm vi lớn hơn nhiều.

### C — TradingView WebView (rejected)

License/network, không native, không offline, không phù hợp hướng đã chọn.

## Chosen how

- `ui/ChartScreen.kt`, `ui/ChartStatusBar.kt`, `ui/TimeframeSelector.kt`, `res/values/themes.xml`, `res/values/strings.xml`:
  - Material3 light scheme; card summary, card chart, card control.
  - Strings for symbol, price, volume, timeframe, reset, status, date/time labels.
  - `TimeframeSelector` vẫn `maxLines=1`, six entries.
- `chart/CandlestickChart.kt`:
  - giữ axes, last-price line, producer, stable range, no animation; thay `AutoScrollCondition.OnModelGrowth` bằng condition tùy chỉnh: chỉ auto-scroll khi user đang ở cuối/đầu nến mới nhất (dùng `VicoScrollState.value/maxValue`), ngắt khi user kéo đi, bật lại khi Reset. `scrollEnabled=true`, kéo thả hai chiều tự do.
  - `CartesianMarkerVisibilityListener` captures current `CandlestickCartesianLayerMarkerTarget` into Compose state; custom `Decoration` draws horizontal crosshair at target close and vertical line is handled by Vico marker; label drawn near target candle via Vico marker `labelComponent`/`label` or custom decoration.
  - Reset view button calls `scrollState.scroll`/`zoomState.zoom` to latest + `Zoom.Content` (verify signatures from official docs/AAR).
- `chart/ChartAxes.kt`: time formatter changes to include date; pure, UTC, Locale.US; tested.
- `chart/CandleMarkerFormatter.kt`: label already OHLC; adjust to anchor near candle, no bottom strip.
- No domain/data/ViewModel contract changes.
- Verification: unit tests for new pure formatters/reset helper; `assembleDebug`, `testDebugUnitTest`, lint; device smoke only if ADB available/user authorizes, otherwise state honestly.

## Open questions

- Không còn blocking question. User chose C, pinch-x + y auto, crosshair + anchored OHLC, no bottom strip.
