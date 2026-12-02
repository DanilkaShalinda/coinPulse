import AppKit
import Foundation
import ServiceManagement
import SwiftUI

/// Prices: Binance (free, live, no key) by default.
/// Details: CoinMarketCap (optional key) adds market cap, rank, supply, 1h/7d change,
/// tokens not listed on Binance, and non-USD currencies.
@MainActor
final class PriceStore: ObservableObject {
    // MARK: Published state
    @Published private(set) var tokens: [Token] = []
    @Published private(set) var market: [String: MarketTick] = [:]   // Binance, by symbol
    @Published private(set) var quotes: [String: Quote] = [:]        // CoinMarketCap, by symbol
    @Published private(set) var history: [String: [Double]] = [:]
    @Published private(set) var catalog: [String: CatalogEntry] = [:] // Binance USDT tokens -> volume + market
    @Published private(set) var assets: [String: BinanceAsset] = [:] // names + logos
    @Published private(set) var lastMarketUpdate: Date?
    @Published private(set) var lastDetailsRefresh: Date?
    @Published private(set) var isRefreshing = false
    @Published private(set) var liveConnected = false
    @Published private(set) var hasAPIKey = false
    @Published var errorMessage: String?

    // MARK: Settings (persisted)
    @Published var refreshMinutes: Int { didSet { save(); restartDetailsTimer() } }
    @Published var currency: String { didSet { if currency != oldValue { currencyChanged() } } }
    @Published var showSymbolInMenuBar: Bool { didSet { save() } }
    @Published var showChangeInMenuBar: Bool { didSet { save() } }
    /// How long the menu bar capsule shows prices after a click before folding back to the icon.
    /// 0 = always show.
    @Published var peekSeconds: Int { didSet { save() } }
    var alwaysShowInMenuBar: Bool { peekSeconds == 0 }
    static let peekOptions = [1, 2, 5, 10, 0]

    static let refreshOptions = [5, 10, 15, 30, 60]
    static let currencies = ["USD", "EUR", "GBP", "AUD", "CAD", "INR", "LKR", "JPY", "SGD", "AED"]
    static let freePlanCredits = 15_000 // CMC Basic (free) plan, per coinmarketcap.com/api/pricing (Nov 2026)

    private let defaults = UserDefaults.standard
    private let spotFeed = BinanceLiveFeed(venue: .spot)
    private let futuresFeed = BinanceLiveFeed(venue: .futures)
    private var feedStatus: [Venue: Bool] = [:]
    private var marketTask: Task<Void, Never>?
    private var detailsTask: Task<Void, Never>?
    private var flushTask: Task<Void, Never>?
    private var pendingTicks: [String: MarketTick] = [:]
    private var lastSampleAt: [String: Date] = [:]
    private var apiKey: String? { didSet { hasAPIKey = !(apiKey ?? "").isEmpty } }

    private static let maxHistory = 180      // ~15 min of live samples
    private static let historyStep: TimeInterval = 5
    private static let marketPollSeconds: Double = 60

    init() {
        refreshMinutes = defaults.object(forKey: "detailsRefreshMinutes") as? Int ?? 15
        currency = defaults.string(forKey: "currency") ?? "USD"
        showSymbolInMenuBar = defaults.object(forKey: "showSymbol") as? Bool ?? true
        showChangeInMenuBar = defaults.object(forKey: "showChange") as? Bool ?? true
        // Seconds prices stay after the mouse leaves the menu bar icon (0 = always shown).
        if let saved = defaults.object(forKey: "hoverLingerSeconds") as? Int {
            peekSeconds = saved
        } else {
            peekSeconds = (defaults.object(forKey: "peekSeconds") as? Int) == 0 ? 0 : 2
        }

        if let data = defaults.data(forKey: "tokens"),
           let saved = try? JSONDecoder().decode([Token].self, from: data) {
            tokens = saved
        } else {
            tokens = [
                Token(symbol: "BTC", name: "Bitcoin", cmcId: 1, slug: "bitcoin", pinned: true),
                Token(symbol: "ETH", name: "Ethereum", cmcId: 1027, slug: "ethereum"),
                Token(symbol: "SOL", name: "Solana", cmcId: 5426, slug: "solana"),
            ]
        }
        apiKey = Keychain.get("cmc-api-key")
        hasAPIKey = !(apiKey ?? "").isEmpty
        if !hasAPIKey { currency = "USD" } // other currencies need CoinMarketCap

        for (venue, feed) in [(Venue.spot, spotFeed), (Venue.futures, futuresFeed)] {
            feed.onTick = { [weak self] symbol, tick in self?.pendingTicks[symbol] = tick }
            feed.onStatus = { [weak self] ok in self?.setFeedStatus(venue, ok) }
        }

        NSWorkspace.shared.notificationCenter.addObserver(
            forName: NSWorkspace.didWakeNotification, object: nil, queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                self?.restartLive(force: true)
                await self?.refreshAll()
            }
        }

