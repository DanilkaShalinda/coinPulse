import Foundation
import SwiftUI

/// Which Binance market a token is priced from. Spot is preferred; tokens only listed as
/// USDⓈ-M perpetual futures (e.g. new launches like IRYS) use the futures price.
enum Venue: String, Codable, Hashable {
    case spot, futures
}

/// A token the user is watching, keyed by its symbol (e.g. "BTC").
/// Prices come from Binance (`onBinance`); `cmcId` is only filled in when a CoinMarketCap key is set.
struct Token: Identifiable, Hashable, Codable {
    var symbol: String
    var name: String
    var cmcId: Int?
    var slug: String?
    var onBinance: Bool
    var venue: Venue
    var pinned: Bool

    var id: String { symbol }

    init(symbol: String, name: String, cmcId: Int? = nil, slug: String? = nil, onBinance: Bool = true,
         venue: Venue = .spot, pinned: Bool = false) {
        self.symbol = symbol
        self.name = name
        self.cmcId = cmcId
        self.slug = slug
        self.onBinance = onBinance
        self.venue = venue
        self.pinned = pinned
    }

    private enum CodingKeys: String, CodingKey {
        case symbol, name, cmcId, slug, onBinance, venue, pinned
        case legacyId = "id" // v1 stored the CMC id as "id"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        symbol = try c.decode(String.self, forKey: .symbol)
        name = try c.decode(String.self, forKey: .name)
        cmcId = try c.decodeIfPresent(Int.self, forKey: .cmcId) ?? c.decodeIfPresent(Int.self, forKey: .legacyId)
        slug = try c.decodeIfPresent(String.self, forKey: .slug)
        onBinance = try c.decodeIfPresent(Bool.self, forKey: .onBinance) ?? true
        venue = try c.decodeIfPresent(Venue.self, forKey: .venue) ?? .spot
        pinned = try c.decodeIfPresent(Bool.self, forKey: .pinned) ?? false
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(symbol, forKey: .symbol)
        try c.encode(name, forKey: .name)
        try c.encodeIfPresent(cmcId, forKey: .cmcId)
        try c.encodeIfPresent(slug, forKey: .slug)
        try c.encode(onBinance, forKey: .onBinance)
        try c.encode(venue, forKey: .venue)
        try c.encode(pinned, forKey: .pinned)
    }
}

/// Snapshot from CoinMarketCap.
struct Quote: Equatable {
    var price: Double
    var change1h: Double?
    var change24h: Double?
    var change7d: Double?
    var marketCap: Double?
    var volume24h: Double?
    var rank: Int?
    var circulatingSupply: Double?
    var maxSupply: Double?
    var lastUpdated: Date
}

/// Binance market data for a SYMBOL/USDT pair — from the live stream or a REST snapshot.
struct MarketTick: Equatable {
    var price: Double
    var open24h: Double
    var high24h: Double
    var low24h: Double
    var quoteVolume: Double?
    var receivedAt: Date
    var isStream: Bool

    var change24h: Double { open24h > 0 ? (price - open24h) / open24h * 100 : 0 }
}

enum Palette {
    static let up = Color(red: 0.16, green: 0.78, blue: 0.47)
    static let down = Color(red: 0.95, green: 0.33, blue: 0.37)
    static let neutral = Color.secondary

    static func trend(_ value: Double?) -> Color {
        guard let value else { return neutral }
        if value > 0 { return up }
        if value < 0 { return down }
        return neutral
    }
}

enum Fmt {
    private static func currencyFormatter(_ code: String) -> NumberFormatter {
        let f = NumberFormatter()
        f.numberStyle = .currency
        f.currencyCode = code
        f.locale = Locale(identifier: "en_US")
        return f
    }

    static func price(_ v: Double?, currency: String, compact: Bool = false) -> String {
        guard let v else { return "—" }
        let f = currencyFormatter(currency)
        let a = abs(v)
        if a >= 10_000 && compact {
            f.maximumFractionDigits = 0
        } else if a >= 1 {
            f.minimumFractionDigits = 2
            f.maximumFractionDigits = 2
        } else if a == 0 {
            f.maximumFractionDigits = 2
        } else {
            f.usesSignificantDigits = true
            f.minimumSignificantDigits = 2
            f.maximumSignificantDigits = 4
        }
        return f.string(from: v as NSNumber) ?? String(v)
    }

    static func large(_ v: Double?, currency: String) -> String {
        guard let v else { return "—" }
        let units: [(Double, String)] = [(1e12, "T"), (1e9, "B"), (1e6, "M"), (1e3, "K")]
        let f = currencyFormatter(currency)
        f.maximumFractionDigits = 2
        for (size, suffix) in units where abs(v) >= size {
            return (f.string(from: (v / size) as NSNumber) ?? "") + suffix
        }
        return f.string(from: v as NSNumber) ?? String(v)
    }

    static func supply(_ v: Double?, symbol: String) -> String {
        guard let v else { return "—" }
        let units: [(Double, String)] = [(1e12, "T"), (1e9, "B"), (1e6, "M"), (1e3, "K")]
        for (size, suffix) in units where abs(v) >= size {
            return String(format: "%.2f%@ %@", v / size, suffix, symbol)
        }
        return String(format: "%.0f %@", v, symbol)
    }

    static func percent(_ v: Double?) -> String {
        guard let v else { return "—" }
        return String(format: "%@%.2f%%", v >= 0 ? "+" : "", v)
    }

    static func ago(_ date: Date?, now: Date = Date()) -> String {
        guard let date else { return "never" }
        let s = Int(now.timeIntervalSince(date))
        if s < 5 { return "just now" }
        if s < 60 { return "\(s)s ago" }
        if s < 3600 { return "\(s / 60)m ago" }
        return "\(s / 3600)h ago"
    }
}
