// Draws the 512 × 512 Google Play store icon from the same shapes as the adaptive launcher icon
// (res/drawable/ic_launcher_background.xml and ic_launcher_foreground.xml).
//
// Usage: swift tools/make_play_icon.swift play/icon-512.png

import AppKit

let outputPath = CommandLine.arguments.dropFirst().first ?? "play/icon-512.png"
let size = 512

// The launcher icon is a 108 × 108 canvas whose visible part is the middle 72 × 72.
// Play applies its own rounded mask, so the icon is drawn full-bleed from that visible part.
let viewport: CGFloat = 108
let visible: CGFloat = 72
let inset = (viewport - visible) / 2
let scale = CGFloat(size) / visible

func point(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
    // Vector drawables have y pointing down; Core Graphics has y pointing up.
    CGPoint(x: (x - inset) * scale, y: CGFloat(size) - (y - inset) * scale)
}

func color(_ hex: UInt32) -> CGColor {
    CGColor(
        srgbRed: CGFloat((hex >> 16) & 0xFF) / 255,
        green: CGFloat((hex >> 8) & 0xFF) / 255,
        blue: CGFloat(hex & 0xFF) / 255,
        alpha: 1
    )
}

guard
    let context = CGContext(
        data: nil,
        width: size,
        height: size,
        bitsPerComponent: 8,
        bytesPerRow: 0,
        space: CGColorSpace(name: CGColorSpace.sRGB)!,
        bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
    )
else {
    fatalError("Could not create the drawing context")
}

// Background: linear gradient from the top-left to the bottom-right corner of the 108 canvas.
let gradient = CGGradient(
    colorsSpace: CGColorSpace(name: CGColorSpace.sRGB),
    colors: [color(0x5C6BFF), color(0x9E55FA)] as CFArray,
    locations: [0, 1]
)!
context.drawLinearGradient(
    gradient,
    start: point(0, 0),
    end: point(viewport, viewport),
    options: [.drawsBeforeStartLocation, .drawsAfterEndLocation]
)

// Foreground: the white pulse line, M30,55 H43 L48,41 L56,69 L63,35 L68,55 H78.
let pulse: [(CGFloat, CGFloat)] = [(30, 55), (43, 55), (48, 41), (56, 69), (63, 35), (68, 55), (78, 55)]
context.setStrokeColor(color(0xFFFFFF))
context.setLineWidth(6 * scale)
context.setLineCap(.round)
context.setLineJoin(.round)
context.addLines(between: pulse.map { point($0.0, $0.1) })
context.strokePath()

guard let image = context.makeImage(),
    let png = NSBitmapImageRep(cgImage: image).representation(using: .png, properties: [:])
else {
    fatalError("Could not encode the PNG")
}

let url = URL(filePath: outputPath)
try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
try png.write(to: url)
print("Wrote \(url.path) (\(size) × \(size))")
