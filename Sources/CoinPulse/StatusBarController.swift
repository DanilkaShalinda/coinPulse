import AppKit
import Combine
import SwiftUI

/// UI state shared by the menu bar capsule and the popover.
@MainActor
final class MenuBarUI: ObservableObject {
    @Published var expanded = false
    @Published var showingSettings = false
    /// While the panel is open macOS draws its own highlight around the item — hide ours then.
    @Published var panelOpen = false
}

/// Hosting view that lets clicks fall through to the status bar button underneath.
final class PassthroughHostingView: NSHostingView<StatusCapsuleView> {
    override func hitTest(_ point: NSPoint) -> NSView? { nil }
}

/// Owns the menu bar item:
///  • hover        → the icon unfolds into a price capsule; folds back `peekSeconds` after the mouse leaves
///  • click        → open / close the details popover (instant)
///  • ⌥ click      → keep the prices visible until ⌥-clicked again
///  • right click  → quick menu (watchlist, settings, quit)
@MainActor
final class StatusBarController: NSObject, NSPopoverDelegate {
    private let store: PriceStore
    private let ui = MenuBarUI()
    private let statusItem = NSStatusBar.system.statusItem(withLength: 28)
    private let popover = NSPopover()
    private var hosting: PassthroughHostingView?
    private var lengthTimer: Timer?
    private var collapseWork: DispatchWorkItem?
    private var hoverWork: DispatchWorkItem?
    private var mouseInside = false
    private var sticky = false
    private var targetLength: CGFloat = 28
    private var bag = Set<AnyCancellable>()

    private static let expandAnimation = Animation.spring(response: 0.42, dampingFraction: 0.84)
    /// Short intent delay so sweeping the mouse across the menu bar doesn't trigger it.
    private static let hoverDelay = 0.15

    init(store: PriceStore) {
        self.store = store
        super.init()
        setUpButton()
        setUpPopover()

        ui.expanded = store.alwaysShowInMenuBar

        // Re-measure the capsule whenever prices, pins or expansion change.
        store.objectWillChange
            .merge(with: ui.objectWillChange)
            .debounce(for: .milliseconds(30), scheduler: RunLoop.main)
            .sink { [weak self] _ in self?.remeasure() }
            .store(in: &bag)

        store.$peekSeconds
            .dropFirst()
            .receive(on: RunLoop.main)
            .sink { [weak self] _ in self?.peekSettingChanged() }
            .store(in: &bag)

        remeasure(animated: false)
    }

    // MARK: Setup

    private func setUpButton() {
        guard let button = statusItem.button else { return }
        button.clipsToBounds = true
        (button.cell as? NSButtonCell)?.highlightsBy = []
        let view = PassthroughHostingView(rootView: StatusCapsuleView(store: store, ui: ui))
        view.sizingOptions = []
        view.frame = NSRect(x: 0, y: 0, width: 28, height: button.bounds.height)
        view.autoresizingMask = [.height]
        button.addSubview(view)
        hosting = view

        // .inVisibleRect keeps the hover area matched to the item as it grows and shrinks.
        button.addTrackingArea(NSTrackingArea(
            rect: .zero,
            options: [.mouseEnteredAndExited, .activeAlways, .inVisibleRect],
            owner: self, userInfo: nil))

        button.target = self
        button.action = #selector(statusItemClicked(_:))
        button.sendAction(on: [.leftMouseUp, .rightMouseUp])
        button.setAccessibilityTitle("CoinPulse")
    }

    private func setUpPopover() {
        let root = MenuContentView()
            .environmentObject(store)
            .environmentObject(ui)
        let controller = NSHostingController(rootView: root)
        controller.sizingOptions = [.preferredContentSize]
        popover.contentViewController = controller
        popover.behavior = .transient
        popover.animates = true
        popover.delegate = self
    }

    // MARK: Hover

