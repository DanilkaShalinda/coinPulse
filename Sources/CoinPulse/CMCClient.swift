import Foundation

// MARK: - CoinMarketCap API (https://coinmarketcap.com/api/documentation/v1/)

struct CMCStatus: Decodable {
    let errorCode: Int
    let errorMessage: String?
    let creditCount: Int?

    enum CodingKeys: String, CodingKey {
        case errorCode = "error_code"
        case errorMessage = "error_message"
        case creditCount = "credit_count"
    }
}

private struct CMCStatusOnly: Decodable { let status: CMCStatus }
private struct CMCEnvelope<T: Decodable>: Decodable { let data: T }

struct CMCQuote: Decodable {
    let price: Double?
    let volume24h: Double?
    let percentChange1h: Double?
    let percentChange24h: Double?
    let percentChange7d: Double?
    let marketCap: Double?
    let lastUpdated: String?

    enum CodingKeys: String, CodingKey {
        case price
        case volume24h = "volume_24h"
        case percentChange1h = "percent_change_1h"
        case percentChange24h = "percent_change_24h"
        case percentChange7d = "percent_change_7d"
        case marketCap = "market_cap"
        case lastUpdated = "last_updated"
    }
}

struct CMCCoin: Decodable, Identifiable {
    let id: Int
    let name: String
    let symbol: String
    let slug: String?
    let cmcRank: Int?
    let circulatingSupply: Double?
    let maxSupply: Double?
    let quote: [String: CMCQuote]?

    enum CodingKeys: String, CodingKey {
        case id, name, symbol, slug, quote
        case cmcRank = "cmc_rank"
        case circulatingSupply = "circulating_supply"
        case maxSupply = "max_supply"
    }

    func toQuote(_ currency: String) -> Quote? {
        guard let q = quote?[currency], let price = q.price else { return nil }
        return Quote(
            price: price,
            change1h: q.percentChange1h,
            change24h: q.percentChange24h,
            change7d: q.percentChange7d,
            marketCap: q.marketCap,
            volume24h: q.volume24h,
            rank: cmcRank,
            circulatingSupply: circulatingSupply,
            maxSupply: maxSupply,
            lastUpdated: q.lastUpdated.flatMap(CMCClient.parseDate) ?? Date()
        )
    }
}

enum CMCError: LocalizedError {
    case network(Error)
    case http(Int)
    case api(Int, String)
    case decoding(Error)

    var errorDescription: String? {
        switch self {
        case .network:
            return "Can't reach CoinMarketCap. Check your connection."
        case .http(let code):
            return "CoinMarketCap returned HTTP \(code)."
        case .api(let code, let msg):
            switch code {
            case 1001, 1002: return "Your CoinMarketCap API key is invalid or missing."
            case 1003, 1004: return "Your CoinMarketCap plan or key isn't active yet."
            case 1006: return "This endpoint isn't included in your CoinMarketCap plan."
            case 1008...1011: return "CoinMarketCap rate or credit limit reached. Try a longer refresh interval."
            default: return msg
            }
        case .decoding:
            return "Unexpected response from CoinMarketCap."
        }
    }
}

struct CMCClient {
    let apiKey: String
    private static let base = "https://pro-api.coinmarketcap.com"

    /// Latest quotes for known CMC ids. Costs 1 credit per 100 tokens.
    func quotes(ids: [Int], convert: String) async throws -> [Int: CMCCoin] {
        let coins: [String: CMCCoin] = try await get(
            "/v2/cryptocurrency/quotes/latest",
            ["id": ids.map(String.init).joined(separator: ","), "convert": convert]
        )
        var out: [Int: CMCCoin] = [:]
        for coin in coins.values { out[coin.id] = coin }
        return out
    }

    /// Finds every token using a symbol (e.g. several coins are called "PEPE"), best ranked first.
    func lookup(symbol: String, convert: String) async throws -> [CMCCoin] {
        try await lookupMany(symbols: [symbol], convert: convert)[symbol.uppercased()] ?? []
    }

    /// Several symbols in one call (1 credit). Each symbol maps to its matches, best ranked first.
    func lookupMany(symbols: [String], convert: String) async throws -> [String: [CMCCoin]] {
        let result: [String: [CMCCoin]] = try await get(
            "/v2/cryptocurrency/quotes/latest",
            ["symbol": symbols.map { $0.uppercased() }.joined(separator: ","), "convert": convert, "skip_invalid": "true"]
        )
        var out: [String: [CMCCoin]] = [:]
        for (symbol, coins) in result {
            out[symbol.uppercased()] = coins.sorted { ($0.cmcRank ?? .max) < ($1.cmcRank ?? .max) }
        }
        return out
    }

    private func get<T: Decodable>(_ path: String, _ params: [String: String]) async throws -> T {
        var comps = URLComponents(string: Self.base + path)!
        comps.queryItems = params.map { URLQueryItem(name: $0.key, value: $0.value) }
        var req = URLRequest(url: comps.url!, timeoutInterval: 20)
        req.setValue(apiKey, forHTTPHeaderField: "X-CMC_PRO_API_KEY")
        req.setValue("application/json", forHTTPHeaderField: "Accept")

        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await URLSession.shared.data(for: req)
        } catch {
            throw CMCError.network(error)
        }

        if let status = try? JSONDecoder().decode(CMCStatusOnly.self, from: data).status,
           status.errorCode != 0 {
            throw CMCError.api(status.errorCode, status.errorMessage ?? "Unknown CoinMarketCap error")
        }
        if let http = response as? HTTPURLResponse, !(200..<300).contains(http.statusCode) {
            throw CMCError.http(http.statusCode)
        }
        do {
            return try JSONDecoder().decode(CMCEnvelope<T>.self, from: data).data
        } catch {
            throw CMCError.decoding(error)
        }
    }

    static func parseDate(_ s: String) -> Date? {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let d = f.date(from: s) { return d }
        f.formatOptions = [.withInternetDateTime]
        return f.date(from: s)
    }
}
