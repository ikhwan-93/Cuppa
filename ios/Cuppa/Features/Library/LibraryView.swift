import SwiftUI

struct LibraryView: View {
    @Environment(LibraryStore.self) private var library
    @State private var editing: Recipe?
    @State private var deleting: Recipe?
    var body: some View {
        List {
            if library.recipes.isEmpty { Text("No custom recipes yet") }
            ForEach(library.recipes) { recipe in
                NavigationLink { RecipeDetail(recipe: recipe) } label: { Text(recipe.title) }
                    .swipeActions {
                        Button("Delete", role: .destructive) { deleting = recipe }
                        Button("Edit") { editing = recipe }
                    }
            }
        }
        .navigationTitle("My recipes")
        .sheet(item: $editing) { RecipeEditor(recipe: $0, duplicate: false) }
        .confirmationDialog("Delete recipe?", isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } })) {
            Button("Delete", role: .destructive) {
                guard let deleting else { return }
                do { try library.delete(deleting) } catch { library.errorMessage = "Couldn't delete recipe." }
                self.deleting = nil
            }
        } message: { Text("Delete \(deleting?.title ?? "recipe") and its favorite? This cannot be undone.") }
    }
}

struct RecipeEditor: View {
    @Environment(LibraryStore.self) private var library
    @Environment(\.dismiss) private var dismiss
    @State private var draft: Recipe
    @State private var error: String?
    @State private var discard = false
    @State private var dirty = false
    @State private var doseText: String
    private let expectedUpdatedAt: String?

    init(recipe: Recipe, duplicate: Bool) {
        var copy = recipe
        if duplicate {
            copy.id = "custom-" + UUID().uuidString.lowercased()
            copy.createdAt = nil
            copy.updatedAt = nil
            copy.provenance = nil
        }
        expectedUpdatedAt = copy.updatedAt
        _draft = State(initialValue: copy)
        _doseText = State(initialValue: String(copy.doseGrams))
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("Title", text: $draft.title)
                TextField("Summary", text: $draft.summary, axis: .vertical)
                TextField("Coffee dose (g)", text: $doseText).keyboardType(.decimalPad)
                Section("Preparation") {
                    ForEach(draft.preparation.indices, id: \.self) { index in
                        TextField("Instruction", text: $draft.preparation[index], axis: .vertical)
                    }
                }
                Section("Assembly") {
                    ForEach(draft.assembly.indices, id: \.self) { index in
                        TextField("Instruction", text: $draft.assembly[index], axis: .vertical)
                    }
                }
                if let error { Text(error).foregroundStyle(.red) }
            }
            .onChange(of: draft.title) { dirty = true }
            .onChange(of: doseText) { dirty = true }
            .onChange(of: draft.summary) { dirty = true }
            .onChange(of: draft.preparation) { dirty = true }
            .onChange(of: draft.assembly) { dirty = true }
            .navigationTitle(expectedUpdatedAt == nil ? "Duplicate recipe" : "Edit recipe")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { if dirty { discard = true } else { dismiss() } } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let doseInput = doseText.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard doseInput.range(of: "^[0-9]+(?:[.,][0-9])?$", options: .regularExpression) != nil,
                              let dose = Double(doseInput.replacingOccurrences(of: ",", with: ".")),
                              (5...(draft.category == .espresso ? 30.0 : 100.0)).contains(dose) else {
                            error = "Enter coffee dose between 5 and \(draft.category == .espresso ? 30 : 100) g, with at most one decimal place."
                            return
                        }
                        draft.doseGrams = dose
                        guard (1...80).contains(draft.title.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count),
                              (1...180).contains(draft.summary.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count),
                              (draft.preparation + draft.assembly).allSatisfy({ (1...280).contains($0.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count) }) else {
                            error = "Enter a title, summary and nonblank instructions within their length limits."
                            return
                        }
                        do { try library.save(draft, expectedUpdatedAt: expectedUpdatedAt); dismiss() }
                        catch { self.error = error.localizedDescription }
                    }.disabled(!library.available)
                }
            }
            .confirmationDialog("Discard changes?", isPresented: $discard) {
                Button("Discard", role: .destructive) { dismiss() }
            }
        }.interactiveDismissDisabled(dirty)
    }
}
