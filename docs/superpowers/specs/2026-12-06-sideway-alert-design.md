# Delta Design: Sideway breakout → retest alert

Status: proposed (branch `feature/sideway-alert`, base `feature/indicators`)

## Intent and why

Người dùng muốn được cảnh báo khi giá phá một vùng giá rồi retest lại biên vừa phá. Logic hiện tại là port của Pine "Breaks and Retests [HG]" (HoanGhetti), thay cho PAC band và các detector tự viết trước đó (đã supersede).

## Goals

- Phát hiện breakout khỏi PAC band khi trước đó giá ở trong band.
- Cảnh báo khi giá **retest** đúng biên vừa phá (chạm biên nhưng vẫn giữ ngoài band), không phải vào lại hẳn.
- Hiển thị **notification hệ thống** với `BTCUSDT.P`, hướng (up/down), giá.
- Toggle bật/tắt trong sheet Indicators; lưu local.
- Chỉ một cảnh báo cho mỗi lần breakout; reset khi giá quay vào band hoặc quá thời hạn.

## Non-goals

- Không push server, không cảnh báo qua email/telegram.
- Không thêm dependency.
- Không trading/order.
- Không nhiều mức độ alert cấu hình phức tạp trong V1.

## Anti-goals

- Không spam notification mỗi nến.
- Không báo retest khi giá đã quay lại trong band.
- Không giả vờ chạy nền nếu không có service.

## Constraints

- App hiện pause collection khi `ON_PAUSE` (ChartViewModel), nên **không có dữ liệu khi app ở background**. Notification trong lúc app mở là khả thi; cảnh báo khi app đóng cần **foreground service** giữ kết nối.
- `POST_NOTIFICATIONS` (Android 13+) là runtime permission; phải khai báo manifest + xin quyền.
- minSdk 24, Java 17, arm64, Vico đã bỏ; LWC 5.2.1.
- Không root/adb/shizuku trừ khi user yêu cầu.

## Approaches

### A — Foreground-only V1 (superseded)

Detector chạy trong `LwcChart` (đã có PAC), callback `onSidewayAlert`; `ChartScreen` post notification. Chỉ hoạt động khi app đang mở. Trade-off: đơn giản, không service, nhưng không cảnh báo khi app nền.

### B — Foreground service (chosen)

`SidewayAlertService` giữ kết nối Binance + detector khi app nền, notification thường trực khi đang chạy và notification cảnh báo khi retest. Trade-off: service lifecycle, Android 14 type `dataSync`, pin, quyền, test khó hơn, nhưng cảnh báo thật khi không nhìn màn hình.

### C — WorkManager polling

Không phù hợp realtime WebSocket; loại.

## Chosen how (builder calls)

- Chart host hiện là `WebView` tự dựng (`assets/lwc/` + `chart/webview/`), dùng bản standalone `lightweight-charts 5.2.1`, vì wrapper Android không expose box/primitives. Box vẽ bằng `ISeriesPrimitive` với nền mờ + viền chấm; data gửi qua JSON bridge. `BreaksAndRetests` và service giữ nguyên.
- `chart/lwc/BreaksAndRetests.kt` port Pine "Breaks and Retests [HG]" (chế độ repaint mặc định "On", dùng close):
  - `RetestConfig(lookback=20, barsSinceBreakout=2, retestValidBars=2)`.
  - `pivotLowAt/pivotHighAt` mô phỏng `ta.pivotlow/high(high|low, bb, bb)` xác nhận sau 20 nến.
  - Pivot low mở box support `[pivot low, min(low kế cận)]`; pivot high mở box kháng cự `[max(high kế cận), pivot high]`. Pivot mới đóng box cũ tại nến pivot.
  - Breakout: close cắt xuống đáy box support hoặc cắt lên đỉnh box kháng cự (`ta.crossunder/crossover(close, ...)`).
  - Sau breakout > 2 nến: xét `s1..s4/r1..r4` để có potential retest; trong tối đa 2 nến, close phải vượt lại low/high tại nến potential (`retValue`) → retest xác nhận. Re-arm khi giá retest sâu hơn; reset state khi có pivot mới; mỗi event chỉ 1 retest.
  - **Chỉ alert retest xác nhận** (`sRetValid/rRetValid`); không alert breakout, potential retest hay pivot mới.
  - `RetestAnalysis(resistanceTop, resistanceBottom, supportTop, supportBottom, alerts)` để vẽ 4 biên box và cảnh báo.
- Alert retest dùng `SidewayAlert(openTime, direction, price)`; service dedupe theo `openTime` và bỏ qua snapshot lịch sử đầu tiên.
- Service độc lập, không phụ thuộc Activity/ViewModel: tự tạo `OkHttpClient` (ping) + `BinanceFuturesCandleRepository`, collect timeframe được truyền từ UI (mặc định M1 khi OS restart mất Intent).
- `SidewayAlertService : Service`, `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_DATA_SYNC)`, channel giám sát `IMPORTANCE_LOW`, channel cảnh báo `IMPORTANCE_HIGH`.
- UI toggle `alertEnabled` chỉ bật khi `POST_NOTIFICATIONS` được cấp; bật → `startForegroundService`, tắt → `stopService`; đổi timeframe → restart service với timeframe mới. Mọi chuỗi trong `strings.xml`.
- Manifest: `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`; service `android:foregroundServiceType="dataSync"`, `android:exported="false"`.

- `chart/lwc/SidewayAlert.kt` thuần:
  - `enum class AlertDirection { UP, DOWN }`
  - `data class SidewayAlert(val openTime: Long, val direction: AlertDirection, val price: Double)`
  - `fun detectSidewayRetests(candles: List<Candle>, pacLow: List<Double>, pacHigh: List<Double>, retestWindowBars: Int = 20, toleranceRatio: Double = 0.001): List<SidewayAlert>`
  - State machine: in-zone → breakout (close > pacHigh hoặc < pacLow) → trong `retestWindowBars`: nếu retest (UP: `low <= pacHigh + tol` và `close >= pacHigh`; DOWN đối xứng) → alert một lần; nếu close quay vào band hoặc hết window → reset.
- `IndicatorSettings` thêm `alertEnabled: Boolean = false`; storage format mở rộng (backward compatible).
- `LwcChart(..., alertEnabled: Boolean, onSidewayAlert: (SidewayAlert) -> Unit)`; `LaunchedEffect` detect trên `ordered + swing` và chỉ gửi alert mới (so `openTime` cuối).
- `notification/SidewayAlertNotifier.kt`: tạo channel `sideway_alerts`, post notification (icon app, title symbol, text direction + price).
- `AndroidManifest.xml`: `POST_NOTIFICATIONS`.
- `MainActivity`: xin quyền khi toggle bật (ActivityResultContracts.RequestPermission) hoặc khi mở app lần đầu có toggle.
- `ChartScreen`: toggle trong sheet; khi bật mà chưa có quyền → xin quyền; nếu bị từ chối → tắt toggle và giữ im lặng (không crash).
- Tests JVM: detector (UP retest, DOWN retest, re-enter cancels, window expiry, one alert only, no alert without prior in-zone), settings round trip/clamp.
- Verify: assembleDebug, testDebugUnitTest, lint; device smoke nếu ADB.

## Open questions

- Có cần foreground service (approach B) ngay trong V1 không? Mặc định V1 = foreground-only; nếu muốn cảnh báo khi app nền, đó là delta tiếp theo.
- Tolerance mặc định `0.1%` của band width; có thể chỉnh sau.
