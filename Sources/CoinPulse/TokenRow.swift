import AppKit
import SwiftUI

struct TokenRow: View {
    static let rowHeight: CGFloat = 56

    @EnvironmentObject var store: PriceStore
    let token: Token
    let isExpanded: Bool
    let onTap: () -> Void

    @State private var hover = false
    @State private var flash: Color?

    private var price: Double? { store.price(for: token) }
    private var change: Double? { store.change24h(for: token) }
    private var quote: Quote? { store.quotes[token.id] }
    private var tick: MarketTick? { store.tick(for: token) }

    var body: some View {
        VStack(spacing: 0) {
            summary
                .frame(height: Self.rowHeight)
            if isExpanded {
                details
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
        .padding(.horizontal, 10)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(Color.primary.opacity(isExpanded ? 0.065 : (hover ? 0.045 : 0)))
        )
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .contentShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .onHover { hover = $0 }
        .onTapGesture(perform: onTap)
        .contextMenu { menuItems }
        .onChange(of: price) { old, new in
            guard let old, let new, old != new else { return }
            flash = new > old ? Palette.up : Palette.down
            DispatchQueue.main.async {
                withAnimation(.easeOut(duration: 0.9).delay(0.25)) { flash = nil }
            }
        }
    }

    // MARK: Collapsed row

    private var summary: some View {
        HStack(spacing: 11) {
            CoinIcon(url: store.logoURL(for: token), symbol: token.symbol, size: 32)

            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 5) {
                    Text(token.symbol)
                        .font(.system(size: 13.5, weight: .semibold))
                        .lineLimit(1)
                        .fixedSize()
                    if token.onBinance && token.venue == .futures && store.usingBinancePrices {
                        PerpBadge()
                    }
                    if store.isLive(token) {
                        Circle().fill(Palette.up).frame(width: 5, height: 5)
                            .help("Live price")
                    }
                }
                Text(token.name)
                    .font(.system(size: 11.5))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                    .truncationMode(.tail)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .layoutPriority(1)

            Sparkline(values: store.history[token.id] ?? [], color: Palette.trend(change))
                .frame(width: 58, height: 24)

            VStack(alignment: .trailing, spacing: 4) {
                Text(Fmt.price(price, currency: store.currency))
                    .font(.system(size: 13.5, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(flash ?? .primary)
                    .lineLimit(1)
                    .fixedSize()
                ChangePill(value: change)
            }
            .frame(minWidth: 82, alignment: .trailing)
            .fixedSize()

            PinButton(pinned: token.pinned, visible: hover || token.pinned) {
                withAnimation(.snappy) { store.togglePin(token) }
            }
        }
    }

    // MARK: Expanded details

    private var details: some View {
        VStack(alignment: .leading, spacing: 10) {
            Grid(alignment: .leading, horizontalSpacing: 6, verticalSpacing: 6) {
                if let quote {
                    GridRow {
                        Stat(label: "1h", value: Fmt.percent(quote.change1h), color: Palette.trend(quote.change1h))
                        Stat(label: "24h", value: Fmt.percent(change), color: Palette.trend(change))
                        Stat(label: "7d", value: Fmt.percent(quote.change7d), color: Palette.trend(quote.change7d))
                    }
                    GridRow {
                        Stat(label: "Market cap", value: Fmt.large(quote.marketCap, currency: store.currency))
                        Stat(label: "Volume 24h", value: Fmt.large(store.volume24h(for: token), currency: store.currency))
                        Stat(label: "Rank", value: quote.rank.map { "#\($0)" } ?? "—")
                    }
                    GridRow {
                        if let tick {
                            Stat(label: "24h high", value: Fmt.price(tick.high24h, currency: store.currency))
                            Stat(label: "24h low", value: Fmt.price(tick.low24h, currency: store.currency))
                        } else {
                            Stat(label: "Max supply", value: Fmt.supply(quote.maxSupply, symbol: ""))
                            Stat(label: "Price", value: Fmt.price(price, currency: store.currency))
                        }
                        Stat(label: "Circulating", value: Fmt.supply(quote.circulatingSupply, symbol: ""))
                    }
                } else {
                    GridRow {
                        Stat(label: "24h", value: Fmt.percent(change), color: Palette.trend(change))
                        Stat(label: "24h high", value: Fmt.price(tick?.high24h, currency: store.currency))
                        Stat(label: "24h low", value: Fmt.price(tick?.low24h, currency: store.currency))
                    }
                    GridRow {
                        Stat(label: "Volume 24h", value: Fmt.large(tick?.quoteVolume, currency: store.currency))
                        Stat(label: "Open 24h", value: Fmt.price(tick?.open24h, currency: store.currency))
                        Stat(label: "Pair", value: "\(token.symbol)/USDT" + (token.venue == .futures ? " perp" : ""))
                    }
                }
            }

            if quote == nil {
                Label(store.hasAPIKey ? "Loading CoinMarketCap details…"
                                      : "Add a free CoinMarketCap key in Settings for market cap, rank, supply and 1h / 7d change.",
                      systemImage: "info.circle")
                    .font(.system(size: 10.5))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }

            HStack(spacing: 6) {
                Button {
                    withAnimation(.snappy) { store.togglePin(token) }
                } label: {
                    Label(token.pinned ? "Unpin" : "Pin to menu bar", systemImage: token.pinned ? "pin.slash" : "pin")
                }
                Button { openOnCMC() } label: {
                    Label("CoinMarketCap", systemImage: "arrow.up.right")
                }
                Spacer()
                Button(role: .destructive) { store.remove(token) } label: {
                    Label("Remove", systemImage: "trash")
                }
                .tint(Palette.down)
            }
            .buttonStyle(.bordered)
            .buttonBorderShape(.capsule)
            .controlSize(.small)
            .font(.system(size: 11, weight: .medium))
        }
        .padding(.bottom, 12)
    }

    @ViewBuilder private var menuItems: some View {
        Button(token.pinned ? "Unpin from Menu Bar" : "Pin to Menu Bar") { store.togglePin(token) }
        Button("Open on CoinMarketCap") { openOnCMC() }
        Button("Copy Price") {
            NSPasteboard.general.clearContents()
            NSPasteboard.general.setString(Fmt.price(price, currency: store.currency), forType: .string)
        }
        Divider()
        Button("Move Up") { store.move(token, by: -1) }
        Button("Move Down") { store.move(token, by: 1) }
        Divider()
        Button("Remove \(token.symbol)", role: .destructive) { store.remove(token) }
    }

    private func openOnCMC() {
        let slug = token.slug ?? token.name.lowercased().replacingOccurrences(of: " ", with: "-")
        if let url = URL(string: "https://coinmarketcap.com/currencies/\(slug)/") {
            NSWorkspace.shared.open(url)
        }
    }
}

// MARK: - Pieces

struct ChangePill: View {
    let value: Double?

    var body: some View {
        let color = Palette.trend(value)
        HStack(spacing: 2) {
            if let value, value != 0 {
                Image(systemName: value > 0 ? "arrow.up.right" : "arrow.down.right")
                    .font(.system(size: 8, weight: .heavy))
            }
            Text(value.map { String(format: "%.2f%%", abs($0)) } ?? "—")
                .font(.system(size: 10.5, weight: .semibold))
                .monospacedDigit()
        }
        .foregroundStyle(color)
        .padding(.horizontal, 7)
        .padding(.vertical, 2.5)
        .background(Capsule(style: .continuous).fill(color.opacity(0.15)))
        .fixedSize()
    }
}

private struct PinButton: View {
    let pinned: Bool
    let visible: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: pinned ? "pin.fill" : "pin")
                .font(.system(size: 11, weight: .semibold))
                .rotationEffect(.degrees(45))
                .foregroundStyle(pinned ? Color.accentColor : Color.secondary)
                .contentTransition(.symbolEffect(.replace))
                .frame(width: 20, height: 20)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .opacity(visible ? 1 : 0)
        .animation(.easeOut(duration: 0.15), value: visible)
        .help(pinned ? "Unpin from menu bar" : "Pin to menu bar")
    }
}

