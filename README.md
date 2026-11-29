# CoinPulse — crypto prices in your Mac menu bar

Native SwiftUI menu bar app (macOS 14+). No Dock icon. **Works out of the box, with no API key.**

## Run it
```bash
./build-app.sh            # builds build/CoinPulse.app
./build-app.sh --install  # copies to /Applications and launches it
```

## Data sources
| What | Source | Key / cost |
|---|---|---|
| Live price (about 1 update/sec), 24h change, high/low, volume | Binance public WebSocket + REST, `SYMBOL/USDT` pairs | None, free |
| Token search, names, logos | Binance token list (names and logos use an unofficial endpoint, so they're best effort) | None, free |
| *Optional:* market cap, rank, supply, 1h/7d change, tokens not on Binance, non-USD currencies | CoinMarketCap `/v2/cryptocurrency/quotes/latest` | Free key, set in Settings. Every 15 min ≈ 2,880 of the 15,000 free credits a month |

Tokens that aren't on Binance spot are priced from Binance USDⓈ-M perpetual futures and get a **PERP** badge. Examples are new launches such as IRYS and COLLECT. The futures stream is `wss://fstream.binance.com/market/stream`.

Notes:
* Prices are in USDT, which is about the same as USD.
* binance.com is blocked in a few countries, such as the US.

## Using it
* **Menu bar** (only the CoinPulse icon is shown by default):
  * **Hover:** your pinned prices slide out in a capsule. They hide again 2 s after the mouse leaves; change this under *Hide prices after*, including *Always*.
  * **Click:** opens or closes the details panel.
  * **⌥-click:** keeps the prices visible until you ⌥-click again.
  * **Right-click:** quick menu. It lists your watchlist with prices (click a token to pin it) plus Open, Refresh, Settings, Hide Prices After, Launch at Login and Quit.
* **Add a token:** type a symbol or a name (e.g. `sol` or `solana`) and pick a suggestion.
* **See details:** click a row.
* **Pin a token to the capsule:** click 📌.
* **More actions:** right-click a row to reorder, copy the price, open it on CoinMarketCap, or remove it.

## Code
Everything is in `Sources/CoinPulse/`:
* `PriceStore` — state, timers, persistence
* `BinanceLiveFeed` — Binance REST + WebSocket
* `CMCClient` — optional CoinMarketCap API
* `StatusBarController` — menu bar item, capsule animation, popover, right-click menu
* The remaining files are SwiftUI views.

## Making a release (shareable app)
```bash
./release.sh
```
This writes to `dist/`:
* `CoinPulse.app` — runs on both Apple Silicon and Intel Macs, macOS 14 or later
* `CoinPulse-<version>.dmg` — drag-to-Applications installer
* `CoinPulse-<version>.zip`

The version number comes from `CFBundleShortVersionString` in `Resources/Info.plist`. Bump it before each release.

### Opening it on another Mac (unsigned build)
Without an Apple Developer ID, macOS will warn that the app is from an unidentified developer. To open it the first time:
1. Open the app once (macOS will block it).
2. Go to **System Settings → Privacy & Security** and click **Open Anyway**.

### Publishing properly (no warnings)
1. Join the Apple Developer Program ($99/yr) and create a **Developer ID Application** certificate in Xcode.
2. Save your notarization credentials once:
   ```bash
   xcrun notarytool store-credentials coinpulse-notary
   ```
3. Build a signed and notarized release:
   ```bash
   SIGN_IDENTITY="Developer ID Application: Your Name (TEAMID)" NOTARY_PROFILE=coinpulse-notary ./release.sh
   ```
4. Share the `.dmg`, e.g. on a website or GitHub Releases. Add Sparkle later if you want auto-updates.

To publish on the **Mac App Store** instead, the app would need App Sandbox enabled (with network client access), an Xcode project, and App Store review.

### Before publishing publicly
* Change the bundle ID `app.coinpulse.menubar` in `Info.plist` to a domain you own.
* Check that the name "CoinPulse" isn't taken.
* Read Binance's API terms and CoinMarketCap's terms for redistributing their data. The token names and logos come from endpoints Binance doesn't document.
