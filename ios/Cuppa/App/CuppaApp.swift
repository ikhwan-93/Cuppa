import SwiftUI

@main struct CuppaApp: App {
    var body: some Scene { WindowGroup { RootView() } }
}

struct RootView: View {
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
                ContentUnavailableView("No custom recipes yet", systemImage: "books.vertical")
                    .navigationTitle("My recipes")
            }.tabItem { Label("My recipes", systemImage: "books.vertical") }
            NavigationStack {
                Form { Picker("Appearance", selection: $theme) {
                    ForEach(["System", "Light", "Dark"], id: \.self) { Text($0) }
                } }.navigationTitle("Settings")
            }.tabItem { Label("Settings", systemImage: "gearshape") }
        }
        .preferredColorScheme(theme == "Light" ? .light : theme == "Dark" ? .dark : nil)
        .task {
            guard catalog == nil, !failed else { return }
            do { catalog = try await Task.detached { try Catalog.bundled() }.value }
            catch { failed = true }
        }
    }
}
