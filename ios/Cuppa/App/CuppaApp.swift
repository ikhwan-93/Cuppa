import SwiftUI

@main struct CuppaApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    var body: some Scene { WindowGroup { RootView() } }
}

struct RootView: View {
    @State private var library = LibraryStore()
    @State private var account = AccountStore()
    @State private var brew = BrewStore()
    @Environment(\.scenePhase) private var scenePhase
    @State private var catalog: [Recipe]?
    @State private var failed = false
    @AppStorage("cuppa.theme.v1") private var theme = "System"

    var body: some View {
        TabView {
            NavigationStack {
                Group {
                    if let catalog { Explorer(recipes: catalog) }
                    else if failed { ContentUnavailableView("Catalog unavailable", systemImage: "book.closed") }
                    else { ProgressView("Opening catalog") }
                }.navigationTitle("Explore")
            }.tabItem { Label("Explore", systemImage: "book") }
            NavigationStack {
                LibraryView()
            }.tabItem { Label("My recipes", systemImage: "books.vertical") }
            NavigationStack {
                SettingsView()
            }.tabItem { Label("Settings", systemImage: "gearshape") }
        }
        .environment(library)
        .environment(brew)
        .environment(account)
        .safeAreaInset(edge: .bottom) {
            if brew.active { Button("Return to brew") { brew.presented = true }.padding(8) }
        }
        .sheet(isPresented: $brew.presented) { BrewView().environment(brew) }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { brew.reconcile(); brew.reconcileNotifications(); Task { await account.refresh(library: library) } }
            else { brew.persist() }
        }
        .onReceive(NotificationCenter.default.publisher(for: .init("CuppaOpenBrew"))) { notification in
            guard let identifier = notification.object as? String else { return }
            brew.openFromNotification(identifier: identifier)
        }
        .alert("Saved data", isPresented: Binding(get: { library.errorMessage != nil }, set: { if !$0 { library.errorMessage = nil } })) {
            Button("OK") { library.errorMessage = nil }
        } message: { Text(library.errorMessage ?? "") }
        .preferredColorScheme(theme == "Light" ? .light : theme == "Dark" ? .dark : nil)
        .task {
            guard catalog == nil, !failed else { return }
            do {
                let opened = try await Task.detached { try Catalog.bundled() }.value
                catalog = opened
                account.curatedIds = opened.map(\.id)
            }
            catch { failed = true }
            await account.refresh(library: library)
        }
    }
}
