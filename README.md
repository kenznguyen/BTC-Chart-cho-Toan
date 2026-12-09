# BTC Chart của Toàn

App Android xem chart **BTCUSDT.P** (Binance USDⓈ-M Futures) realtime kiểu TradingView:
nến, chỉ báo, box sideway và alert breakout/retest.

## Tính năng

- 6 khung thời gian: `1m 5m 15m 1h 4h 1D`, lịch sử tối đa 1500 nến (REST) + stream realtime (WebSocket).
- Chart Lightweight Charts chạy trong WebView: nến, Swing Tool (PAC), RSI, volume + tín hiệu,
  box sideway, marker `Br`/`Re` theo chế độ alert.
- Alert breakout/retest chạy bằng foreground service:
  - chuông mềm, rung ngắn;
  - lịch sử alert trong app;
  - action `Mute 1h` và `Open chart` ngay trên notification.
- Nhấn đúp vào chart mở chế độ toàn màn hình với 2 khung thời gian, mỗi khung có bộ chọn riêng.
- Dark mode theo hệ thống, nhớ mức zoom riêng cho từng khung thời gian.
- Không cần API key: chỉ dùng dữ liệu công khai của Binance.

## Yêu cầu

- Android 7.0+ (`minSdk 24`).
- JDK 17+ và Android SDK 37 để build.

## Build và chạy

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Kiểm tra chất lượng:

```bash
./gradlew testDebugUnitTest lint
```

## Ký bản release

Bản release dùng keystore riêng. Khai báo trong `local.properties` (đã git-ignore) hoặc biến môi trường:

```properties
RELEASE_STORE_FILE=/duong/dan/release.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
```

Thiếu cấu hình thì `assembleRelease` báo lỗi; có thể build tạm bằng debug key với `-PallowDebugSigning`.

## CI / Release

Workflow `.github/workflows/android.yml`:

- push `main` / pull request: unit test, lint, build debug.
- push tag `v*`: build APK release có ký và tạo GitHub Release.

Repository secrets cần có: `RELEASE_STORE_BASE64`, `RELEASE_STORE_PASSWORD`,
`RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.

## Kiến trúc

```
app/src/main/
  assets/lwc/                 chart JS (Lightweight Charts + app.js)
  java/com/example/btcchart/
    data/                     REST + WebSocket Binance, merge, retry, shared streams
    domain/                   Candle, Timeframe, merge
    chart/lwc/                chỉ báo, detector breakout/retest, WebView host
    chart/webview/            payload JSON gửi JS, bridge
    notification/             foreground service, alert, âm thanh, lịch sử
    ui/                       Compose UI, ViewModel, cài đặt
  res/                        strings, theme, icon, âm alert
app/src/test/                 JVM unit tests
```

## Chỉ báo và cách đọc

### Swing Tool (PAC)

- **Dải vàng**: EMA 34 của `high`, `close`, `low` (PAC high / close / low). Dải rộng = biến động lớn.
- **Đường xám**: EMA 89 của `close` (signal MA) - xu hướng trung hạn.
- **Màu nến** theo momentum MACD (12/26/9):
  - `lime`: momentum tăng và MACD > 0 (tăng tốc trong xu hướng tăng).
  - `green`: momentum vừa đảo xuống nhưng MACD vẫn > 0 (điều chỉnh trong xu hướng tăng).
  - `red`: momentum giảm và MACD < 0.
  - `orange`: trung tính.
- **Cách đọc**: giá trên cả PAC close và signal MA, nến xanh lá → xu hướng tăng;
  giá dưới cả hai, nến đỏ → xu hướng giảm. Chạm biên dưới dải vàng là vùng cân nhắc mua,
  biên trên là vùng cân nhắc bán.

### RSI

- Wilder RSI 14 trên close, vẽ ở pane dưới (tím). Nhãn `RSI` ở trục phải là giá trị mới nhất.
- **Cách đọc**: > 70 quá mua, < 30 quá bán, 40-60 trung tính.

### Volume

- Cột volume từng nến: xanh lá khi nến tăng, đỏ khi nến giảm.
- Đường/vùng vàng: SMA 20 của volume.
- Đột biến theo độ lệch chuẩn 20 nến và ATR 14:
  - vàng: > trung bình + 1,5σ (whale).
  - cam: > trung bình + 2,5σ (cực đại).
  - tím: cực đại nhưng thân nến < 0,3 ATR (hấp thụ - volume lớn, giá ít đổi).
- **Cách đọc**: volume lớn tại box/kháng cự có ý nghĩa hơn volume lớn giữa vùng trống.

### Box sideway, Breakout và Retest

- Box tạo từ pivot high/low lookback 20: box kháng cự (xanh mint) khi có pivot high,
  box hỗ trợ (đỏ) khi có pivot low.
- **Breakout** (`Br`): nến đóng cửa vượt biên box, xác nhận bằng close nến trước.
  Marker ở trên nến, một alert mỗi box.
- **Retest** (`Re`): sau breakout, giá quay lại chạm box và được xác nhận (close quay lại vượt biên),
  chỉ trong 2 nến sau breakout. Marker ở dưới nến.
- **Cách đọc**: `Br` = phá vùng; `Re` = kiểm tra lại vùng vừa phá. Retest giữ được vùng thường
  tiếp diễn tốt hơn; close quay ngược vào box là dấu hiệu phá vỡ giả.
- Alert mode: `Off` không báo, `Breakout` chỉ `Br`, `Retest` chỉ `Re`, `Both` cả hai.

### Đọc nhanh

1. Xu hướng: giá so với dải PAC vàng và signal xám.
2. Momentum: màu nến.
3. Vùng quan trọng: box xanh/đỏ.
4. Xác nhận: `Br`/`Re` + volume tại chỗ + RSI không đối nghịch.
5. Quá mua/quá bán: RSI.

## Lịch sử phiên bản

### v1.2.1

- Stream dùng chung tự tạo lại sau lỗi cuối: không còn mất dữ liệu vĩnh viễn.
- REST re-fetch không còn đóng băng nến đang cập nhật realtime.
- `Retry-After` rất lớn không tràn số thành retry ngay lập tức.
- Bỏ flag WebView không cần thiết và cache map nhãn để giảm chi phí mỗi tick.

### v1.2.0

- Thêm chế độ toàn màn hình 2 khung thời gian, mỗi khung có bộ chọn riêng.

## Ghi chú

- App chỉ xem dữ liệu: không đặt lệnh, không order book, không lưu API key.
- Dữ liệu Binance có thể trễ hoặc gián đoạn; đây không phải lời khuyên đầu tư.
