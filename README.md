# AI BBMA PRO SIGNAL – DERIV LIVE

Android application project targeting Android 9 (API 23+) and newer.

## Current prototype
- Dark black-and-gold Android interface.
- Market selector for Gold (XAUUSD) and Bitcoin (BTCUSD).
- Deriv public WebSocket connection scaffold.
- GitHub Actions workflow builds a debug APK artifact.

## Important status
This is an early connectivity/UI prototype, not a finished trading signal engine.
BUY/SELL decisions, BBMA Reentry + original SNR validation, H4/H1/M15/M5 candle analysis,
risk levels, trade journal learning, and robust historical backtesting are not implemented yet.
The app deliberately displays WAIT until those features are implemented and tested.
No profitability or signal-accuracy claim is made.

## Build
Open the repository's Actions tab and inspect the "Build Android APK" workflow.
A successful run publishes `app-debug.apk` as an artifact.
