// Draws the Google Play store graphics from the same colors and pulse line as the adaptive launcher icon
// (res/drawable/ic_launcher_background.xml and ic_launcher_foreground.xml):
//
//   icon-512.png              512 × 512 store icon
//   feature-graphic.png       1024 × 500 feature graphic
//   screenshot-1…4.png        1080 × 1920 phone screenshots: a caption above a drawing of the app's screens,
//                             using the app's own colors (ui/theme/Theme.kt) and wording (res/values/strings.xml).
//                             Prices in them are sample values.
//
// Usage: swift tools/make_play_graphics.swift [output folder, default: play]

import AppKit

// MARK: - Brand

/// The launcher icon's gradient colors.
let gradientStart = rgb(0x5C6BFF)
let gradientEnd = rgb(0x9E55FA)

/// The launcher icon's pulse line, in its 108 × 108 canvas: M30,55 H43 L48,41 L56,69 L63,35 L68,55 H78.
let pulse: [CGPoint] = [(30, 55), (43, 55), (48, 41), (56, 69), (63, 35), (68, 55), (78, 55)]
    .map { CGPoint(x: $0.0, y: $0.1) }
let pulseWidth: CGFloat = 6

/// The launcher canvas is 108 × 108 and its visible part is the middle 72 × 72.
let iconCanvas = CGRect(x: 18, y: 18, width: 72, height: 72)

func rgb(_ hex: UInt32, alpha: CGFloat = 1) -> CGColor {
    CGColor(
        srgbRed: CGFloat((hex >> 16) & 0xFF) / 255,
        green: CGFloat((hex >> 8) & 0xFF) / 255,
        blue: CGFloat(hex & 0xFF) / 255,
        alpha: alpha
    )
}

// MARK: - Drawing helpers

/// A context with the origin at the top left and y pointing down, like the vector drawables.
func makeContext(width: Int, height: Int) -> CGContext {
    guard
        let context = CGContext(
            data: nil,
            width: width,
            height: height,
            bitsPerComponent: 8,
            bytesPerRow: 0,
            space: CGColorSpace(name: CGColorSpace.sRGB)!,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        )
    else {
        fatalError("Could not create a \(width) × \(height) drawing context")
    }
    context.translateBy(x: 0, y: CGFloat(height))
    context.scaleBy(x: 1, y: -1)
    return context
}

func fillGradient(_ context: CGContext, in rect: CGRect) {
    let gradient = CGGradient(
        colorsSpace: CGColorSpace(name: CGColorSpace.sRGB),
        colors: [gradientStart, gradientEnd] as CFArray,
        locations: [0, 1]
    )!
    context.saveGState()
    context.clip(to: rect)
    context.drawLinearGradient(
        gradient,
        start: CGPoint(x: rect.minX, y: rect.minY),
        end: CGPoint(x: rect.maxX, y: rect.maxY),
        options: [.drawsBeforeStartLocation, .drawsAfterEndLocation]
    )
    context.restoreGState()
}

/// Strokes `points`, given in a `source` canvas, stretched to fill `target`. `width` is in output pixels.
func strokeLine(
    _ context: CGContext,
    _ points: [CGPoint],
    from source: CGRect,
    to target: CGRect,
    width: CGFloat,
    color: CGColor
) {
    let scaleX = target.width / source.width
    let scaleY = target.height / source.height
    context.saveGState()
    context.setStrokeColor(color)
    context.setLineWidth(width)
    context.setLineCap(.round)
    context.setLineJoin(.round)
    context.addLines(
        between: points.map {
            CGPoint(x: target.minX + ($0.x - source.minX) * scaleX, y: target.minY + ($0.y - source.minY) * scaleY)
        }
    )
    context.strokePath()
    context.restoreGState()
}

/// The launcher icon drawn full-bleed in `rect`.
func drawIcon(_ context: CGContext, in rect: CGRect) {
    fillGradient(context, in: rect)
    let width = pulseWidth * rect.width / iconCanvas.width
    strokeLine(context, pulse, from: iconCanvas, to: rect, width: width, color: rgb(0xFFFFFF))
}

