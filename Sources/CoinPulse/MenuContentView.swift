import SwiftUI

/// Content of the popover. The popover itself supplies the native (Liquid Glass) background,
/// so nothing here paints an opaque window background.
struct MenuContentView: View {
    @EnvironmentObject var store: PriceStore
    @EnvironmentObject var ui: MenuBarUI
    @State private var expanded: String?

    static let width: CGFloat = 368
    private static let maxListHeight: CGFloat = 440
    private static let scrollThreshold = 6

    var body: some View {
        VStack(spacing: 0) {
            HeaderView()

            if let error = store.errorMessage {
                ErrorBanner(message: error) { store.errorMessage = nil }
                    .padding(.horizontal, 14)
                    .padding(.bottom, 10)
                    .transition(.move(edge: .top).combined(with: .opacity))
            }

            if ui.showingSettings {
                SettingsPanel()
                    .transition(.opacity)
            } else {
                watchlist
                    .transition(.opacity)
            }

            FooterView()
        }
        .frame(width: Self.width)
        .animation(.snappy(duration: 0.25), value: ui.showingSettings)
        .animation(.snappy(duration: 0.25), value: expanded)
        .animation(.snappy(duration: 0.25), value: store.errorMessage)
    }

    private var watchlist: some View {
        VStack(spacing: 0) {
            AddTokenBar()
                .padding(.horizontal, 14)
                .padding(.bottom, 8)

            if store.tokens.isEmpty {
                EmptyStateView()
            } else if store.tokens.count <= Self.scrollThreshold {
                rows.padding(.bottom, 6)
            } else {
                ScrollView { rows.padding(.bottom, 6) }
                    .scrollIndicators(.automatic)
                    .frame(height: Self.maxListHeight)
            }
        }
    }

    private var rows: some View {
        VStack(spacing: 2) {
            ForEach(store.tokens) { token in
                TokenRow(
                    token: token,
                    isExpanded: expanded == token.symbol,
                    onTap: { expanded = expanded == token.symbol ? nil : token.symbol }
                )
            }
        }
        .padding(.horizontal, 8)
    }
}

// MARK: - Header

private struct HeaderView: View {
    @EnvironmentObject var store: PriceStore
    @EnvironmentObject var ui: MenuBarUI
    @State private var spin = 0.0

    var body: some View {
        HStack(spacing: 11) {
            AppGlyph(size: 34)

            VStack(alignment: .leading, spacing: 3) {
                Text(ui.showingSettings ? "Settings" : "CoinPulse")
                    .font(.system(size: 15, weight: .semibold))
                    .contentTransition(.opacity)
                TimelineView(.periodic(from: .now, by: 1)) { context in
                    HStack(spacing: 6) {
                        if store.usingBinancePrices {
                            LiveBadge(connected: store.liveConnected)
                        }
                        Text("Updated \(Fmt.ago(store.lastUpdate, now: context.date))")
                            .font(.system(size: 11))
                            .foregroundStyle(.secondary)
                    }
                }
            }

            Spacer()

            if !ui.showingSettings {
                Button {
                    withAnimation(.easeInOut(duration: 0.7)) { spin += 360 }
                    Task { await store.refreshAll() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .rotationEffect(.degrees(spin))
                }
                .buttonStyle(CircleIconButtonStyle())
                .help("Refresh now")
            }
            Button {
                ui.showingSettings.toggle()
            } label: {
                Image(systemName: ui.showingSettings ? "xmark" : "gearshape")
                    .contentTransition(.symbolEffect(.replace))
            }
            .buttonStyle(CircleIconButtonStyle())
            .help(ui.showingSettings ? "Close settings" : "Settings")
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
        .padding(.bottom, 12)
    }
}

struct AppGlyph: View {
    var size: CGFloat
    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.28, style: .continuous)
                .fill(LinearGradient(colors: [Color(red: 0.36, green: 0.42, blue: 1.0), Color(red: 0.62, green: 0.33, blue: 0.98)],
                                     startPoint: .topLeading, endPoint: .bottomTrailing))
            RoundedRectangle(cornerRadius: size * 0.28, style: .continuous)
                .fill(LinearGradient(colors: [.white.opacity(0.22), .clear], startPoint: .top, endPoint: .center))
            Image(systemName: "waveform.path.ecg")
                .font(.system(size: size * 0.45, weight: .bold))
                .foregroundStyle(.white)
        }
        .frame(width: size, height: size)
        .shadow(color: Color(red: 0.45, green: 0.35, blue: 1.0).opacity(0.35), radius: 6, y: 2)
    }
}

private struct LiveBadge: View {
    let connected: Bool
    @State private var pulse = false

