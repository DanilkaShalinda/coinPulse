<div align="center">

<img src="docs/icon.png" width="128" alt="CoinPulse icon">

# CoinPulse

**Live crypto prices in your Mac menu bar, and on your Android home screen and lock screen.**

You don't need an API key or an account. Prices stream in real time from Binance.

[![macOS CI](https://github.com/DanilkaShalinda/coinPulse/actions/workflows/macos.yml/badge.svg)](https://github.com/DanilkaShalinda/coinPulse/actions/workflows/macos.yml)
[![Android CI](https://github.com/DanilkaShalinda/coinPulse/actions/workflows/android.yml/badge.svg)](https://github.com/DanilkaShalinda/coinPulse/actions/workflows/android.yml)

![macOS 14+](https://img.shields.io/badge/macOS-14%2B-black?logo=apple)
![Swift](https://img.shields.io/badge/Swift-5.9%2B-F05138?logo=swift&logoColor=white)
![SwiftUI](https://img.shields.io/badge/UI-SwiftUI-0A84FF)
![Universal](https://img.shields.io/badge/Apple%20Silicon%20%2B%20Intel-universal-8E44AD)
![No API key](https://img.shields.io/badge/API%20key-not%20required-2ECC71)

<img src="docs/screenshots/hero.png" alt="CoinPulse showing BTC and ETH in the menu bar with the watchlist panel open" width="100%">

</div>

---

## Contents

- [Platforms](#platforms)
- [Why CoinPulse](#why-coinpulse)
- [Features](#features)
- [Screenshots](#screenshots)
- [Install](#install)
- [Using CoinPulse](#using-coinpulse)
- [Settings](#settings)
- [Data sources](#data-sources)
- [Privacy](#privacy)
- [Build from source](#build-from-source)
- [Making a release](#making-a-release)
- [Project structure](#project-structure)
- [Troubleshooting](#troubleshooting)

## Platforms

| Platform | Folder | Highlights |
|---|---|---|
| **macOS** | repo root (this page) | Menu bar ticker with a hover capsule and a watchlist panel |
| **Android** | [`android/`](android/README.md) | Home screen widgets, prices on the lock screen and status bar, price alerts with their own sounds and vibrations |
| iOS | `ios/` (planned) | |

## Why CoinPulse

Most price trackers want a browser tab, an account or an API key. CoinPulse is a small native macOS app that sits in your menu bar and stays out of your way. It shows only an icon until you hover over it. Then your pinned prices slide out in a capsule.

- **Native.** Written in SwiftUI and AppKit, with no Electron or web views. It has no Dock icon.
- **Real time.** Prices come from Binance's public WebSocket, about one update per second.
- **No setup.** It works on first launch. An optional free CoinMarketCap key adds more data.
- **Private.** There are no accounts, analytics or tracking. Your optional API key is stored in the macOS Keychain.

## Features

### Menu bar ticker
- **Expands on hover.** The icon unfolds into a capsule with up to three pinned tokens, each with its logo, price and a colored 24h change pill. Nearby menu bar items slide aside as it grows.
- **Hides itself.** The prices fold away 1, 2, 5 or 10 seconds after the mouse leaves. You can also set them to show all the time.
- **⌥-click to keep them visible.** Option-click the icon to keep prices showing until you ⌥-click again.
- **Right-click quick menu.** It lists your whole watchlist with prices and 24h change (click one to pin it). It also has Refresh, Settings, Hide Prices After, Launch at Login and Quit.

### Watchlist panel
- **Live rows.** Each row has the token logo, name, price and 24h change. A green dot means the price is streaming.
- **Sparklines.** Each row draws a small trend chart that builds up while the app runs (about the last 15 minutes).
- **Price flash.** A price briefly turns green when it ticks up and red when it ticks down.
- **Expandable details.** Click a row to see 24h high and low, 24h volume, 24h open and the trading pair. With a CoinMarketCap key you also get 1h and 7d change, market cap, rank and circulating supply.
- **Row actions.** Right-click a row to pin or unpin it, copy the price, open it on CoinMarketCap, move it up or down, or remove it.
- **Live status.** The header shows *Live* or *Connecting* and when prices last updated.

### Search and add tokens
- **Search by symbol or name.** Typing `sol` or `solana` both find Solana. Suggestions come from Binance's full token list, with the most traded tokens first.
- **Futures-only tokens.** New listings that only trade as Binance USDⓈ-M perpetual futures are still tracked. They get an orange **PERP** badge.
- **Tokens outside Binance.** With a CoinMarketCap key you can add any token CoinMarketCap lists. If several tokens share a symbol, CoinPulse asks which one you mean.

### Reliability
- **Reconnects on its own.** If the WebSocket drops, CoinPulse retries with exponential backoff, up to every 30 seconds. A REST snapshot every 60 seconds fills any gaps.
- **Wakes up cleanly.** After your Mac sleeps, CoinPulse reconnects and refreshes right away.
- **Follows token moves.** If a futures-only token gets a spot listing, CoinPulse switches it to the spot market for you.
- **Light on CPU.** Stream updates are batched once per second, so the UI doesn't redraw on every message.

## Screenshots

| Token details | Search |
|:---:|:---:|
| <img src="docs/screenshots/details.png" width="400" alt="Expanded BTC row showing 24h high, low, volume and open"> | <img src="docs/screenshots/search.png" width="400" alt="Search suggestions with volume and PERP badges"> |
| **Click any row** to see 24h stats and actions | **Search by symbol or name.** Suggestions are sorted by volume |

| Settings | |
|:---:|:---|
| <img src="docs/screenshots/settings.png" width="400" alt="Settings panel"> | **Settings** live inside the panel. Choose how long prices stay in the menu bar, what the capsule shows, your currency and launch at login. You can also connect an optional CoinMarketCap key here. |

**Menu bar: idle (top) and on hover (bottom)**

<img src="docs/screenshots/menubar.png" alt="Menu bar showing the collapsed icon and the expanded price capsule" width="100%">

<sub>The screenshots are rendered from CoinPulse's own SwiftUI views using live Binance prices. The wallpaper and menu bar behind them are mock-ups.</sub>

## Install

### Option 1: Download

1. Download the latest `CoinPulse-<version>.dmg` from the [**Releases**](https://github.com/DanilkaShalinda/coinPulse/releases) page.
2. Open the DMG and drag **CoinPulse** into **Applications**.
3. Open it. The CoinPulse icon appears near the top right of your menu bar.

> **First launch:** the app is ad-hoc signed, not notarized by Apple, so macOS will warn you the first time you open it. Go to **System Settings → Privacy & Security**, scroll down and click **Open Anyway**. Or run this once in Terminal:
> ```bash
> xattr -dr com.apple.quarantine /Applications/CoinPulse.app
> ```

### Option 2: Build it yourself

```bash
git clone https://github.com/DanilkaShalinda/coinPulse.git
cd coinPulse
./build-app.sh --install   # builds, copies to /Applications and launches it
```

**Requirements:** macOS 14 Sonoma or later, and Xcode 15+ or the Xcode Command Line Tools (Swift 5.9+).

## Using CoinPulse

| Action | What it does |
|---|---|
| **Hover** over the icon | Shows your pinned prices in a capsule |
| **Click** the icon | Opens or closes the watchlist panel |
| **⌥-click** the icon | Keeps prices visible until you ⌥-click again |
| **Right-click** the icon | Opens the quick menu: watchlist, Refresh, Settings, Launch at Login, Quit |
| Type in **Search tokens** | Finds tokens by symbol or name. Press **Return** to add that symbol, or the top match if no symbol matches exactly |
| **Click a row** | Shows the token's details |
| Click 📌 on a row | Pins the token to the menu bar capsule (up to 3 are shown) |
| **Right-click a row** | Pin, copy price, open on CoinMarketCap, move up or down, remove |
| **⌘Q** in the panel | Quits CoinPulse |

The first time you run it, the watchlist has **BTC** (pinned), **ETH** and **SOL**.

## Settings

Open them with the ⚙︎ button in the panel or **Settings…** in the right-click menu.

| Section | Setting | Options |
|---|---|---|
| Menu bar | Hide prices after | 1 s, **2 s** (default), 5 s, 10 s, Always |
| | Show token symbol | On / Off |
| | Show 24h change | On / Off |
| Prices | Currency | **USD**. EUR, GBP, AUD, CAD, INR, LKR, JPY, SGD and AED need a CoinMarketCap key |
| CoinMarketCap | API key | Optional. It's checked when you connect it and then stored in the Keychain |
| | Update details | Every 5, 10, **15**, 30 or 60 min |
| General | Launch at login | On / Off |

## Data sources

| Data | Source | Key / cost |
|---|---|---|
| Live price (~1 update/s), 24h change, high, low, volume | Binance public WebSocket + REST, `SYMBOL/USDT` pairs | None, free |
| Tokens only listed as perpetuals (**PERP**) | Binance USDⓈ-M futures (`fstream.binance.com`) | None, free |
| Token search, names, logos | Binance token list. Names and logos use an unofficial endpoint, so they may sometimes be missing | None, free |
| *Optional:* market cap, rank, supply, 1h and 7d change, tokens not on Binance, non-USD currencies | CoinMarketCap `/v2/cryptocurrency/quotes/latest` | [Free key](https://pro.coinmarketcap.com/signup) |

**About CoinMarketCap credits:** the free plan gives 15,000 credits a month. Refreshing every 15 minutes uses about 2,880 of them. The Settings panel shows your estimated monthly use and warns you if it would go over.

**Notes**
- Prices are in USDT, which is about the same as USD.
- binance.com is blocked in a few countries, including the US. See [Troubleshooting](#troubleshooting).

## Privacy

- CoinPulse has no account, analytics, telemetry or tracking.
- It only connects to Binance's public market-data endpoints, and to CoinMarketCap if you add a key.
- Your CoinMarketCap key is stored in the **macOS Keychain**, never in a plain file.
- Your watchlist and preferences are stored in `UserDefaults` under the `app.coinpulse.menubar` domain.

Full policy: [Privacy Policy](docs/privacy.md).

## Build from source

```bash
./build-app.sh            # builds build/CoinPulse.app (native arch, ad-hoc signed)
./build-app.sh --install  # also copies it to /Applications and launches it
swift run                 # quick dev run from the terminal (Launch at Login needs the .app)
```

It's a plain Swift Package (`Package.swift`) with no dependencies. You can also open the folder in Xcode.

## Making a release

```bash
./release.sh
```

This builds a **universal** (Apple Silicon + Intel) app and writes these to `dist/`:

- `CoinPulse.app`
- `CoinPulse-<version>.dmg`, a drag-to-Applications installer
- `CoinPulse-<version>.zip`

The version comes from `CFBundleShortVersionString` in [`Resources/Info.plist`](Resources/Info.plist).

**Signed and notarized builds** need an Apple Developer account:

```bash
xcrun notarytool store-credentials coinpulse-notary   # one time
SIGN_IDENTITY="Developer ID Application: Your Name (TEAMID)" \
NOTARY_PROFILE="coinpulse-notary" ./release.sh
```

To regenerate the app icon, run `swift scripts/make-icon.swift`. `release.sh` does this for you if `Resources/AppIcon.icns` is missing.

## Project structure

```
CoinPulse/
├── android/                  # Android app (Kotlin, Compose). See android/README.md
├── .github/workflows/        # CI: macOS build, Android checks and build
├── Package.swift
├── build-app.sh              # build (and optionally install) the .app
├── release.sh                # universal .app + .dmg + .zip, optional notarization
├── Resources/
│   ├── Info.plist            # LSUIElement = menu bar only, no Dock icon
│   └── AppIcon.icns
├── scripts/make-icon.swift   # draws the app icon
└── Sources/CoinPulse/
    ├── main.swift            # AppKit entry point + hidden Edit menu (⌘C/⌘V in text fields)
    ├── PriceStore.swift      # app state, timers, persistence, launch at login
    ├── BinanceLiveFeed.swift # Binance REST client + WebSocket stream (spot & futures)
    ├── CMCClient.swift       # optional CoinMarketCap API client
    ├── Keychain.swift        # API key storage
    ├── Models.swift          # Token, Quote, MarketTick, formatting, colors
    ├── StatusBarController.swift  # menu bar item, hover capsule, popover, right-click menu
    ├── MenuContentView.swift # panel: header, search, watchlist, footer
    ├── TokenRow.swift        # row, sparkline, change pill, details grid
    └── SettingsPanel.swift   # settings form
```

**How data flows**

```
Binance WebSocket ──► BinanceLiveFeed ──┐  (ticks batched 1×/s)
Binance REST (60 s) ────────────────────┼──► PriceStore (@Published) ──► SwiftUI panel
CoinMarketCap (optional, 5–60 min) ─────┘                         └──► StatusBarController capsule
```

## Troubleshooting

| Problem | Fix |
|---|---|
| "CoinPulse can't be opened" on first launch | See [First launch](#option-1-download) above |
| Header says **Connecting** for a long time | Binance may be blocked on your network or in your country. Try a different network or VPN, or add a CoinMarketCap key and pick a currency other than USD, which switches prices to CoinMarketCap |
| "isn't listed on Binance" when adding a token | Add a free CoinMarketCap key in Settings to track tokens outside Binance |
| A token's name or logo is missing | Names and logos come from a best-effort Binance endpoint. The price is still correct |
| Launch at Login doesn't stick | It only works for the bundled `CoinPulse.app` in `/Applications`, not `swift run` |
| I can't find the icon | macOS hides menu bar items when the bar is full. Quit a few other menu bar apps, or hold ⌘ and drag icons to make room |

---

<div align="center">
<sub>Built with SwiftUI · Market data from Binance and CoinMarketCap · Not financial advice</sub>
</div>
