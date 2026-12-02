#!/bin/zsh
# Builds CoinPulse.app (menu bar app). Usage: ./build-app.sh [--install]
set -euo pipefail
cd "$(dirname "$0")"

swift build -c release

APP="build/CoinPulse.app"
rm -rf "$APP"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
cp .build/release/CoinPulse "$APP/Contents/MacOS/CoinPulse"
cp Resources/Info.plist "$APP/Contents/Info.plist"

# Ad-hoc signature: enough to run on your own Mac (no Apple Developer account needed).
codesign --force --sign - "$APP"
echo "Built $APP"

if [[ "${1:-}" == "--install" ]]; then
  pkill -x CoinPulse 2>/dev/null || true
  rm -rf /Applications/CoinPulse.app
  cp -R "$APP" /Applications/
  open /Applications/CoinPulse.app
  echo "Installed to /Applications and launched — look at the top-right of your menu bar."
fi