    var body: some View {
        let color = connected ? Palette.up : Color.orange
        HStack(spacing: 4) {
            ZStack {
                Circle().fill(color.opacity(0.35))
                    .frame(width: 10, height: 10)
                    .scaleEffect(pulse ? 1.0 : 0.4)
                    .opacity(pulse ? 0 : 1)
                Circle().fill(color).frame(width: 5, height: 5)
            }
            .frame(width: 10, height: 10)
            Text(connected ? "Live" : "Connecting")
                .font(.system(size: 10.5, weight: .semibold))
        }
        .foregroundStyle(color)
        .padding(.leading, 3)
        .padding(.trailing, 7)
        .padding(.vertical, 2)
        .background(Capsule().fill(color.opacity(0.13)))
        .onAppear {
            withAnimation(.easeOut(duration: 1.4).repeatForever(autoreverses: false)) { pulse = true }
        }
    }
}

// MARK: - Add token

private struct AddTokenBar: View {
    @EnvironmentObject var store: PriceStore
    @State private var query = ""
    @State private var adding = false
    @State private var candidates: [CMCCoin] = []
    @FocusState private var focused: Bool

    private var suggestions: [String] { candidates.isEmpty ? store.suggestions(for: query) : [] }

    var body: some View {
        VStack(spacing: 6) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .foregroundStyle(.secondary)
                    .font(.system(size: 12.5, weight: .medium))
                TextField("Search tokens", text: $query)
                    .textFieldStyle(.plain)
                    .font(.system(size: 13))
                    .focused($focused)
                    .onSubmit(submit)
                    .onChange(of: query) { _, _ in candidates = [] }
                if adding {
                    ProgressView().controlSize(.small)
                } else if !query.isEmpty {
                    Button { query = "" } label: {
                        Image(systemName: "xmark.circle.fill").foregroundStyle(.tertiary)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 12)
            .frame(height: 34)
            .background(Capsule(style: .continuous).fill(Color.primary.opacity(focused ? 0.08 : 0.055)))
            .overlay(
                Capsule(style: .continuous)
                    .strokeBorder(focused ? Color.accentColor.opacity(0.55) : Color.primary.opacity(0.06), lineWidth: 1)
            )
            .animation(.easeOut(duration: 0.15), value: focused)

            if !suggestions.isEmpty {
                dropdown {
                    ForEach(suggestions, id: \.self) { symbol in
                        SuggestionRow(
                            symbol: symbol,
                            name: store.displayName(for: symbol),
                            logo: store.assets[symbol]?.logoUrl.flatMap(URL.init(string:)),
                            detail: store.catalog[symbol].map { "Vol " + Fmt.large($0.volume, currency: "USD") } ?? "",
                            isFutures: store.catalog[symbol]?.venue == .futures
                        ) { add(symbol) }
                    }
                }
            }

            if !candidates.isEmpty {
                dropdown {
                    Text("Several tokens use “\(query.uppercased())” — pick one")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                    ForEach(candidates.prefix(6)) { coin in
                        SuggestionRow(
                            symbol: coin.symbol,
                            name: coin.name,
                            logo: URL(string: "https://s2.coinmarketcap.com/static/img/coins/64x64/\(coin.id).png"),
                            detail: [coin.cmcRank.map { "#\($0)" }, Fmt.price(coin.toQuote(store.currency)?.price, currency: store.currency)]
                                .compactMap { $0 }.joined(separator: "  ")
                        ) {
                            store.add(coin)
                            reset()
                        }
                    }
                }
            }
        }
        .animation(.snappy(duration: 0.2), value: suggestions)
    }

    private func dropdown<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 0, content: content)
            .padding(5)
            .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(Color.primary.opacity(0.045)))
            .transition(.opacity.combined(with: .move(edge: .top)))
    }

    /// Enter: exact symbol if typed, otherwise the top suggestion (e.g. typing "solana" adds SOL).
    private func submit() {
        let q = query.trimmingCharacters(in: .whitespaces).uppercased()
        guard !q.isEmpty else { return }
        if store.catalog[q] == nil, let first = suggestions.first {
            add(first)
        } else {
            add(q)
        }
    }

    private func add(_ symbol: String) {
        guard !adding else { return }
        adding = true
        Task {
            let result = await store.addSymbol(symbol)
            adding = false
            switch result {
            case .added: reset()
            case .choose(let coins): candidates = coins
            case .failed: break
            }
        }
    }

    private func reset() {
        query = ""
        candidates = []
    }
}

private struct SuggestionRow: View {
    let symbol: String
    let name: String
    let logo: URL?
    let detail: String
    var isFutures = false
    let action: () -> Void
    @State private var hover = false

