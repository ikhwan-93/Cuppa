import SwiftUI
import UniformTypeIdentifiers
import UserNotifications

struct BackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var data: Data
    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws { data = configuration.file.regularFileContents ?? Data() }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }
}

struct SettingsView: View {
    @Environment(LibraryStore.self) private var library
    @Environment(BrewStore.self) private var brew
    @Environment(AccountStore.self) private var account
    @AppStorage("cuppa.backgroundCues.v1") private var backgroundCues = false
    @AppStorage("cuppa.sound.v1") private var sound = true
    @AppStorage("cuppa.haptics.v1") private var haptics = true
    @State private var exporting = false
    @State private var document: BackupDocument?
    @State private var error: String?
    /// Kept apart from `error`, which reports import and export failures: a
    /// denied notification permission is about the cue toggles, and it must
    /// clear when the toggle changes rather than lingering until the next
    /// successful import.
    @State private var cueNotice: String?
    @State private var importing = false
    @State private var preview: Backup?
    @State private var previewRevision = 0
    @State private var previewText = ""
    @State private var confirmingImport = false
    @State private var reading = false
    @State private var email = ""
    @State private var password = ""
    @State private var accountMessage: String?
    @State private var signingOut = false
    /// Plays the pour cue once so the volume can be checked without starting a
    /// brew. It goes through the same path as a live cue.
    ///
    /// The object is held for the whole cue: `BrewFeedback` owns the only strong
    /// reference to its `AVAudioPlayer`, so a temporary would be deallocated as
    /// soon as this function returned and the sound would stop mid-file — the
    /// haptic fired and the button felt like it worked, but nothing was heard.
    @State private var previewFeedback = BrewFeedback()
    private func previewCue() {
        previewFeedback.play(finished: false)
    }
    var body: some View {
        Form {
            if account.configured { accountSection }
            Section("Backup") {
                Button("Import backup") { importing = true }.disabled(!library.available || reading)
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
                Toggle("Sound", isOn: $sound)
                Toggle("Haptics", isOn: $haptics)
                Button("Preview cue") { previewCue() }
                    .disabled(!sound && !haptics)
                    // With Sound off the button only vibrates, which otherwise
                    // reads as a broken speaker rather than a chosen setting.
                    .accessibilityHint(sound ? "Plays the pour cue" : "Vibrates only, sound is off")
                Toggle("Background notifications", isOn: $backgroundCues)
                    .onChange(of: backgroundCues) { _, enabled in
                        cueNotice = nil
                        Task {
                            if enabled {
                                let granted = (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])) ?? false
                                if !granted { backgroundCues = false; cueNotice = "Notifications denied. Enable notifications in iOS Settings for background cues." }
                            }
                            brew.reconcileNotifications()
                        }
                    }
                Link("Open iOS Settings", destination: URL(string: UIApplication.openSettingsURLString)!)
                Text("Cues sound and vibrate while the app is open. Background notifications may be delayed or silenced, so keep your scale in view.")
                if let cueNotice { Text(cueNotice).foregroundStyle(.red) }
            }
            if let error { Text(error).foregroundStyle(.red) }
        }
        .navigationTitle("Settings")
        .scrollContentBackground(.hidden)
        .cuppaBackdrop()
        .onChange(of: sound) { brew.reconcileNotifications() }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.json]) { result in
            guard case .success(let url) = result else { return }
            reading = true
            Task {
                do {
                    let backup = try await Task.detached { try BackupImport.decode(BackupImport.read(url)) }.value
                    preview = backup
                    previewRevision = library.revision
                    let current = Dictionary(uniqueKeysWithValues: library.recipes.map { ($0.id, $0) })
                    let added = backup.recipes.filter { current[$0.id] == nil }.count
                    let replaced = backup.recipes.filter { incoming in
                        guard let local = current[incoming.id] else { return false }
                        return (incoming.updatedAt ?? "") > (local.updatedAt ?? "")
                    }.count
                    let known = Set((try? Catalog.bundled())?.map(\.id) ?? []).union(current.keys).union(backup.recipes.map(\.id))
                    let favoritesAdded = Set(backup.favoriteIds).intersection(known).subtracting(library.favorites).count
                    let skipped = Set(backup.favoriteIds).subtracting(known).count
                    previewText = "Add \(added), replace \(replaced), keep local \(backup.recipes.count - added - replaced). Add \(favoritesAdded) favorites; skip \(skipped) unknown favorites."
                    confirmingImport = true
                } catch { self.error = error.localizedDescription }
                reading = false
            }
        }
        .confirmationDialog("Merge backup?", isPresented: $confirmingImport) {
            Button("Merge") {
                guard let preview else { return }
                do {
                    let stock = Set((try? Catalog.bundled())?.map(\.id) ?? [])
                    try library.merge(preview, expectedRevision: previewRevision, stockIDs: stock)
                    self.preview = nil
                } catch { self.error = error.localizedDescription }
            }
            Button("Cancel", role: .cancel) { preview = nil }
        } message: { Text(previewText) }
        .fileExporter(isPresented: $exporting, document: document, contentType: .json,
                      defaultFilename: "cuppa-backup-" + String(ISO8601DateFormatter().string(from: Date()).prefix(10))) { result in
            if case .failure = result { error = "Couldn't export backup. Your library is unchanged." }
        }
        .confirmationDialog("Sign out?", isPresented: $signingOut) {
            Button("Sign out", role: .destructive) {
                Task { await account.signOut(); password = ""; accountMessage = nil }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Your recipes stay on this device. Sign in again to send new changes to the account.")
        }
        .task {
            guard account.signedIn else { return }
            if account.curatedIds.isEmpty {
                account.curatedIds = (try? await Task.detached { try Catalog.bundled() }.value)?.map(\.id) ?? []
            }
            await account.refresh(library: library)
        }
    }

    /// Signed out: the two fields and the two buttons. Signed in: the address,
    /// the last sync in one line, and sign out. A refusal replaces the status
    /// line rather than appearing in an alert, so the reason stays on screen.
    @MainActor @ViewBuilder private var accountSection: some View {
        Section("Account") {
            if account.signedIn {
                LabeledContent("Signed in as", value: account.session?.email ?? "")
                Text(accountMessage ?? account.statusText).font(.footnote).foregroundStyle(.secondary)
                Button("Sync now") {
                    accountMessage = nil
                    Task { await account.refresh(library: library) }
                }.disabled(account.busy)
                Button("Sign out", role: .destructive) { signingOut = true }.disabled(account.busy)
            } else {
                TextField("Email", text: $email)
                    .textContentType(.username)
                    .keyboardType(.emailAddress)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                SecureField("Password (at least 8 characters)", text: $password)
                    .textContentType(.password)
                HStack {
                    Button("Sign in") { submit(signUp: false) }.disabled(account.busy)
                    Spacer()
                    Button("Create account") { submit(signUp: true) }.disabled(account.busy)
                }
                Text(accountMessage ?? account.statusText).font(.footnote).foregroundStyle(.secondary)
                Text("An account copies your custom recipes and favorites to the server so your devices agree. Nothing is shared with anyone else.")
                    .font(.footnote).foregroundStyle(.secondary)
            }
        }
    }

    @MainActor private func submit(signUp: Bool) {
        accountMessage = nil
        Task {
            let outcome = signUp
                ? await account.signUp(email: email, password: password, library: library)
                : await account.signIn(email: email, password: password, library: library)
            if case .signedIn = outcome { password = "" } else { accountMessage = SupabaseAuth.sentence(outcome) }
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
