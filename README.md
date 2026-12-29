# AI TRADING SIGNAL PRO – DERIV LIVE

Android application for Android 9 (API 23) and newer.

## Current prototype
- Dark black-and-gold dashboard with BTCUSD, XAUUSD, EURUSD, GBPUSD, and USDJPY selectors.
- Deriv public WebSocket feed.
- Background foreground-service scanner monitors all five configured symbols independently.
- Each symbol requests M5, M15, H1, and H4 candles.
- SuperTrend ATR 10 / multiplier 3.0.
- Signal rule: M15/H1/H4 direction alignment, M15 pullback, then a closed M5 confirmation candle and noise filter.
- Signal notifications are deduplicated by symbol, direction, and closed M5 candle.
- GitHub Actions builds a debug APK artifact.

## Important limitations
- This is an indicator-rule prototype, not a proven profitable strategy. Test on a Deriv demo account first.
- The configured Deriv symbols must be available to the account/feed. If Deriv rejects a symbol, that pair will not produce signals.
- Background operation is best-effort and depends on Android battery/background settings. Force-stopping the app stops its service; reopen the app to restart scanning.
- The current dashboard pair selector still displays one selected pair, while the foreground scanner independently monitors all configured pairs.
- The scanner uses closed candles and does not use volume. It does not guarantee a signal frequency or profit.
- Android 13+ requires notification permission for visible signal alerts.

## Build
Open the repository Actions tab. A successful "Build Android APK" run publishes `app-debug.apk` as an artifact.
