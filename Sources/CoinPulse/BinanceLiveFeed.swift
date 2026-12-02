import Foundation

// MARK: - REST (free, no key)
// Spot:    https://developers.binance.com/docs/binance-spot-api-docs/rest-api
// Futures: https://developers.binance.com/docs/derivatives/usds-margined-futures

enum BinanceError: LocalizedError {
    case invalidSymbol
    case http(Int)

    var errorDescription: String? {
        switch self {
        case .invalidSymbol: return "Symbol isn't listed on Binance."
        case .http(let code): return "Binance returned HTTP \(code)."
        }
    }
}

struct BinanceAsset: Decodable {
    let assetCode: String
    let assetName: String?
    let logoUrl: String?
}

struct CatalogEntry: Equatable {
    var volume: Double
    var venue: Venue
}

extension Venue {
    var restBase: String {
        switch self {
        case .spot: return "https://api.binance.com/api/v3"
        case .futures: return "https://fapi.binance.com/fapi/v1"
        }
    }

    var streamBase: String {
        switch self {
        case .spot: return "wss://stream.binance.com:9443/stream"
        case .futures: return "wss://fstream.binance.com/market/stream"
        }
    }
}

enum BinanceClient {
    private struct APIError: Decodable { let code: Int }

    private struct Ticker24h: Decodable {
        let symbol: String
        let openPrice: String
        let highPrice: String
        let lowPrice: String
        let lastPrice: String
        let quoteVolume: String

        var baseSymbol: String { String(symbol.dropLast(4)) }

        var tick: MarketTick? {
            guard let p = Double(lastPrice), let o = Double(openPrice),
                  let h = Double(highPrice), let l = Double(lowPrice) else { return nil }
            return MarketTick(price: p, open24h: o, high24h: h, low24h: l,
                              quoteVolume: Double(quoteVolume), receivedAt: Date(), isStream: false)
        }
    }

    private static func get(_ url: String) async throws -> Data {
        var req = URLRequest(url: URL(string: url)!, timeoutInterval: 20)
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, http.statusCode != 200 {
            if let e = try? JSONDecoder().decode(APIError.self, from: data), e.code == -1121 {
                throw BinanceError.invalidSymbol
            }
            throw BinanceError.http(http.statusCode)
        }
        return data
    }

    /// 24h ticker for one token, or nil when that market has no SYMBOL/USDT pair.
    static func ticker(_ symbol: String, venue: Venue) async throws -> MarketTick? {
        do {
            let data = try await get("\(venue.restBase)/ticker/24hr?symbol=\(symbol)USDT")
            return try JSONDecoder().decode(Ticker24h.self, from: data).tick
        } catch BinanceError.invalidSymbol {
            return nil
        }
    }

    /// Finds a token on spot first, then on USDⓈ-M perpetual futures.
    static func find(_ symbol: String) async throws -> (MarketTick, Venue)? {
        if let t = try await ticker(symbol, venue: .spot) { return (t, .spot) }
        if let t = try await ticker(symbol, venue: .futures) { return (t, .futures) }
        return nil
    }

    /// 24h tickers for many tokens. Symbols the market doesn't list come back in `invalid`.
    static func tickers(_ symbols: [String], venue: Venue) async throws -> (ticks: [String: MarketTick], invalid: [String]) {
        guard !symbols.isEmpty else { return ([:], []) }
        var out: [String: MarketTick] = [:]

        if venue == .futures {
            // The futures API has no multi-symbol filter; the full list is one request.
            let wanted = Set(symbols)
            let data = try await get("\(venue.restBase)/ticker/24hr")
            for t in try JSONDecoder().decode([Ticker24h].self, from: data)
            where t.symbol.hasSuffix("USDT") && wanted.contains(t.baseSymbol) {
                if let tick = t.tick { out[t.baseSymbol] = tick }
            }
            return (out, symbols.filter { out[$0] == nil })
        }

        let list = "[" + symbols.map { "\"\($0)USDT\"" }.joined(separator: ",") + "]"
        let query = list.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? ""
        do {
            let data = try await get("\(venue.restBase)/ticker/24hr?symbols=\(query)")
            for t in try JSONDecoder().decode([Ticker24h].self, from: data) {
                if let tick = t.tick { out[t.baseSymbol] = tick }
            }
            return (out, symbols.filter { out[$0] == nil })
        } catch BinanceError.invalidSymbol {
            // One bad symbol fails the whole spot batch — fall back to one request each.
            var invalid: [String] = []
            for s in symbols {
                if let t = try await ticker(s, venue: .spot) { out[s] = t } else { invalid.append(s) }
            }
            return (out, invalid)
        }
    }

