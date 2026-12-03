// Draws the Google Play store graphics from the same colors and pulse line as the adaptive launcher icon
// (res/drawable/ic_launcher_background.xml and ic_launcher_foreground.xml):
//
//   icon-512.png              512 × 512 store icon
//   feature-graphic.png       1024 × 500 feature graphic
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

let folder = URL(filePath: CommandLine.arguments.dropFirst().first ?? "play", directoryHint: .isDirectory)
try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
try writePNG(makeIcon(), to: folder.appending(path: "icon-512.png"))
try writePNG(makeFeatureGraphic(), to: folder.appending(path: "feature-graphic.png"))