        startFlushing()
        restartLive()
        restartMarketTimer()
        restartDetailsTimer()
        Task { await loadCatalog() }
    }

    // MARK: Derived values

    /// USD prices come from Binance; any other currency comes from CoinMarketCap.
    var usingBinancePrices: Bool { currency == "USD" }

    private func binanceTick(_ token: Token) -> MarketTick? {
        guard usingBinancePrices, token.onBinance, let t = market[token.symbol],
              Date().timeIntervalSince(t.receivedAt) < 600 else { return nil }
        return t
    }

    func tick(for token: Token) -> MarketTick? { binanceTick(token) }

    func price(for token: Token) -> Double? {
        binanceTick(token)?.price ?? quotes[token.symbol]?.price
    }

    func change24h(for token: Token) -> Double? {
        binanceTick(token)?.change24h ?? quotes[token.symbol]?.change24h
    }

    func volume24h(for token: Token) -> Double? {
        quotes[token.symbol]?.volume24h ?? binanceTick(token)?.quoteVolume
    }

    func isLive(_ token: Token) -> Bool {
        guard let t = binanceTick(token), t.isStream else { return false }
        return Date().timeIntervalSince(t.receivedAt) < 60
    }

    var lastUpdate: Date? { usingBinancePrices ? (lastMarketUpdate ?? lastDetailsRefresh) : lastDetailsRefresh }

    var pinnedTokens: [Token] { tokens.filter(\.pinned) }

    func logoURL(for token: Token) -> URL? {
        if let id = token.cmcId { return URL(string: "https://s2.coinmarketcap.com/static/img/coins/64x64/\(id).png") }
        return assets[token.symbol]?.logoUrl.flatMap(URL.init(string:))
    }

    /// Text shown in the macOS menu bar, nil means "show the app icon only".
    var menuBarTitle: String? {
        let pinned = pinnedTokens
        guard !pinned.isEmpty else { return nil }
        return pinned.map { token in
            var parts: [String] = []
            if showSymbolInMenuBar { parts.append(token.symbol) }
            parts.append(Fmt.price(price(for: token), currency: currency, compact: true))
            if showChangeInMenuBar, let c = change24h(for: token) {
                parts.append((c >= 0 ? "▲" : "▼") + String(format: "%.1f%%", abs(c)))
            }
            return parts.joined(separator: " ")
        }.joined(separator: "   ")
    }

    static func peekLabel(_ seconds: Int) -> String {
        switch seconds {
        case 0: return "Always"
        case 1: return "1 second"
        default: return "\(seconds) seconds"
        }
    }

    func estimatedMonthlyCredits(minutes: Int? = nil) -> Int {
        let m = max(1, minutes ?? refreshMinutes)
        let callsPerMonth = (30 * 24 * 60) / m
        let creditsPerCall = max(1, Int((Double(tokens.count) / 100).rounded(.up)))
        return callsPerMonth * creditsPerCall
    }

    /// Search suggestions from Binance's token list, by symbol or name, most traded first.
    func suggestions(for query: String, limit: Int = 6) -> [String] {
        let q = query.trimmingCharacters(in: .whitespaces).uppercased()
        guard !q.isEmpty else { return [] }
        let owned = Set(tokens.map(\.symbol))
        let matches = catalog.keys.filter { s in
            guard !owned.contains(s) else { return false }
            if s.hasPrefix(q) { return true }
            return assets[s]?.assetName?.uppercased().hasPrefix(q) ?? false
        }
        return matches.sorted { a, b in
            if (a == q) != (b == q) { return a == q }
            return (catalog[a]?.volume ?? 0) > (catalog[b]?.volume ?? 0)
        }
        .prefix(limit).map { $0 }
    }

    func displayName(for symbol: String) -> String {
        assets[symbol]?.assetName ?? symbol
    }

    // MARK: API key (optional)

    func saveAPIKey(_ raw: String) async -> Bool {
        let key = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !key.isEmpty else { return false }
        do {
            _ = try await CMCClient(apiKey: key).quotes(ids: [1], convert: currency)
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
        Keychain.set(key, for: "cmc-api-key")
        apiKey = key
        errorMessage = nil
        restartDetailsTimer()
        return true
    }

    func removeAPIKey() {
        Keychain.delete("cmc-api-key")
        apiKey = nil
        quotes = [:]
        lastDetailsRefresh = nil
        detailsTask?.cancel()
        currency = "USD"
    }

    // MARK: Adding / removing tokens

    enum AddResult {
        case added
        case choose([CMCCoin]) // several CoinMarketCap tokens share the symbol
        case failed
    }

    func addSymbol(_ raw: String) async -> AddResult {
        let symbol = raw.uppercased().filter { $0.isLetter || $0.isNumber }
        guard !symbol.isEmpty else { return .failed }
        if tokens.contains(where: { $0.symbol == symbol }) {
            errorMessage = "\(symbol) is already in your list."
            return .failed
        }

        do {
            if let (tick, venue) = try await BinanceClient.find(symbol) {
                tokens.append(Token(symbol: symbol, name: displayName(for: symbol), venue: venue))
                market[symbol] = tick
                appendHistory(symbol, tick.price)
                lastMarketUpdate = Date()
                errorMessage = nil
                save()
                restartLive()
                if hasAPIKey { Task { await refreshDetails() } }
                return .added
            }
        } catch {
            errorMessage = "Can't reach Binance. Check your connection."
            return .failed
        }

        // Not on Binance: CoinMarketCap can still track it.
        guard let apiKey else {
            errorMessage = "“\(symbol)” isn't listed on Binance. Add a free CoinMarketCap key in Settings to track tokens outside Binance."
            return .failed
        }
        do {
            let coins = try await CMCClient(apiKey: apiKey).lookup(symbol: symbol, convert: currency)
            if coins.isEmpty {
                errorMessage = "No token found for “\(symbol)”."
                return .failed
            }
            if coins.count == 1, let only = coins.first {
                add(only)
                return .added
            }
            errorMessage = nil
            return .choose(coins)
        } catch CMCError.api(400, _) {
            errorMessage = "No token found for “\(symbol)”."
        } catch {
            errorMessage = error.localizedDescription
        }
        return .failed
    }

    /// Adds a CoinMarketCap-only token (not on Binance).
    func add(_ coin: CMCCoin) {
        let symbol = coin.symbol.uppercased()
        guard !tokens.contains(where: { $0.symbol == symbol }) else {
            errorMessage = "\(symbol) is already in your list."
            return
        }
        tokens.append(Token(symbol: symbol, name: coin.name, cmcId: coin.id, slug: coin.slug, onBinance: false))
        if let q = coin.toQuote(currency) {
            quotes[symbol] = q
            appendHistory(symbol, q.price)
        }
        errorMessage = nil
        save()
    }

    func remove(_ token: Token) {
        tokens.removeAll { $0.symbol == token.symbol }
        market[token.symbol] = nil
        quotes[token.symbol] = nil
        history[token.symbol] = nil
        save()
        restartLive()
    }

    func togglePin(_ token: Token) {
        guard let i = tokens.firstIndex(where: { $0.symbol == token.symbol }) else { return }
        tokens[i].pinned.toggle()
        save()
    }

    func move(_ token: Token, by offset: Int) {
        guard let i = tokens.firstIndex(where: { $0.symbol == token.symbol }) else { return }
        let j = i + offset
        guard tokens.indices.contains(j) else { return }
        tokens.swapAt(i, j)
        save()
    }

    // MARK: Refreshing

    func refreshAll() async {
        isRefreshing = true
        async let a: Void = refreshMarket()
        async let b: Void = refreshDetails()
        _ = await (a, b)
        isRefreshing = false
    }

    /// Binance REST snapshot — fills prices immediately and covers gaps when the stream is down.
    func refreshMarket() async {
        guard usingBinancePrices else { return }
        var reachable = false
        var invalid: [String] = []
        for venue in [Venue.spot, .futures] {
            let symbols = tokens.filter { $0.onBinance && $0.venue == venue }.map(\.symbol)
            guard !symbols.isEmpty else { continue }
            do {
                let (ticks, missing) = try await BinanceClient.tickers(symbols, venue: venue)
                reachable = true
                invalid += missing
                let now = Date()
                for (s, t) in ticks {
                    if let cur = market[s], cur.isStream, now.timeIntervalSince(cur.receivedAt) < 10 { continue }
                    market[s] = t
                    if feedStatus[venue] != true { appendHistory(s, t.price, throttled: true) }
                }
            } catch {
                continue
            }
        }

        // Tokens can move between markets (e.g. a futures-only token gets a spot listing).
        if !invalid.isEmpty {
            for symbol in invalid {
                guard let i = tokens.firstIndex(where: { $0.symbol == symbol }) else { continue }
                if let (_, venue) = try? await BinanceClient.find(symbol) {
                    tokens[i].venue = venue
                } else {
                    tokens[i].onBinance = false
                }
            }
            save()
            restartLive()
        }

        if reachable {
            lastMarketUpdate = Date()
            if errorMessage?.contains("reach Binance") == true { errorMessage = nil }
        } else if market.isEmpty, tokens.contains(where: \.onBinance) {
            errorMessage = "Can't reach Binance. Check your connection."
        }
    }

    /// CoinMarketCap details (only when a key is set).
    func refreshDetails() async {
        guard let apiKey, !tokens.isEmpty else { return }
        let client = CMCClient(apiKey: apiKey)
        do {
            // Link tokens added from Binance to their CoinMarketCap entry (best-ranked match).
            let missing = tokens.filter { $0.cmcId == nil }.map(\.symbol)
            if !missing.isEmpty, let found = try? await client.lookupMany(symbols: missing, convert: currency) {
                for i in tokens.indices where tokens[i].cmcId == nil {
                    guard let best = found[tokens[i].symbol]?.first else { continue }
                    tokens[i].cmcId = best.id
                    tokens[i].slug = best.slug
                    if tokens[i].name == tokens[i].symbol { tokens[i].name = best.name }
                }
                save()
            }

            let ids = tokens.compactMap(\.cmcId)
            guard !ids.isEmpty else { return }
            let coins = try await client.quotes(ids: ids, convert: currency)
            for token in tokens {
                guard let id = token.cmcId, let coin = coins[id], let q = coin.toQuote(currency) else { continue }
                quotes[token.symbol] = q
                if binanceTick(token) == nil { appendHistory(token.symbol, q.price) }
            }
            lastDetailsRefresh = Date()
            if errorMessage?.contains("CoinMarketCap") == true { errorMessage = nil }
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func loadCatalog() async {
        if let c = try? await BinanceClient.catalog() { catalog = c }
        let a = await BinanceClient.assets()
        if !a.isEmpty {
            assets = a
            var changed = false
            for i in tokens.indices where tokens[i].name == tokens[i].symbol {
                if let name = a[tokens[i].symbol]?.assetName { tokens[i].name = name; changed = true }
            }
            if changed { save() }
        }
    }

    // MARK: Timers

    private func restartMarketTimer() {
        marketTask?.cancel()
        marketTask = Task { [weak self] in
            while !Task.isCancelled {
                await self?.refreshMarket()
                if self?.catalog.isEmpty == true { await self?.loadCatalog() } // retry search list if startup failed
                try? await Task.sleep(for: .seconds(Self.marketPollSeconds))
            }
        }
    }

    private func restartDetailsTimer() {
        detailsTask?.cancel()
        guard hasAPIKey else { return }
        detailsTask = Task { [weak self] in
            while !Task.isCancelled {
                await self?.refreshDetails()
                let minutes = self?.refreshMinutes ?? 15
                try? await Task.sleep(for: .seconds(Double(minutes) * 60))
            }
        }
    }

    /// Stream ticks are applied once per second so the UI isn't redrawn for every message.
    private func startFlushing() {
        flushTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(1))
                guard let self, !self.pendingTicks.isEmpty else { continue }
                let ticks = self.pendingTicks
                self.pendingTicks = [:]
                for (symbol, tick) in ticks where self.tokens.contains(where: { $0.symbol == symbol }) {
                    self.market[symbol] = tick
                    self.appendHistory(symbol, tick.price, throttled: true)
                }
                self.lastMarketUpdate = Date()
            }
        }
    }

    private func restartLive(force: Bool = false) {
        for (venue, feed) in [(Venue.spot, spotFeed), (Venue.futures, futuresFeed)] {
            if force { feed.disconnect() }
            let symbols = tokens.filter { $0.onBinance && $0.venue == venue }.map(\.symbol)
            if usingBinancePrices, !symbols.isEmpty {
                feed.connect(symbols: symbols)
            } else {
                feed.disconnect()
                feedStatus[venue] = nil
            }
        }
        updateLiveConnected()
    }

    private func setFeedStatus(_ venue: Venue, _ ok: Bool) {
        guard feedStatus[venue] != ok else { return }
        feedStatus[venue] = ok
        updateLiveConnected()
    }

    /// "Live" in the header = every market we're subscribed to is streaming.
    private func updateLiveConnected() {
        let active = [Venue.spot, .futures].filter { venue in
            tokens.contains { $0.onBinance && $0.venue == venue }
        }
        let ok = !active.isEmpty && active.allSatisfy { feedStatus[$0] == true }
        if liveConnected != ok { liveConnected = ok }
    }

    private func appendHistory(_ symbol: String, _ value: Double, throttled: Bool = false) {
        let now = Date()
        if throttled, let last = lastSampleAt[symbol], now.timeIntervalSince(last) < Self.historyStep { return }
        lastSampleAt[symbol] = now
        var h = history[symbol] ?? []
        h.append(value)
        if h.count > Self.maxHistory { h.removeFirst(h.count - Self.maxHistory) }
        history[symbol] = h
    }

    private func currencyChanged() {
        save()
        quotes = [:]
        history = [:]
        lastSampleAt = [:]
        restartLive()
        Task { await refreshAll() }
    }

    private func save() {
        defaults.set(refreshMinutes, forKey: "detailsRefreshMinutes")
        defaults.set(currency, forKey: "currency")
        defaults.set(showSymbolInMenuBar, forKey: "showSymbol")
        defaults.set(showChangeInMenuBar, forKey: "showChange")
        defaults.set(peekSeconds, forKey: "hoverLingerSeconds")
        if let data = try? JSONEncoder().encode(tokens) { defaults.set(data, forKey: "tokens") }
    }

    // MARK: Launch at login (works when run as the bundled CoinPulse.app)

    var launchAtLogin: Bool {
        get { SMAppService.mainApp.status == .enabled }
        set {
            do {
                if newValue { try SMAppService.mainApp.register() } else { try SMAppService.mainApp.unregister() }
            } catch {
                errorMessage = "Couldn't change Launch at Login: \(error.localizedDescription)"
            }
            objectWillChange.send()
        }
    }
}