private struct Stat: View {
    let label: String
    let value: String
    var color: Color = .primary

    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(label)
                .font(.system(size: 9.5, weight: .semibold))
                .foregroundStyle(.secondary)
                .textCase(.uppercase)
            Text(value)
                .font(.system(size: 12, weight: .semibold))
                .monospacedDigit()
                .foregroundStyle(color)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
        }
        .padding(.horizontal, 9)
        .padding(.vertical, 7)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(Color.primary.opacity(0.05)))
    }
}

struct Sparkline: View {
    let values: [Double]
    let color: Color

    var body: some View {
        GeometryReader { geo in
            if values.count > 1, let lo = values.min(), let hi = values.max() {
                let range = max(hi - lo, abs(hi) * 0.0005, .ulpOfOne)
                let points = values.enumerated().map { i, v in
                    CGPoint(x: geo.size.width * CGFloat(i) / CGFloat(values.count - 1),
                            y: geo.size.height * (1 - CGFloat((v - lo) / range)) * 0.9 + geo.size.height * 0.05)
                }
                ZStack {
                    Path { p in
                        p.move(to: CGPoint(x: points[0].x, y: geo.size.height))
                        points.forEach { p.addLine(to: $0) }
                        p.addLine(to: CGPoint(x: points[points.count - 1].x, y: geo.size.height))
                        p.closeSubpath()
                    }
                    .fill(LinearGradient(colors: [color.opacity(0.22), color.opacity(0)], startPoint: .top, endPoint: .bottom))
                    Path { p in p.addLines(points) }
                        .stroke(color, style: StrokeStyle(lineWidth: 1.5, lineCap: .round, lineJoin: .round))
                }
            } else {
                Path { p in
                    p.move(to: CGPoint(x: 0, y: geo.size.height / 2))
                    p.addLine(to: CGPoint(x: geo.size.width, y: geo.size.height / 2))
                }
                .stroke(Color.secondary.opacity(0.3), style: StrokeStyle(lineWidth: 1, dash: [2, 3]))
            }
        }
        .help("Price trend since CoinPulse started")
    }
}