func drawText(_ context: CGContext, _ text: String, at origin: CGPoint, font: NSFont, color: NSColor) {
    let attributes: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: color]
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(cgContext: context, flipped: true)
    NSAttributedString(string: text, attributes: attributes).draw(at: origin)
    NSGraphicsContext.restoreGraphicsState()
}

/// Draws `text` inside `rect`, top aligned, on one line.
func drawText(
    _ context: CGContext,
    _ text: String,
    in rect: CGRect,
    size: CGFloat,
    weight: NSFont.Weight = .regular,
    color: NSColor,
    alignment: NSTextAlignment = .left
) {
    let paragraph = NSMutableParagraphStyle()
    paragraph.alignment = alignment
    paragraph.lineBreakMode = .byTruncatingTail
    let attributes: [NSAttributedString.Key: Any] = [
        .font: NSFont.systemFont(ofSize: size, weight: weight),
        .foregroundColor: color,
        .paragraphStyle: paragraph,
    ]
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(cgContext: context, flipped: true)
    NSAttributedString(string: text, attributes: attributes).draw(in: rect)
    NSGraphicsContext.restoreGraphicsState()
}

/// Draws an SF Symbol, aspect-fit and centered in `rect`.
func drawSymbol(_ context: CGContext, _ name: String, in rect: CGRect, color: NSColor) {
    guard
        let image = NSImage(systemSymbolName: name, accessibilityDescription: nil)?
            .withSymbolConfiguration(
                NSImage.SymbolConfiguration(pointSize: rect.height, weight: .semibold)
                    .applying(NSImage.SymbolConfiguration(paletteColors: [color]))
            )
    else {
        fatalError("Unknown SF Symbol \(name)")
    }
    let scale = min(rect.width / image.size.width, rect.height / image.size.height)
    let size = CGSize(width: image.size.width * scale, height: image.size.height * scale)
    let target = CGRect(x: rect.midX - size.width / 2, y: rect.midY - size.height / 2, width: size.width, height: size.height)
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(cgContext: context, flipped: true)
    image.draw(in: target, from: .zero, operation: .sourceOver, fraction: 1, respectFlipped: true, hints: nil)
    NSGraphicsContext.restoreGraphicsState()
}

func fillRounded(_ context: CGContext, _ rect: CGRect, radius: CGFloat, color: CGColor) {
    context.addPath(CGPath(roundedRect: rect, cornerWidth: radius, cornerHeight: radius, transform: nil))
    context.setFillColor(color)
    context.fillPath()
}

func writePNG(_ context: CGContext, to url: URL) throws {
    guard let image = context.makeImage(),
        let png = NSBitmapImageRep(cgImage: image).representation(using: .png, properties: [:])
    else {
        fatalError("Could not encode \(url.lastPathComponent)")
    }
    try png.write(to: url)
    print("Wrote \(url.path) (\(image.width) × \(image.height))")
}

// MARK: - Graphics

/// Play applies its own rounded mask and shadow, so the icon is square and full-bleed.
func makeIcon() -> CGContext {
    let context = makeContext(width: 512, height: 512)
    drawIcon(context, in: CGRect(x: 0, y: 0, width: 512, height: 512))
    return context
}

/// Play may crop the edges or overlay a play button in the middle, so the content sits in the left two thirds
/// with wide margins.
func makeFeatureGraphic() -> CGContext {
    let width: CGFloat = 1024
    let height: CGFloat = 500
    let context = makeContext(width: Int(width), height: Int(height))
    fillGradient(context, in: CGRect(x: 0, y: 0, width: width, height: height))

    // A large, faint pulse running across the whole graphic.
    strokeLine(
        context,
        pulse,
        from: CGRect(x: 30, y: 35, width: 48, height: 34),
        to: CGRect(x: -40, y: 110, width: width + 80, height: 280),
        width: 14,
        color: rgb(0xFFFFFF, alpha: 0.10)
    )

    // The icon as a rounded tile with a soft shadow.
    let tile = CGRect(x: 96, y: 170, width: 160, height: 160)
    let tilePath = CGPath(roundedRect: tile, cornerWidth: 38, cornerHeight: 38, transform: nil)
    context.saveGState()
    context.setShadow(offset: CGSize(width: 0, height: 10), blur: 30, color: rgb(0x1B1464, alpha: 0.35))
    context.addPath(tilePath)
    context.setFillColor(gradientStart)
    context.fillPath()
    context.restoreGState()
    context.saveGState()
    context.addPath(tilePath)
    context.clip()
    drawIcon(context, in: tile)
    context.restoreGState()
    context.addPath(tilePath)
    context.setStrokeColor(rgb(0xFFFFFF, alpha: 0.35))
    context.setLineWidth(2)
    context.strokePath()

    // Name and tagline.
    drawText(
        context,
        "CoinPulse",
        at: CGPoint(x: 296, y: 172),
        font: .systemFont(ofSize: 84, weight: .bold),
        color: .white
    )
    drawText(
        context,
        "Live crypto prices, widgets and alerts",
        at: CGPoint(x: 300, y: 278),
        font: .systemFont(ofSize: 34, weight: .medium),
        color: NSColor.white.withAlphaComponent(0.88)
    )
    return context
}

