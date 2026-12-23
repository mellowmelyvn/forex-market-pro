# Forex Market Pro

A dark, mobile-first Android Forex analysis app.

## Current features
- Live indicative quotes for XAUUSD, EURUSD, GBPUSD and USDJPY from the configured online feed.
- Embedded TradingView charts with timeframe controls.
- ICT level-touch alerts for Order Blocks, Fair Value Gaps and liquidity levels.
- Android device notifications, with permission requested on Android 13 and newer.
- Network-aware background price checks using WorkManager (Android may defer periodic work; checks are approximately every 15 minutes, not tick-by-tick).
- Trading journal screen and ICT playbook.

## Important limitations
- Quotes are indicative and may differ from a broker's executable prices.
- Background alerts depend on the feed, network access, Android battery/background restrictions and notification permission.
- MSS/BOS confirmation alerts are not enabled; a simple price touch is not structure confirmation.
- The journal is not yet persistent across app restarts.

## Build
Pushes to `main` trigger the GitHub Actions Android debug APK build. The APK is uploaded as a workflow artifact.
