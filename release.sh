#!/bin/zsh
# Builds a distributable CoinPulse: universal (Apple Silicon + Intel) .app, .dmg and .zip in dist/.
#
#   ./release.sh                       # ad-hoc signed — fine for you and friends (see README)
#
# To publish (needs an Apple Developer account, $99/yr):
#   SIGN_IDENTITY="Developer ID Application: Your Name (TEAMID)" \
#   NOTARY_PROFILE="coinpulse-notary" ./release.sh
#   (create the profile once with:  xcrun notarytool store-credentials coinpulse-notary)
set -euo pipefail
cd "$(dirname "$0")"

VERSION=$(/usr/libexec/PlistBuddy -c "Print :CFBundleShortVersionString" Resources/Info.plist)
SIGN_IDENTITY="${SIGN_IDENTITY:--}"
NOTARY_PROFILE="${NOTARY_PROFILE:-}"
DIST="dist"
APP="$DIST/CoinPulse.app"
DMG="$DIST/CoinPulse-$VERSION.dmg"
ZIP="$DIST/CoinPulse-$VERSION.zip"

echo "▸ Building CoinPulse $VERSION (universal)…"
swift build -c release --arch arm64 --arch x86_64
BIN="$(swift build -c release --arch arm64 --arch x86_64 --show-bin-path)/CoinPulse"

[[ -f Resources/AppIcon.icns ]] || { mkdir -p build; swift scripts/make-icon.swift; iconutil -c icns build/AppIcon.iconset -o Resources/AppIcon.icns; }

echo "▸ Assembling app bundle…"
rm -rf "$DIST"; mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
cp "$BIN" "$APP/Contents/MacOS/CoinPulse"
cp Resources/Info.plist "$APP/Contents/Info.plist"
cp Resources/AppIcon.icns "$APP/Contents/Resources/AppIcon.icns"

echo "▸ Signing ($SIGN_IDENTITY)…"
if [[ "$SIGN_IDENTITY" == "-" ]]; then
  codesign --force --sign - "$APP"
else
  codesign --force --options runtime --timestamp --sign "$SIGN_IDENTITY" "$APP"
fi
codesign --verify --strict "$APP"

echo "▸ Creating DMG…"
STAGE=$(mktemp -d)
cp -R "$APP" "$STAGE/"
ln -s /Applications "$STAGE/Applications"
hdiutil create -volname "CoinPulse $VERSION" -srcfolder "$STAGE" -ov -format UDZO "$DMG" >/dev/null
rm -rf "$STAGE"
[[ "$SIGN_IDENTITY" != "-" ]] && codesign --force --sign "$SIGN_IDENTITY" "$DMG"

if [[ -n "$NOTARY_PROFILE" ]]; then
  echo "▸ Notarizing (takes a few minutes)…"
  xcrun notarytool submit "$DMG" --keychain-profile "$NOTARY_PROFILE" --wait
  xcrun stapler staple "$DMG"
  xcrun stapler staple "$APP"
fi

ditto -c -k --keepParent "$APP" "$ZIP"

echo "✓ Done:"
ls -lh "$DMG" "$ZIP"
lipo -archs "$APP/Contents/MacOS/CoinPulse" | sed 's/^/  architectures: /'