// MARK: - Phone screenshots

/// The app's colors, from ui/theme/Theme.kt.
enum AppColor {
    static let background: UInt32 = 0x0E0E13
    static let surface: UInt32 = 0x17171E
    static let card: UInt32 = 0x1F1F27
    static let text: UInt32 = 0xF2F2F5
    static let muted: UInt32 = 0x8E8E99
    static let up: UInt32 = 0x29C778
    static let down: UInt32 = 0xF2545E
    static let accent: UInt32 = 0x7B61FF
    static let widgetBackground: UInt32 = 0x15151C
}

func ns(_ hex: UInt32, alpha: CGFloat = 1) -> NSColor {
    NSColor(cgColor: rgb(hex, alpha: alpha))!
}

/// A sample coin. Prices are illustrative, not live data.
struct SampleCoin {
    let symbol: String
    let name: String
    let price: String
    let change: Double
    let logoColor: UInt32
    let seed: UInt64

    var isUp: Bool { change >= 0 }
    var changeText: String { String(format: "%@%.2f%%", isUp ? "+" : "−", abs(change)) }
    var changeColor: UInt32 { isUp ? AppColor.up : AppColor.down }
}

let sampleCoins = [
    SampleCoin(symbol: "BTC", name: "Bitcoin", price: "$97,412.50", change: 2.41, logoColor: 0xF7931A, seed: 11),
    SampleCoin(symbol: "ETH", name: "Ethereum", price: "$3,642.18", change: 1.87, logoColor: 0x627EEA, seed: 23),
    SampleCoin(symbol: "SOL", name: "Solana", price: "$214.36", change: 5.12, logoColor: 0x9945FF, seed: 37),
    SampleCoin(symbol: "BNB", name: "BNB", price: "$702.40", change: -0.63, logoColor: 0xF3BA2F, seed: 41),
    SampleCoin(symbol: "XRP", name: "XRP", price: "$2.3841", change: 3.25, logoColor: 0x5A6270, seed: 53),
    SampleCoin(symbol: "DOGE", name: "Dogecoin", price: "$0.38214", change: -1.94, logoColor: 0xC2A633, seed: 67),
    SampleCoin(symbol: "ADA", name: "Cardano", price: "$1.0423", change: 0.88, logoColor: 0x2A5BD7, seed: 79),
]

func coin(_ symbol: String) -> SampleCoin {
    sampleCoins.first { $0.symbol == symbol }!
}

/// A repeatable random walk that ends up or down, for sparklines.
func sparklineValues(seed: UInt64, rising: Bool, count: Int = 40) -> [CGFloat] {
    var state = seed
    var value: CGFloat = 0
    return (0..<count).map { _ in
        state = state &* 6_364_136_223_846_793_005 &+ 1_442_695_040_888_963_407
        value += CGFloat((state >> 33) % 1000) / 1000 - 0.5 + (rising ? 0.12 : -0.12)
        return value
    }
}