    @objc(mouseEntered:) func mouseEntered(_ event: NSEvent) {
        mouseInside = true
        collapseWork?.cancel()
        // Keep the panel's anchor steady while it's open.
        guard !ui.expanded, !popover.isShown else { return }
        hoverWork?.cancel()
        let work = DispatchWorkItem { [weak self] in
            guard let self, self.mouseInside, !self.popover.isShown else { return }
            self.setExpanded(true)
        }
        hoverWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + Self.hoverDelay, execute: work)
    }

    @objc(mouseExited:) func mouseExited(_ event: NSEvent) {
        mouseInside = false
        hoverWork?.cancel()
        scheduleCollapse()
    }

    // MARK: Clicks

    @objc private func statusItemClicked(_ sender: NSStatusBarButton) {
        guard let event = NSApp.currentEvent else { return }

        if event.type == .rightMouseUp || event.modifierFlags.contains(.control) {
            hoverWork?.cancel()
            showQuickMenu()
            return
        }

        if event.modifierFlags.contains(.option) {
            toggleSticky()
            return
        }

        hoverWork?.cancel()
        if popover.isShown { popover.performClose(nil) } else { openPopover(settings: false) }
    }

    /// ⌥-click: keep prices visible until ⌥-clicked again.
    private func toggleSticky() {
        hoverWork?.cancel()
        sticky.toggle()
        if sticky {
            collapseWork?.cancel()
            setExpanded(true)
        } else if !store.alwaysShowInMenuBar {
            setExpanded(false)
        }
    }

    /// Show prices briefly (e.g. after pinning from the right-click menu).
    private func peek() {
        setExpanded(true)
        scheduleCollapse(after: max(3, Double(store.peekSeconds)))
    }

    private var keepsOpen: Bool {
        store.alwaysShowInMenuBar || sticky || popover.isShown || mouseInside
    }

    private func scheduleCollapse(after seconds: Double? = nil) {
        collapseWork?.cancel()
        guard ui.expanded, !keepsOpen else { return }
        let work = DispatchWorkItem { [weak self] in
            guard let self, !self.keepsOpen else { return }
            self.setExpanded(false)
        }
        collapseWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + (seconds ?? Double(store.peekSeconds)), execute: work)
    }

    private func setExpanded(_ value: Bool) {
        guard ui.expanded != value else { return }
        withAnimation(Self.expandAnimation) { ui.expanded = value }
    }

    private func peekSettingChanged() {
        if store.alwaysShowInMenuBar {
            collapseWork?.cancel()
            setExpanded(true)
        } else {
            scheduleCollapse()
        }
    }

    /// The details panel is independent of the capsule — it opens from whatever is in the menu bar.
    func openPopover(settings: Bool) {
        ui.showingSettings = settings
        guard !popover.isShown, let button = statusItem.button else { return }
        collapseWork?.cancel()
        NSApp.activate(ignoringOtherApps: true)
        popover.show(relativeTo: button.bounds, of: button, preferredEdge: .minY)
        popover.contentViewController?.view.window?.makeKey()
        withAnimation(.easeOut(duration: 0.15)) { ui.panelOpen = true }
    }

    func popoverDidClose(_ notification: Notification) {
        withAnimation(.easeOut(duration: 0.15)) { ui.panelOpen = false }
        statusItem.button?.highlight(false)
        scheduleCollapse()
    }

    // MARK: Width

    /// Measures the capsule off-screen at its natural size, then animates the item to fit.
    private func remeasure(animated: Bool = true) {
        let probe = NSHostingView(rootView: CapsuleContent(store: store, expanded: ui.expanded).fixedSize())
        let width = ceil(probe.fittingSize.width) + 2
        setLength(width, animated: animated)
    }

    /// NSStatusItem.length isn't animatable, so step it each frame (ease-out) — the other
    /// menu bar items glide aside as the capsule grows.
    private func setLength(_ target: CGFloat, animated: Bool) {
        guard abs(target - targetLength) > 0.5 || lengthTimer == nil && abs(statusItem.length - target) > 0.5 else { return }
        targetLength = target
        lengthTimer?.invalidate()
        lengthTimer = nil

        let start = statusItem.length
        let delta = target - start
        // Content is laid out at full width (left-aligned); the button clips what isn't revealed yet.
        layoutHosting(width: max(start, target))

        guard animated, abs(delta) > 0.5 else {
            statusItem.length = target
            layoutHosting(width: target)
            return
        }

        let duration: CFTimeInterval = abs(delta) > 16 ? 0.38 : 0.18
        let t0 = CACurrentMediaTime()
        lengthTimer = Timer.scheduledTimer(withTimeInterval: 1.0 / 120.0, repeats: true) { [weak self] timer in
            MainActor.assumeIsolated {
                guard let self else { timer.invalidate(); return }
                let p = min(1, (CACurrentMediaTime() - t0) / duration)
                let eased = 1 - pow(1 - p, 3)
                self.statusItem.length = start + delta * eased
                if self.popover.isShown, let button = self.statusItem.button {
                    self.popover.positioningRect = button.bounds
                }
                if p >= 1 {
                    timer.invalidate()
                    self.lengthTimer = nil
                    self.layoutHosting(width: target)
                }
            }
        }
    }

    private func layoutHosting(width: CGFloat) {
        guard let hosting, let button = statusItem.button else { return }
        hosting.frame = NSRect(x: 0, y: 0, width: width, height: button.bounds.height)
    }

    // MARK: Right-click menu

    private func showQuickMenu() {
        let menu = NSMenu()

        menu.addItem(NSMenuItem.sectionHeader(title: "Watchlist — click to pin"))
        if store.tokens.isEmpty {
            let empty = NSMenuItem(title: "No tokens yet", action: nil, keyEquivalent: "")
            empty.isEnabled = false
            menu.addItem(empty)
        }
        for token in store.tokens {
            let item = NSMenuItem(title: token.symbol, action: #selector(togglePin(_:)), keyEquivalent: "")
            item.target = self
            item.representedObject = token.symbol
            item.attributedTitle = menuTitle(for: token)
            item.state = token.pinned ? .on : .off
            menu.addItem(item)
        }

        menu.addItem(.separator())
        menu.addItem(item("Open CoinPulse", #selector(openFromMenu), "o", symbol: "rectangle.stack"))
        menu.addItem(item("Refresh Now", #selector(refreshNow), "r", symbol: "arrow.clockwise"))
        menu.addItem(item("Settings…", #selector(openSettings), ",", symbol: "gearshape"))

        menu.addItem(.separator())
        let peek = item("Hide Prices After", nil, "", symbol: "timer")
        let sub = NSMenu()
        for seconds in PriceStore.peekOptions {
            let option = item(PriceStore.peekLabel(seconds), #selector(setPeek(_:)), "")
            option.tag = seconds
            option.state = store.peekSeconds == seconds ? .on : .off
            sub.addItem(option)
        }
        peek.submenu = sub
        menu.addItem(peek)
        let login = item("Launch at Login", #selector(toggleLaunchAtLogin), "")
        login.state = store.launchAtLogin ? .on : .off
        menu.addItem(login)

        menu.addItem(.separator())
        menu.addItem(item("Quit CoinPulse", #selector(quit), "q", symbol: "power"))

        if popover.isShown { popover.performClose(nil) }
        menu.addItem(.separator())
        let hint = NSMenuItem(title: "Tip: hover the icon to see prices · ⌥-click to keep them", action: nil, keyEquivalent: "")
        hint.isEnabled = false
        menu.addItem(hint)
        statusItem.menu = menu
        statusItem.button?.performClick(nil)
        statusItem.menu = nil
    }

    private func item(_ title: String, _ action: Selector?, _ key: String, symbol: String? = nil) -> NSMenuItem {
        let item = NSMenuItem(title: title, action: action, keyEquivalent: key)
        item.target = self
        if let symbol { item.image = NSImage(systemSymbolName: symbol, accessibilityDescription: nil) }
        return item
    }

    private func menuTitle(for token: Token) -> NSAttributedString {
        let para = NSMutableParagraphStyle()
        para.tabStops = [NSTextTab(textAlignment: .right, location: 170), NSTextTab(textAlignment: .right, location: 240)]
        let s = NSMutableAttributedString()
        s.append(NSAttributedString(string: token.symbol, attributes: [.font: NSFont.systemFont(ofSize: 13, weight: .semibold)]))
        s.append(NSAttributedString(
            string: "\t" + Fmt.price(store.price(for: token), currency: store.currency),
            attributes: [.font: NSFont.monospacedDigitSystemFont(ofSize: 13, weight: .regular)]))
        if let c = store.change24h(for: token) {
            let color: NSColor = c > 0 ? .systemGreen : (c < 0 ? .systemRed : .secondaryLabelColor)
            s.append(NSAttributedString(
                string: "\t" + (c >= 0 ? "▲" : "▼") + String(format: "%.2f%%", abs(c)),
                attributes: [.font: NSFont.monospacedDigitSystemFont(ofSize: 12, weight: .medium), .foregroundColor: color]))
        }
        s.addAttribute(.paragraphStyle, value: para, range: NSRange(location: 0, length: s.length))
        return s
    }

    @objc private func togglePin(_ sender: NSMenuItem) {
        guard let symbol = sender.representedObject as? String,
              let token = store.tokens.first(where: { $0.symbol == symbol }) else { return }
        store.togglePin(token)
        peek() // show what's pinned now
    }

    @objc private func setPeek(_ sender: NSMenuItem) { store.peekSeconds = sender.tag }
    @objc private func openFromMenu() { openPopover(settings: false) }
    @objc private func openSettings() { openPopover(settings: true) }
    @objc private func refreshNow() { Task { await store.refreshAll() } }
    @objc private func toggleLaunchAtLogin() { store.launchAtLogin.toggle() }
    @objc private func quit() { NSApp.terminate(nil) }
}

// MARK: - Menu bar capsule

/// Live view hosted in the status bar button.
struct StatusCapsuleView: View {
    @ObservedObject var store: PriceStore
    @ObservedObject var ui: MenuBarUI

    var body: some View {
        CapsuleContent(store: store, expanded: ui.expanded, showsBackground: !ui.panelOpen)
            .fixedSize()
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }
}

/// The capsule itself — also rendered off-screen to measure the width the item needs.
struct CapsuleContent: View {
    @ObservedObject var store: PriceStore
    let expanded: Bool
    var showsBackground = true

    /// Pinned tokens, or the first token when nothing is pinned.
    private var shown: [Token] {
        let pinned = store.pinnedTokens
        return Array((pinned.isEmpty ? Array(store.tokens.prefix(1)) : pinned).prefix(3))
    }

    var body: some View {
        HStack(spacing: 7) {
            Image(systemName: "waveform.path.ecg")
                .font(.system(size: 13, weight: .bold))
                .frame(width: 16, height: 18)

            if expanded && !shown.isEmpty {
                HStack(spacing: 9) {
                    ForEach(Array(shown.enumerated()), id: \.element.id) { index, token in
                        if index > 0 {
                            Capsule().fill(Color.primary.opacity(0.25)).frame(width: 1, height: 11)
                        }
                        TickerItem(token: token, store: store)
                    }
                }
                .transition(.asymmetric(
                    insertion: .move(edge: .leading).combined(with: .opacity),
                    removal: .opacity))
            }
        }
        .padding(.horizontal, expanded ? 9 : 6)
        .frame(height: 22)
        .background {
            if expanded && showsBackground {
                Capsule(style: .continuous)
                    .fill(Color.primary.opacity(0.11))
                    .overlay(Capsule(style: .continuous).strokeBorder(Color.primary.opacity(0.14), lineWidth: 0.5))
                    .transition(.opacity)
            }
        }
        .foregroundStyle(.primary)
    }
}

private struct TickerItem: View {
    let token: Token
    @ObservedObject var store: PriceStore

    var body: some View {
        let price = store.price(for: token)
        let change = store.change24h(for: token)
        HStack(spacing: 5) {
            CoinIcon(url: store.logoURL(for: token), symbol: token.symbol, size: 14)
            if store.showSymbolInMenuBar {
                Text(token.symbol)
                    .font(.system(size: 12, weight: .semibold))
            }
            Text(Fmt.price(price, currency: store.currency, compact: true))
                .font(.system(size: 12, weight: .medium))
                .monospacedDigit()
            if store.showChangeInMenuBar, let change {
                // Solid pill: colored text alone gets a soft shadow from the transparent menu bar.
                Text((change >= 0 ? "▲ " : "▼ ") + String(format: "%.1f%%", abs(change)))
                    .font(.system(size: 9.5, weight: .bold))
                    .monospacedDigit()
                    .foregroundStyle(.white)
                    .padding(.horizontal, 5)
                    .frame(height: 15)
                    .background(Capsule(style: .continuous).fill(Palette.trend(change)))
            }
        }
        .lineLimit(1)
        .fixedSize()
    }
}
