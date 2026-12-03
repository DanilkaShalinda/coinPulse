---
title: CoinPulse Privacy Policy
---

# CoinPulse Privacy Policy

_Effective date: December 3, 2026_

This policy covers the CoinPulse apps for Android and macOS.

## The short version

CoinPulse does not collect, store or share any personal information. There is no account to sign up for, and the
app has no analytics, advertising or tracking.

## Data that stays on your device

CoinPulse saves your settings on your device so the app works the way you left it:

- the coins on your watchlist
- your price alerts
- recently downloaded prices, so the app and widgets have something to show while offline
- display preferences, such as showing a price on the lock screen
- on macOS, an optional CoinMarketCap API key, if you add one, kept in the macOS Keychain

This data is never sent to us. On Android, it may be included in your device's own Google backup if you have
backups turned on; that backup is handled by Google under your Google account settings. Uninstalling the app
deletes this data from the device.

## Services the app connects to

To show prices, CoinPulse requests public market data directly from these services:

- **Binance** (`api.binance.com`, `fapi.binance.com`, `www.binance.com`): prices, price changes and the list of
  coins.
- **CoinMarketCap** (`s2.coinmarketcap.com`, and on macOS `pro-api.coinmarketcap.com` only if you add your own
  API key): coin logos and extra market details.

These requests contain no personal information; they only name the coins being looked up. Like any website, these
services can see your device's IP address when it connects to them. Their handling of that is covered by their
own privacy policies:

- Binance: <https://www.binance.com/en/privacy>
- CoinMarketCap: <https://coinmarketcap.com/privacy/>

## Permissions (Android)

- **Internet and network state**: to download prices.
- **Notifications**: to show your price alerts.
- **Vibration**: for alert vibration patterns.
- **Foreground service**: to keep checking prices for your alerts while the app is in the background.

## Children

CoinPulse is not directed at children under 13 and does not knowingly collect information from anyone.

## Changes

If this policy changes, the new version will be posted on this page with a new effective date.

## Contact

Questions about this policy: open an issue at <https://github.com/DanilkaShalinda/coinPulse/issues>.