func drawSparkline(_ context: CGContext, for coin: SampleCoin, in rect: CGRect, lineWidth: CGFloat = 4) {
    let values = sparklineValues(seed: coin.seed, rising: coin.isUp)
    let low = values.min()!
    let range = max(values.max()! - low, 0.001)
    let points = values.enumerated().map { index, value in
        CGPoint(
            x: rect.minX + rect.width * CGFloat(index) / CGFloat(values.count - 1),
            y: rect.maxY - rect.height * (value - low) / range
        )
    }
    context.saveGState()
    context.addLines(between: points + [CGPoint(x: rect.maxX, y: rect.maxY), CGPoint(x: rect.minX, y: rect.maxY)])
    context.setFillColor(rgb(coin.changeColor, alpha: 0.12))
    context.fillPath()
    context.addLines(between: points)
    context.setStrokeColor(rgb(coin.changeColor))
    context.setLineWidth(lineWidth)
    context.setLineCap(.round)
    context.setLineJoin(.round)
    context.strokePath()
    context.restoreGState()
}

/// A round coin logo stand-in: the coin's color with its first letter.
func drawLogo(_ context: CGContext, for coin: SampleCoin, in rect: CGRect) {
    context.setFillColor(rgb(coin.logoColor))
    context.fillEllipse(in: rect)
    drawText(
        context,
        String(coin.symbol.prefix(1)),
        in: CGRect(x: rect.minX, y: rect.midY - rect.height * 0.3, width: rect.width, height: rect.height * 0.6),
        size: rect.height * 0.42,
        weight: .bold,
        color: .white,
        alignment: .center
    )
}

/// The app icon as a small rounded tile, as Android shows it in notifications and widgets.
func drawIconTile(_ context: CGContext, in rect: CGRect) {
    context.saveGState()
    context.addPath(CGPath(roundedRect: rect, cornerWidth: rect.width * 0.28, cornerHeight: rect.width * 0.28, transform: nil))
    context.clip()
    drawIcon(context, in: rect)
    context.restoreGState()
}

func drawChangePill(_ context: CGContext, for coin: SampleCoin, rightEdge: CGFloat, top: CGFloat) {
    let pill = CGRect(x: rightEdge - 136, y: top, width: 136, height: 46)
    fillRounded(context, pill, radius: 23, color: rgb(coin.changeColor, alpha: 0.16))
    drawText(
        context,
        coin.changeText,
        in: pill.insetBy(dx: 0, dy: 7),
        size: 26,
        weight: .semibold,
        color: ns(coin.changeColor),
        alignment: .center
    )
}

func drawSwitch(_ context: CGContext, at origin: CGPoint) {
    let track = CGRect(x: origin.x, y: origin.y, width: 92, height: 54)
    fillRounded(context, track, radius: 27, color: rgb(AppColor.accent))
    context.setFillColor(rgb(0xFFFFFF))
    context.fillEllipse(in: CGRect(x: track.maxX - 48, y: track.minY + 6, width: 42, height: 42))
}

func drawStatusBar(_ context: CGContext, width: CGFloat, statusPrice: String? = nil) {
    drawText(context, "9:41", in: CGRect(x: 40, y: 22, width: 120, height: 40), size: 30, weight: .semibold, color: ns(AppColor.text))
    if let statusPrice {
        drawText(context, statusPrice, in: CGRect(x: 130, y: 24, width: 120, height: 40), size: 26, weight: .bold, color: ns(AppColor.text))
    }
    drawSymbol(context, "wifi", in: CGRect(x: width - 140, y: 26, width: 36, height: 28), color: ns(AppColor.text))
    drawSymbol(context, "battery.75percent", in: CGRect(x: width - 92, y: 26, width: 54, height: 28), color: ns(AppColor.text))
}

func drawTitle(_ context: CGContext, _ title: String, top: CGFloat) {
    drawText(context, title, in: CGRect(x: 40, y: top, width: 700, height: 80), size: 58, weight: .bold, color: ns(AppColor.text))
}

enum Tab: CaseIterable {
    case watchlist, alerts, settings

    var title: String {
        switch self {
        case .watchlist: "Watchlist"
        case .alerts: "Alerts"
        case .settings: "Settings"
        }
    }

    var symbol: String {
        switch self {
        case .watchlist: "list.bullet"
        case .alerts: "bell.fill"
        case .settings: "gearshape.fill"
        }
    }
}

