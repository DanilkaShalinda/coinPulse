// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "CoinPulse",
    platforms: [.macOS(.v14)],
    targets: [
        .executableTarget(
            name: "CoinPulse",
            path: "Sources/CoinPulse"
        )
    ]
)
