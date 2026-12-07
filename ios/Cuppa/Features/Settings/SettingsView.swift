import SwiftUI
import UniformTypeIdentifiers

struct BackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var data: Data
    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws { data = configuration.file.regularFileContents ?? Data() }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }
}

struct SettingsView: View {
    @Environment(LibraryStore.self) private var library
    @AppStorage("cuppa.theme.v1") private var theme = "System"
    @State private var exporting = false
    @State private var document: BackupDocument?
    @State private var error: String?
    var body: some View {
        Form {
            Picker("Appearance", selection: $theme) {
                ForEach(["System", "Light", "Dark"], id: \.self) { Text($0) }
            }
            Section("Backup") {
                Button("Export backup") {
                    do {
                        let encoder = JSONEncoder()
                        encoder.outputFormatting = [.sortedKeys]
                        let formatter = ISO8601DateFormatter()
                        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
                        let stock = Set((try? Catalog.bundled())?.map(\.id) ?? [])
                        let known = stock.union(library.recipes.map(\.id))
                        let backup = Backup(format: "cuppa-backup", schemaVersion: 1,
                            exportedAt: formatter.string(from: Date()),
                            recipes: library.recipes.sorted { $0.id < $1.id },
                            favoriteIds: library.favorites.intersection(known).sorted())
                        let data = try encoder.encode(backup)
                        guard data.count <= 2 * 1024 * 1024 else { throw ValidationError(code: "too_large", path: "") }
                        document = BackupDocument(data: data)
                        exporting = true
                    } catch { self.error = error.localizedDescription }
                }.disabled(!library.available)
                Text("Backups include custom recipes and favorites. Settings and brew sessions are excluded. Nothing is uploaded.")
            }
            Section("Brew cues") {
                Text("This build uses foreground visual guidance. Sound, haptics and background notifications are not yet available.")
            }
            if let error { Text(error).foregroundStyle(.red) }
        }
        .navigationTitle("Settings")
        .fileExporter(isPresented: $exporting, document: document, contentType: .json,
                      defaultFilename: "cuppa-backup-" + String(ISO8601DateFormatter().string(from: Date()).prefix(10))) { result in
            if case .failure = result { error = "Couldn't export backup. Your library is unchanged." }
        }
    }
}

struct Backup: Codable, Sendable {
    let format: String
    let schemaVersion: Int
    let exportedAt: String
    let recipes: [Recipe]
    let favoriteIds: [String]
}