func drawNavigationBar(_ context: CGContext, width: CGFloat, bottom: CGFloat, selected: Tab) {
    let top = bottom - 160
    context.setFillColor(rgb(AppColor.surface))
    context.fill(CGRect(x: 0, y: top, width: width, height: 200))
    for (index, tab) in Tab.allCases.enumerated() {
        let center = width * (CGFloat(index) * 2 + 1) / 6
        let isSelected = tab == selected
        if isSelected {
            fillRounded(
                context,
                CGRect(x: center - 64, y: top + 18, width: 128, height: 64),
                radius: 32,
                color: rgb(AppColor.accent, alpha: 0.25)
            )
        }
        let color = ns(isSelected ? AppColor.text : AppColor.muted)
        drawSymbol(context, tab.symbol, in: CGRect(x: center - 20, y: top + 30, width: 40, height: 40), color: color)
        drawText(
            context,
            tab.title,
            in: CGRect(x: center - 120, y: top + 92, width: 240, height: 36),
            size: 26,
            weight: isSelected ? .semibold : .medium,
            color: color,
            alignment: .center
        )
    }
}

func fillWallpaper(_ context: CGContext, width: CGFloat, height: CGFloat) {
    let gradient = CGGradient(
        colorsSpace: CGColorSpace(name: CGColorSpace.sRGB),
        colors: [rgb(0x2B1E6E), rgb(0x120F2E)] as CFArray,
        locations: [0, 1]
    )!
    context.drawLinearGradient(
        gradient,
        start: .zero,
        end: CGPoint(x: width * 0.4, y: height),
        options: [.drawsBeforeStartLocation, .drawsAfterEndLocation]
    )
    let glow = CGGradient(
        colorsSpace: CGColorSpace(name: CGColorSpace.sRGB),
        colors: [rgb(0x9E55FA, alpha: 0.45), rgb(0x9E55FA, alpha: 0)] as CFArray,
        locations: [0, 1]
    )!
    context.drawRadialGradient(
        glow,
        startCenter: CGPoint(x: width * 0.85, y: height * 0.3),
        startRadius: 0,
        endCenter: CGPoint(x: width * 0.85, y: height * 0.3),
        endRadius: width * 0.8,
        options: []
    )
}

/// One notification card, like Android shows in the shade and on the lock screen.
func drawNotification(
    _ context: CGContext,
    in rect: CGRect,
    time: String,
    title: String,
    body: String,
    fill: CGColor = rgb(0x2A2A35)
) {
    fillRounded(context, rect, radius: 36, color: fill)
    drawIconTile(context, in: CGRect(x: rect.minX + 32, y: rect.minY + 28, width: 44, height: 44))
    drawText(
        context,
        "CoinPulse · \(time)",
        in: CGRect(x: rect.minX + 92, y: rect.minY + 34, width: rect.width - 120, height: 36),
        size: 26,
        weight: .medium,
        color: ns(AppColor.muted)
    )
    drawText(
        context,
        title,
        in: CGRect(x: rect.minX + 32, y: rect.minY + 88, width: rect.width - 64, height: 44),
        size: 32,
        weight: .semibold,
        color: ns(AppColor.text)
    )
    drawText(
        context,
        body,
        in: CGRect(x: rect.minX + 32, y: rect.minY + 134, width: rect.width - 64, height: 40),
        size: 28,
        color: ns(AppColor.muted)
    )
}

// MARK: Screens (drawn in the phone screen's own coordinates)

func drawWatchlistScreen(_ context: CGContext, size: CGSize) {
    context.setFillColor(rgb(AppColor.background))
    context.fill(CGRect(origin: .zero, size: size))
    drawStatusBar(context, width: size.width)
    drawTitle(context, "Watchlist", top: 90)

    let search = CGRect(x: 36, y: 196, width: size.width - 72, height: 96)
    fillRounded(context, search, radius: 48, color: rgb(AppColor.card))
    drawSymbol(context, "magnifyingglass", in: CGRect(x: 70, y: 226, width: 36, height: 36), color: ns(AppColor.muted))
    drawText(
        context,
        "Search tokens (e.g. sol or solana)",
        in: CGRect(x: 126, y: 225, width: 640, height: 40),
        size: 30,
        color: ns(AppColor.muted)
    )

    let right = size.width - 36
    for (index, coin) in sampleCoins.enumerated() {
        let top = 324 + CGFloat(index) * 146
        drawLogo(context, for: coin, in: CGRect(x: 36, y: top + 31, width: 84, height: 84))
        drawText(
            context,
            coin.symbol,
            in: CGRect(x: 140, y: top + 28, width: 240, height: 48),
            size: 36,
            weight: .semibold,
            color: ns(AppColor.text)
        )
        drawText(context, coin.name, in: CGRect(x: 140, y: top + 78, width: 240, height: 40), size: 28, color: ns(AppColor.muted))
        drawSparkline(context, for: coin, in: CGRect(x: 380, y: top + 44, width: 150, height: 60))
        drawText(
            context,
            coin.price,
            in: CGRect(x: 540, y: top + 24, width: right - 540, height: 48),
            size: 34,
            weight: .semibold,
            color: ns(AppColor.text),
            alignment: .right
        )
        drawChangePill(context, for: coin, rightEdge: right, top: top + 78)
        if index < sampleCoins.count - 1 {
            context.setFillColor(rgb(0xFFFFFF, alpha: 0.08))
            context.fill(CGRect(x: 140, y: top + 145, width: right - 140, height: 1.5))
        }
    }
    drawNavigationBar(context, width: size.width, bottom: size.height, selected: .watchlist)
}

