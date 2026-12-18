import SwiftUI
import Observation

@main struct CuppaApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    var body: some Scene { WindowGroup { RootView() } }
}

/// Tracks whether a pushed screen (recipe detail) is on top so the floating
/// pill can step aside and a screen's own bottom action stays reachable.
@MainActor @Observable final class NavChrome {
    var detailOpen = false
}

struct RootView: View {
    @State private var library = LibraryStore()
    @State private var account = AccountStore()
    @State private var brew = BrewStore()
    @State private var chrome = NavChrome()
    @Environment(\.scenePhase) private var scenePhase
    @State private var catalog: [Recipe]?
    @State private var failed = false
    /// Why the catalog failed to open. A bare "Catalog unavailable" gave the
    /// user nothing to act on when the bundled file was rejected.
    @State private var catalogError = ""
    @State private var tab = 0

    private let tabs = [
        CuppaTab(id: 0, title: "Explore", systemName: "safari"),
        CuppaTab(id: 1, title: "My Recipes", systemName: "bookmark"),
        CuppaTab(id: 2, title: "Settings", systemName: "gearshape"),
    ]

    var body: some View {
        ZStack(alignment: .bottom) {
            CanvasBackdrop()

            selectedTab
                .background(Color.clear)
                .safeAreaInset(edge: .bottom, spacing: 0) {
                    Color.clear.frame(height: chrome.detailOpen ? 0 : (brew.active ? 130 : 82))
                }

            if !chrome.detailOpen {
                VStack(spacing: 8) {
                    if brew.active {
                        Button {
                            brew.presented = true
                        } label: {
                            Label("Return to brew", systemImage: "timer")
                                .font(.custom("Manrope-SemiBold", size: 13, relativeTo: .subheadline))
                                .foregroundStyle(CuppaPalette.ink)
                                .padding(.horizontal, 18)
                                .padding(.vertical, 10)
                                .cuppaGlass(.pill)
                        }
                        .buttonStyle(CuppaPressStyle())
                    }
                    CuppaPillNav(tabs: tabs, selection: $tab)
                }
                // The sample's pill is ~76% of the screen, centred, not a
                // full-width bar: 42 units of inset at 360 wide gives 276.
                .padding(.horizontal, CuppaLayout.navInset)
                .padding(.bottom, 8)
                .transition(.opacity.combined(with: .move(edge: .bottom)))
            }
        }
        .animation(.easeOut(duration: 0.18), value: chrome.detailOpen)
        .tint(CuppaPalette.accentInk)
        .environment(library)
        .environment(brew)
        .environment(account)
        .environment(chrome)
        .preferredColorScheme(.dark)
        .sheet(isPresented: $brew.presented) {
            BrewView().environment(brew).presentationBackground(CuppaPalette.canvas)
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { brew.reconcile(); brew.reconcileNotifications(); Task { await account.refresh(library: library) } }
            else { brew.persist() }
        }
        // The brew clock ticks from the app root, not from the brew sheet. The
        // sheet can be dismissed mid-brew — "Return to brew" exists for exactly
        // that — and a ticker owned by the sheet stopped with it: the clock
        // froze, the finish cue never sounded and the session never completed.
        // The root lives for the whole app lifetime, so a running brew keeps
        // time wherever the user has wandered to.
        .task {
            while !Task.isCancelled {
                brew.reconcile(cues: true)
                do { try await Task.sleep(for: .seconds(1)) } catch { return }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: .init("CuppaOpenBrew"))) { notification in
            guard let identifier = notification.object as? String else { return }
            brew.openFromNotification(identifier: identifier)
        }
        .alert("Saved data", isPresented: Binding(get: { library.errorMessage != nil }, set: { if !$0 { library.errorMessage = nil } })) {
            Button("OK") { library.errorMessage = nil }
        } message: { Text(library.errorMessage ?? "") }
        .task {
            guard catalog == nil, !failed else { return }
            do {
                let opened = try await Task.detached { try Catalog.bundled() }.value
                catalog = opened
                account.curatedIds = opened.map(\.id)
            }
            catch { failed = true; catalogError = error.localizedDescription }
            await account.refresh(library: library)
        }
    }

    @ViewBuilder private var selectedTab: some View {
        switch tab {
        case 1:
            NavigationStack {
                LibraryView()
                    .toolbarBackground(.hidden, for: .navigationBar)
            }
        case 2:
            NavigationStack {
                SettingsView()
                    .toolbarBackground(.hidden, for: .navigationBar)
            }
        default:
            NavigationStack {
                Group {
                    if let catalog { Explorer(recipes: catalog, onAddRecipe: { tab = 1 }) }
                    else if failed {
                        ContentUnavailableView("Catalog unavailable", systemImage: "book.closed",
                                               description: Text(catalogError))
                            .foregroundStyle(CuppaPalette.secondaryInk)
                            .cuppaBackdrop()
                    }
                    else {
                        ProgressView("Opening catalog")
                            .foregroundStyle(CuppaPalette.secondaryInk)
                            .tint(CuppaPalette.accentInk)
                            .cuppaBackdrop()
                    }
                }
                .toolbarBackground(.hidden, for: .navigationBar)
            }
        }
    }
}
