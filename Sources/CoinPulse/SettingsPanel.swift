import SwiftUI

/// Native grouped form — picks up the system's current (macOS 26+) settings styling.
struct SettingsPanel: View {
    @EnvironmentObject var store: PriceStore
    @State private var newKey = ""
    @State private var saving = false
    @State private var launchAtLogin = false

    var body: some View {
        Form {
            Section {
                Picker("Hide prices after", selection: $store.peekSeconds) {
                    ForEach(PriceStore.peekOptions, id: \.self) { Text(PriceStore.peekLabel($0)).tag($0) }
                }
                Toggle("Show token symbol", isOn: $store.showSymbolInMenuBar)
                Toggle("Show 24h change", isOn: $store.showChangeInMenuBar)
            } header: {
                Text("Menu bar")
            } footer: {
                Text(store.alwaysShowInMenuBar
                     ? "Pinned prices stay visible in the menu bar. Click the icon to open this panel."
                     : "Hover the icon to show pinned prices; they hide \(PriceStore.peekLabel(store.peekSeconds)) after the mouse leaves. Click to open this panel. ⌥-click keeps prices visible.")
            }

            Section {
                LabeledContent("Source") {
                    Label("Binance · live", systemImage: "bolt.fill")
                        .foregroundStyle(Palette.up)
                }
                Picker("Currency", selection: $store.currency) {
                    ForEach(PriceStore.currencies, id: \.self) { Text($0).tag($0) }
                }
                .disabled(!store.hasAPIKey)
            } header: {
                Text("Prices")
            } footer: {
                Text(!store.hasAPIKey
                     ? "Prices are in USDT (≈ USD). Other currencies need a CoinMarketCap key."
                     : (store.usingBinancePrices
                        ? "Prices are in USDT (≈ USD)."
                        : "Non-USD prices come from CoinMarketCap and update every \(store.refreshMinutes) min."))
            }

            Section {
                if store.hasAPIKey {
                    LabeledContent("API key") {
                        HStack(spacing: 8) {
                            Label("Connected", systemImage: "checkmark.seal.fill")
                                .foregroundStyle(Palette.up)
                            Button("Remove") { store.removeAPIKey() }
                                .buttonBorderShape(.capsule)
                                .controlSize(.small)
                        }
                    }
                    Picker("Update details", selection: $store.refreshMinutes) {
                        ForEach(PriceStore.refreshOptions, id: \.self) { m in
                            Text("Every \(m) min").tag(m)
                        }
                    }
                    creditNote
                } else {
                    APIKeyField(key: $newKey, saving: saving) {
                        saving = true
                        Task { _ = await store.saveAPIKey(newKey); saving = false; newKey = "" }
                    }
                    Link("Get a free API key", destination: URL(string: "https://pro.coinmarketcap.com/signup")!)
                }
            } header: {
                Text("CoinMarketCap · optional")
            } footer: {
                if !store.hasAPIKey {
                    Text("Adds market cap, rank, supply, 1h / 7d change, tokens outside Binance and other currencies. Stored in your Keychain.")
                }
            }

            Section {
                Toggle("Launch at login", isOn: $launchAtLogin)
                    .onChange(of: launchAtLogin) { _, v in
                        if store.launchAtLogin != v { store.launchAtLogin = v }
                    }
            } header: {
                Text("General")
            }
        }
        .formStyle(.grouped)
        .toggleStyle(.switch)
        .controlSize(.small)
        .scrollContentBackground(.hidden)
        .frame(height: 470)
        .onAppear { launchAtLogin = store.launchAtLogin }
    }

    private var creditNote: some View {
        let credits = store.estimatedMonthlyCredits()
        let fits = credits <= PriceStore.freePlanCredits
        return Label {
            Text("≈ \(credits.formatted()) of \(PriceStore.freePlanCredits.formatted()) free credits / month")
                .foregroundStyle(.secondary)
        } icon: {
            Image(systemName: fits ? "checkmark.circle.fill" : "exclamationmark.circle.fill")
                .foregroundStyle(fits ? Palette.up : Color.orange)
        }
        .font(.system(size: 11))
    }
}