func drawWidgetsScreen(_ context: CGContext, size: CGSize) {
    fillWallpaper(context, width: size.width, height: size.height)
    drawStatusBar(context, width: size.width)

    // Watchlist widget.
    let list = CGRect(x: 36, y: 110, width: size.width - 72, height: 560)
    fillRounded(context, list, radius: 44, color: rgb(AppColor.widgetBackground, alpha: 0.94))
    drawIconTile(context, in: CGRect(x: 72, y: 146, width: 56, height: 56))
    drawText(context, "CoinPulse", in: CGRect(x: 146, y: 152, width: 300, height: 44), size: 32, weight: .bold, color: ns(AppColor.text))
    drawSymbol(context, "arrow.clockwise", in: CGRect(x: list.maxX - 76, y: 156, width: 36, height: 36), color: ns(AppColor.muted))
    for (index, coin) in sampleCoins.prefix(5).enumerated() {
        let top = 236 + CGFloat(index) * 84
        drawLogo(context, for: coin, in: CGRect(x: 72, y: top + 16, width: 52, height: 52))
        drawText(context, coin.symbol, in: CGRect(x: 144, y: top + 18, width: 200, height: 44), size: 32, weight: .semibold, color: ns(AppColor.text))
        drawText(
            context,
            coin.price,
            in: CGRect(x: 320, y: top + 18, width: 300, height: 44),
            size: 32,
            weight: .semibold,
            color: ns(AppColor.text),
            alignment: .right
        )
        drawText(
            context,
            coin.changeText,
            in: CGRect(x: 620, y: top + 20, width: list.maxX - 36 - 620, height: 40),
            size: 28,
            weight: .semibold,
            color: ns(coin.changeColor),
            alignment: .right
        )
    }

    // Coin widget.
    let sol = coin("SOL")
    let single = CGRect(x: 36, y: 710, width: 380, height: 380)
    fillRounded(context, single, radius: 44, color: rgb(AppColor.widgetBackground, alpha: 0.94))
    drawLogo(context, for: sol, in: CGRect(x: 72, y: 746, width: 56, height: 56))
    drawText(context, sol.symbol, in: CGRect(x: 144, y: 744, width: 200, height: 40), size: 32, weight: .bold, color: ns(AppColor.text))
    drawText(context, sol.name, in: CGRect(x: 144, y: 782, width: 200, height: 34), size: 24, color: ns(AppColor.muted))
    drawText(context, sol.price, in: CGRect(x: 72, y: 846, width: 320, height: 84), size: 66, weight: .bold, color: ns(AppColor.text))
    drawText(context, sol.changeText, in: CGRect(x: 72, y: 934, width: 300, height: 44), size: 32, weight: .semibold, color: ns(sol.changeColor))
    drawSparkline(context, for: sol, in: CGRect(x: 72, y: 996, width: 308, height: 62))

    // Ordinary app icons next to it, and a dock with a search bar.
    let apps: [(String, UInt32)] = [("phone.fill", 0x34A853), ("message.fill", 0x4285F4), ("camera.fill", 0x5F6368), ("envelope.fill", 0xEA4335)]
    for (index, app) in apps.enumerated() {
        let center = CGPoint(x: 540 + CGFloat(index % 2) * 190, y: 805 + CGFloat(index / 2) * 190)
        context.setFillColor(rgb(app.1))
        context.fillEllipse(in: CGRect(x: center.x - 60, y: center.y - 60, width: 120, height: 120))
        drawSymbol(context, app.0, in: CGRect(x: center.x - 28, y: center.y - 28, width: 56, height: 56), color: .white)
    }
    let search = CGRect(x: 36, y: size.height - 150, width: size.width - 72, height: 104)
    fillRounded(context, search, radius: 52, color: rgb(0xFFFFFF, alpha: 0.14))
    drawSymbol(context, "magnifyingglass", in: CGRect(x: 80, y: search.minY + 32, width: 40, height: 40), color: .white)
}