    var body: some View {
        Button(action: action) {
            HStack(spacing: 9) {
                CoinIcon(url: logo, symbol: symbol, size: 20)
                Text(symbol).font(.system(size: 12.5, weight: .semibold)).fixedSize()
                if isFutures { PerpBadge() }
                Text(name).font(.system(size: 11.5)).foregroundStyle(.secondary).lineLimit(1)
                Spacer(minLength: 4)
                Text(detail).font(.system(size: 11)).foregroundStyle(.secondary).monospacedDigit().lineLimit(1)
                Image(systemName: "plus.circle.fill")
                    .font(.system(size: 14))
                    .foregroundStyle(hover ? Color.accentColor : Color.secondary.opacity(0.5))
            }
            .padding(.horizontal, 8)
            .frame(height: 32)
            .background(RoundedRectangle(cornerRadius: 9, style: .continuous).fill(hover ? Color.primary.opacity(0.07) : .clear))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .onHover { hover = $0 }
    }
}

// MARK: - Empty / error

private struct EmptyStateView: View {
    var body: some View {
        VStack(spacing: 8) {
            Image(systemName: "sparkles")
                .font(.system(size: 26))
                .foregroundStyle(.secondary)
                .symbolRenderingMode(.hierarchical)
            Text("Your watchlist is empty")
                .font(.system(size: 13, weight: .semibold))
            Text("Search for a token above to start tracking it.")
                .font(.system(size: 12))
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 30)
    }
}

struct APIKeyField: View {
    @Binding var key: String
    let saving: Bool
    let onSave: () -> Void

    var body: some View {
        HStack(spacing: 8) {
            SecureField("Paste API key", text: $key)
                .textFieldStyle(.roundedBorder)
                .font(.system(size: 12, design: .monospaced))
                .onSubmit(onSave)
            Button(action: onSave) {
                if saving { ProgressView().controlSize(.small) } else { Text("Connect") }
            }
            .buttonStyle(.borderedProminent)
            .buttonBorderShape(.capsule)
            .disabled(key.trimmingCharacters(in: .whitespaces).isEmpty || saving)
        }
    }
}

private struct ErrorBanner: View {
    let message: String
    let onDismiss: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(Color.orange)
                .font(.system(size: 12))
            Text(message)
                .font(.system(size: 12))
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            Button(action: onDismiss) {
                Image(systemName: "xmark").font(.system(size: 9, weight: .bold))
            }
            .buttonStyle(.plain)
            .foregroundStyle(.secondary)
        }
        .padding(11)
        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color.orange.opacity(0.13)))
    }
}

// MARK: - Footer

private struct FooterView: View {
    @EnvironmentObject var store: PriceStore

    var body: some View {
        HStack(spacing: 8) {
            Text(footerText)
                .font(.system(size: 11))
                .foregroundStyle(.secondary)
                .lineLimit(1)
            Spacer()
            Button("Quit") { NSApplication.shared.terminate(nil) }
                .buttonStyle(.bordered)
                .buttonBorderShape(.capsule)
                .controlSize(.small)
                .keyboardShortcut("q")
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
        .padding(.bottom, 14)
        .overlay(alignment: .top) {
            Rectangle().fill(Color.primary.opacity(0.07)).frame(height: 1).padding(.horizontal, 16)
        }
    }

    private var footerText: String {
        let n = store.tokens.count
        var s = "\(n) token\(n == 1 ? "" : "s")"
        let pinned = store.pinnedTokens.count
        if pinned > 0 { s += " · \(pinned) pinned" }
        s += store.usingBinancePrices ? " · Binance" : " · CoinMarketCap"
        return s
    }
}

// MARK: - Shared bits

/// Round, softly filled icon button (matches macOS 26+ toolbar buttons).
struct CircleIconButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        CircleIconButton(configuration: configuration)
    }

    private struct CircleIconButton: View {
        let configuration: ButtonStyleConfiguration
        @State private var hover = false

        var body: some View {
            configuration.label
                .font(.system(size: 12.5, weight: .semibold))
                .foregroundStyle(.secondary)
                .frame(width: 30, height: 30)
                .background(Circle().fill(Color.primary.opacity(configuration.isPressed ? 0.16 : (hover ? 0.11 : 0.06))))
                .contentShape(Circle())
                .scaleEffect(configuration.isPressed ? 0.92 : 1)
                .animation(.snappy(duration: 0.15), value: configuration.isPressed)
                .onHover { hover = $0 }
        }
    }
}

/// Marks tokens priced from Binance USDⓈ-M perpetual futures (not listed on spot).
struct PerpBadge: View {
    var body: some View {
        Text("PERP")
            .font(.system(size: 8.5, weight: .bold))
            .foregroundStyle(Color.orange)
            .padding(.horizontal, 4)
            .padding(.vertical, 1.5)
            .background(Capsule().fill(Color.orange.opacity(0.15)))
            .fixedSize()
            .help("Priced from Binance perpetual futures — this token isn't on Binance spot")
    }
}

struct CoinIcon: View {
    let url: URL?
    let symbol: String
    var size: CGFloat = 28

    var body: some View {
        AsyncImage(url: url) { phase in
            if let image = phase.image {
                image.resizable().interpolation(.high).scaledToFit()
            } else {
                ZStack {
                    Circle().fill(Color.primary.opacity(0.08))
                    Text(String(symbol.prefix(1)))
                        .font(.system(size: size * 0.45, weight: .bold))
                        .foregroundStyle(.secondary)
                }
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
    }
}