    /// Every token tradable against USDT — spot, plus perpetual futures for tokens not on spot.
    static func catalog() async throws -> [String: CatalogEntry] {
        struct Row: Decodable { let symbol: String; let quoteVolume: String }

        @Sendable func load(_ venue: Venue, _ url: String) async -> [String: Double] {
            guard let data = try? await get(url),
                  let rows = try? JSONDecoder().decode([Row].self, from: data) else { return [:] }
            var out: [String: Double] = [:]
            for r in rows where r.symbol.hasSuffix("USDT") {
                let v = Double(r.quoteVolume) ?? 0
                if v > 0 { out[String(r.symbol.dropLast(4))] = v }
            }
            return out
        }

        async let spot = load(.spot, "\(Venue.spot.restBase)/ticker/24hr?type=MINI")
        async let futures = load(.futures, "\(Venue.futures.restBase)/ticker/24hr")
        let (s, f) = await (spot, futures)
        guard !s.isEmpty || !f.isEmpty else { throw BinanceError.http(0) }

        var out: [String: CatalogEntry] = [:]
        for (sym, v) in f { out[sym] = CatalogEntry(volume: v, venue: .futures) }
        for (sym, v) in s { out[sym] = CatalogEntry(volume: v, venue: .spot) }
        return out
    }

    /// Full names + logos, merged from two Binance website lists (exchange assets + Binance Alpha).
    /// Both are undocumented, so this is best-effort only — the app works without it.
    static func assets() async -> [String: BinanceAsset] {
        struct AssetList: Decodable { let data: [BinanceAsset]? }
        struct AlphaToken: Decodable { let symbol: String?; let name: String?; let iconUrl: String? }
        struct AlphaList: Decodable { let data: [AlphaToken]? }

        async let main = try? get("https://www.binance.com/bapi/asset/v2/public/asset/asset/get-all-asset")
        async let alpha = try? get("https://www.binance.com/bapi/defi/v1/public/wallet-direct/buw/wallet/cex/alpha/all/token/list")
        let (mainData, alphaData) = await (main, alpha)

        var out: [String: BinanceAsset] = [:]
        if let alphaData, let list = try? JSONDecoder().decode(AlphaList.self, from: alphaData).data {
            for t in list {
                guard let sym = t.symbol?.uppercased() else { continue }
                out[sym] = BinanceAsset(assetCode: sym, assetName: t.name, logoUrl: t.iconUrl)
            }
        }
        if let mainData, let list = try? JSONDecoder().decode(AssetList.self, from: mainData).data {
            for a in list {
                let sym = a.assetCode.uppercased()
                let fallback = out[sym]
                out[sym] = BinanceAsset(assetCode: sym,
                                        assetName: a.assetName ?? fallback?.assetName,
                                        logoUrl: a.logoUrl ?? fallback?.logoUrl)
            }
        }
        return out
    }
}

// MARK: - WebSocket stream (free, no key)

/// Tick-by-tick prices from a Binance public WebSocket (SYMBOL/USDT miniTicker, ~1 update/sec).
@MainActor
final class BinanceLiveFeed {
    var onTick: ((String, MarketTick) -> Void)?
    var onStatus: ((Bool) -> Void)?

    private let venue: Venue
    private var loop: Task<Void, Never>?
    private var socket: URLSessionWebSocketTask?
    private var currentSymbols: [String] = []

    init(venue: Venue) { self.venue = venue }

    func connect(symbols: [String]) {
        let wanted = Array(Set(symbols.map { $0.uppercased() })).sorted()
        if wanted == currentSymbols, loop != nil { return }
        disconnect()
        currentSymbols = wanted
        guard !wanted.isEmpty else { return }

        let streams = wanted.map { "\($0.lowercased())usdt@miniTicker" }.joined(separator: "/")
        guard let url = URL(string: "\(venue.streamBase)?streams=\(streams)") else { return }

        loop = Task { [weak self] in
            var attempt = 0
            while !Task.isCancelled {
                let ws = URLSession.shared.webSocketTask(with: url)
                self?.socket = ws
                ws.resume()
                do {
                    while !Task.isCancelled {
                        let message = try await ws.receive()
                        attempt = 0
                        guard let self else { return }
                        self.onStatus?(true)
                        self.handle(message)
                    }
                } catch {
                    self?.onStatus?(false)
                }
                ws.cancel(with: .goingAway, reason: nil)
                if Task.isCancelled { break }
                attempt += 1
                try? await Task.sleep(for: .seconds(min(30.0, pow(2.0, Double(attempt)))))
            }
        }
    }

    var isActive: Bool { loop != nil }

    func disconnect() {
        loop?.cancel()
        loop = nil
        socket?.cancel(with: .goingAway, reason: nil)
        socket = nil
        currentSymbols = []
        onStatus?(false)
    }

    private func handle(_ message: URLSessionWebSocketTask.Message) {
        let data: Data
        switch message {
        case .string(let s): data = Data(s.utf8)
        case .data(let d): data = d
        @unknown default: return
        }
        guard let frame = try? JSONDecoder().decode(Frame.self, from: data),
              let price = Double(frame.data.c),
              let open = Double(frame.data.o),
              let high = Double(frame.data.h),
              let low = Double(frame.data.l) else { return }
        let base = String(frame.data.s.dropLast(4)) // "BTCUSDT" -> "BTC"
        onTick?(base, MarketTick(price: price, open24h: open, high24h: high, low24h: low,
                                 quoteVolume: Double(frame.data.q), receivedAt: Date(), isStream: true))
    }

    private struct Frame: Decodable { let data: MiniTicker }

    private struct MiniTicker: Decodable {
        let s: String // symbol
        let c: String // last price
        let o: String // open 24h ago
        let h: String // 24h high
        let l: String // 24h low
        let q: String // 24h quote (USDT) volume
    }
}