func drawAlertsScreen(_ context: CGContext, size: CGSize) {
    context.setFillColor(rgb(AppColor.background))
    context.fill(CGRect(origin: .zero, size: size))
    drawStatusBar(context, width: size.width)
    drawTitle(context, "Alerts", top: 300)

    let live = CGRect(x: 36, y: 400, width: size.width - 72, height: 170)
    fillRounded(context, live, radius: 32, color: rgb(AppColor.card))
    drawText(context, "Live alerts", in: CGRect(x: 72, y: 432, width: 500, height: 46), size: 34, weight: .semibold, color: ns(AppColor.text))
    drawText(context, "Checks every 20 seconds", in: CGRect(x: 72, y: 484, width: 560, height: 40), size: 28, color: ns(AppColor.muted))
    drawSwitch(context, at: CGPoint(x: live.maxX - 128, y: 458))

    let alerts: [(SampleCoin, String, String)] = [
        (coin("BTC"), "Above $100,000", "Every time · rising chime"),
        (coin("ETH"), "Below $3,400", "Once · falling chime"),
        (coin("SOL"), "Moves ±5% in 1 h", "Every time · racing heartbeat"),
        (coin("BNB"), "Above $750", "Once · rising chime"),
    ]
    for (index, alert) in alerts.enumerated() {
        let card = CGRect(x: 36, y: 600 + CGFloat(index) * 170, width: size.width - 72, height: 150)
        fillRounded(context, card, radius: 32, color: rgb(AppColor.card))
        drawLogo(context, for: alert.0, in: CGRect(x: 68, y: card.minY + 39, width: 72, height: 72))
        drawText(
            context,
            "\(alert.0.symbol)  \(alert.1)",
            in: CGRect(x: 164, y: card.minY + 32, width: 480, height: 46),
            size: 34,
            weight: .semibold,
            color: ns(AppColor.text)
        )
        drawText(context, alert.2, in: CGRect(x: 164, y: card.minY + 82, width: 480, height: 40), size: 27, color: ns(AppColor.muted))
        drawSwitch(context, at: CGPoint(x: card.maxX - 128, y: card.minY + 48))
    }
    drawNavigationBar(context, width: size.width, bottom: size.height, selected: .alerts)

    // A big-move alert arriving as a heads-up notification.
    context.saveGState()
    context.setShadow(offset: CGSize(width: 0, height: 12), blur: 40, color: rgb(0x000000, alpha: 0.6))
    drawNotification(
        context,
        in: CGRect(x: 24, y: 80, width: size.width - 48, height: 196),
        time: "now",
        title: "SOL moved +5.2% in 1 hour",
        body: "Now $214.36 · Big move alert"
    )
    context.restoreGState()
}

