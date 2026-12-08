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

## Ghi chú

- App chỉ xem dữ liệu: không đặt lệnh, không order book, không lưu API key.
- Dữ liệu Binance có thể trễ hoặc gián đoạn; đây không phải lời khuyên đầu tư.