func drawLockScreen(_ context: CGContext, size: CGSize) {
    fillWallpaper(context, width: size.width, height: size.height)
    drawStatusBar(context, width: size.width, statusPrice: "97.4K")
    drawText(context, "9:41", in: CGRect(x: 0, y: 150, width: size.width, height: 250), size: 200, weight: .medium, color: .white, alignment: .center)
    drawText(
        context,
        "Thursday, December 3",
        in: CGRect(x: 0, y: 400, width: size.width, height: 50),
        size: 36,
        weight: .medium,
        color: NSColor.white.withAlphaComponent(0.85),
        alignment: .center
    )

    // The price notification.
    let card = CGRect(x: 24, y: 540, width: size.width - 48, height: 380)
    fillRounded(context, card, radius: 36, color: rgb(AppColor.card, alpha: 0.9))
    drawIconTile(context, in: CGRect(x: 56, y: 568, width: 44, height: 44))
    drawText(context, "CoinPulse · Prices", in: CGRect(x: 116, y: 574, width: 500, height: 36), size: 26, weight: .medium, color: ns(AppColor.muted))
    for (index, coin) in sampleCoins.prefix(3).enumerated() {
        let top = 640 + CGFloat(index) * 86
        drawLogo(context, for: coin, in: CGRect(x: 56, y: top + 10, width: 56, height: 56))
        drawText(context, coin.symbol, in: CGRect(x: 132, y: top + 14, width: 200, height: 46), size: 34, weight: .semibold, color: ns(AppColor.text))
        drawText(
            context,
            coin.price,
            in: CGRect(x: 300, y: top + 14, width: 330, height: 46),
            size: 34,
            weight: .semibold,
            color: ns(AppColor.text),
            alignment: .right
        )
        drawText(
            context,
            coin.changeText,
            in: CGRect(x: 640, y: top + 18, width: card.maxX - 32 - 640, height: 40),
            size: 28,
            weight: .semibold,
            color: ns(coin.changeColor),
            alignment: .right
        )
    }

    drawNotification(
        context,
        in: CGRect(x: 24, y: 940, width: size.width - 48, height: 196),
        time: "2m ago",
        title: "BTC is above $97,000",
        body: "Price up alert",
        fill: rgb(AppColor.card, alpha: 0.9)
    )
    drawSymbol(context, "lock.fill", in: CGRect(x: size.width / 2 - 22, y: size.height - 120, width: 44, height: 44), color: .white)
}

/// A store screenshot: a caption on the brand gradient above a phone showing one screen.
func makeScreenshot(title: String, subtitle: String, screen: (CGContext, CGSize) -> Void) -> CGContext {
    let width: CGFloat = 1080
    let height: CGFloat = 1920
    let context = makeContext(width: Int(width), height: Int(height))
    fillGradient(context, in: CGRect(x: 0, y: 0, width: width, height: height))
    drawText(context, title, in: CGRect(x: 40, y: 110, width: width - 80, height: 110), size: 80, weight: .bold, color: .white, alignment: .center)
    drawText(
        context,
        subtitle,
        in: CGRect(x: 40, y: 226, width: width - 80, height: 60),
        size: 40,
        weight: .medium,
        color: NSColor.white.withAlphaComponent(0.88),
        alignment: .center
    )

    // The phone runs off the bottom edge, as in most store screenshots.
    let phone = CGRect(x: 96, y: 370, width: width - 192, height: 1700)
    context.saveGState()
    context.setShadow(offset: CGSize(width: 0, height: 24), blur: 60, color: rgb(0x1B1464, alpha: 0.5))
    fillRounded(context, phone, radius: 84, color: rgb(0x050507))
    context.restoreGState()
    let display = phone.insetBy(dx: 16, dy: 16)
    context.saveGState()
    context.addPath(CGPath(roundedRect: display, cornerWidth: 70, cornerHeight: 70, transform: nil))
    context.clip()
    context.translateBy(x: display.minX, y: display.minY)
    screen(context, CGSize(width: display.width, height: height - display.minY))
    context.restoreGState()
    return context
}

let screenshots: [(String, String, (CGContext, CGSize) -> Void)] = [
    ("Live crypto prices", "Your watchlist, updated live", drawWatchlistScreen),
    ("On your home screen", "Resizable watchlist and coin widgets", drawWidgetsScreen),
    ("Alerts you can feel", "Each alert has its own sound and vibration", drawAlertsScreen),
    ("On your lock screen", "Plus your top price in the status bar", drawLockScreen),
]

let folder = URL(filePath: CommandLine.arguments.dropFirst().first ?? "play", directoryHint: .isDirectory)
try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
try writePNG(makeIcon(), to: folder.appending(path: "icon-512.png"))
try writePNG(makeFeatureGraphic(), to: folder.appending(path: "feature-graphic.png"))

for (index, screenshot) in screenshots.enumerated() {
    let image = makeScreenshot(title: screenshot.0, subtitle: screenshot.1, screen: screenshot.2)
    try writePNG(image, to: folder.appending(path: "screenshot-\(index + 1).png"))
}
