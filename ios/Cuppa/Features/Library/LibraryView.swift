import SwiftUI

struct LibraryView: View {
    @Environment(LibraryStore.self) private var library
    @State private var editing: Recipe?
    @State private var deleting: Recipe?
    @State private var creating = false
    @State private var stockExpanded = true
    @State private var stock: [Recipe] = []
    private var savedStock: [Recipe] { stock.filter { library.favorites.contains($0.id) } }
    var body: some View {
        List {
            Section("My recipes") {
                if library.recipes.isEmpty { Text("No custom recipes yet") }
                ForEach(library.recipes) { recipe in
                    NavigationLink { RecipeDetail(recipe: recipe) } label: { Text(recipe.title) }
                        .contextMenu {
                            Button("Edit") { editing = recipe }
                            Button("Delete", role: .destructive) { deleting = recipe }
                        }
                        .swipeActions {
                            Button("Delete", role: .destructive) { deleting = recipe }
                            Button("Edit") { editing = recipe }
                        }
                }
            }
            if !savedStock.isEmpty {
                Section("Saved from stock") {
                    ForEach(savedStock) { recipe in
                        NavigationLink { RecipeDetail(recipe: recipe) } label: { Text(recipe.title) }
                    }
                }
            }
            if !stock.isEmpty {
                Section(isExpanded: $stockExpanded) {
                    ForEach(stock) { recipe in
                        NavigationLink { RecipeDetail(recipe: recipe) } label: { Text(recipe.title) }
                    }
                } header: {
                    Text("Stock recipes")
                }
            }
        }
        .task {
            guard stock.isEmpty else { return }
            stock = (try? await Task.detached { try Catalog.bundled() }.value)?.sorted { $0.title.localizedStandardCompare($1.title) == .orderedAscending } ?? []
        }
        .navigationTitle("My recipes")
        .toolbar { Button("Add recipe") { creating = true }.disabled(!library.available) }
        .sheet(isPresented: $creating) { RecipeEditor(recipe: RecipeEditor.blank(), duplicate: false) }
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
    static func blank() -> Recipe {
        Recipe(id: "custom-" + UUID().uuidString.lowercased(), title: "", summary: "",
               category: .pourOver, temperature: .hot, doseGrams: 0,
               method: Method(waterTempCelsius: 94, brewer: "v60", grind: "medium-fine", hotWaterGrams: nil, iceGrams: nil, durationSeconds: 180,
                   stages: [Stage(atSeconds: 0, kind: "pour", label: "", instruction: "", cumulativeWaterGrams: nil)],
                   yieldGrams: nil, shotTargetSeconds: nil, milkMl: nil, milkTempCelsius: nil, dilutionWaterMl: nil, condensedMilkGrams: nil, tonicMl: nil),
               preparation: [""], assembly: [""], provenance: nil)
    }
    @Environment(LibraryStore.self) private var library
    @Environment(\.dismiss) private var dismiss
    @State private var draft: Recipe
    @State private var error: String?
    @State private var discard = false
    @State private var dirty = false
    @State private var doseText: String
    @State private var waterText: String
    @State private var stages: [StageDraft]
    @State private var methodDraft: MethodDraft
    private let expectedUpdatedAt: String?

    init(recipe: Recipe, duplicate: Bool = false) {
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
        _waterText = State(initialValue: copy.method.hotWaterGrams.map(String.init(describing:)) ?? "")
        _stages = State(initialValue: (copy.method.stages ?? []).map(StageDraft.init))
        var method = MethodDraft(copy.method)
        if copy.category == .pourOver { method.values["shotTargetSeconds"] = "28" }
        else {
            method.values["brewer"] = "v60"
            method.values["grind"] = "medium-fine"
            method.values["durationSeconds"] = "180"
        }
        _methodDraft = State(initialValue: method)
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("Title", text: $draft.title)
                TextField("Summary", text: $draft.summary, axis: .vertical)
                TextField("Coffee dose (g)", text: $doseText).keyboardType(.decimalPad)
                Picker("Category", selection: $draft.category) {
                    ForEach(Category.allCases, id: \.self) { Text($0.label).tag($0) }
                }
                Picker("Serving", selection: $draft.temperature) {
                    ForEach(Temperature.allCases, id: \.self) { Text($0.rawValue.capitalized).tag($0) }
                }
                MethodEditor(draft: $methodDraft, category: draft.category, temperature: draft.temperature)
                if draft.category == .pourOver {
                    TextField("Hot water (g)", text: $waterText).keyboardType(.decimalPad)
                    StageEditor(stages: $stages)
                }
                Section("Preparation") {
                    ForEach(draft.preparation.indices, id: \.self) { index in
                        TextField("Instruction", text: $draft.preparation[index], axis: .vertical)
                    }
                    Button("Add preparation step") { draft.preparation.append("") }.disabled(draft.preparation.count >= 12)
                    Button("Remove last preparation step") { draft.preparation.removeLast() }.disabled(draft.preparation.count <= 1)
                }
                Section("Assembly") {
                    ForEach(draft.assembly.indices, id: \.self) { index in
                        TextField("Instruction", text: $draft.assembly[index], axis: .vertical)
                    }
                    Button("Add assembly step") { draft.assembly.append("") }.disabled(draft.assembly.count >= 12)
                    Button("Remove last assembly step") { draft.assembly.removeLast() }.disabled(draft.assembly.count <= 1)
                }
                if let error { Text(error).foregroundStyle(.red) }
            }
            .onChange(of: draft.title) { dirty = true }
            .onChange(of: doseText) { dirty = true }
            .onChange(of: waterText) { dirty = true }
            .onChange(of: stages) { dirty = true }
            .onChange(of: methodDraft) { dirty = true }
            .onChange(of: draft.category) { dirty = true }
            .onChange(of: draft.temperature) { dirty = true }
            .onChange(of: draft.summary) { dirty = true }
            .onChange(of: draft.preparation) { dirty = true }
            .onChange(of: draft.assembly) { dirty = true }
            .navigationTitle(expectedUpdatedAt == nil ? "New recipe" : "Edit recipe")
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
                        if draft.category == .pourOver {
                            guard let water = Double(waterText.replacingOccurrences(of: ",", with: ".")), (10...2000).contains(water) else {
                                error = "Enter hot water between 10 and 2000 g."
                                return
                            }
                            do { draft.method.stages = try stages.map { try $0.decoded() } }
                            catch { self.error = error.localizedDescription; return }
                            draft.method.hotWaterGrams = water
                        }
                        guard (1...80).contains(draft.title.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count),
                              (1...180).contains(draft.summary.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count),
                              (draft.preparation + draft.assembly).allSatisfy({ (1...280).contains($0.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count) }) else {
                            error = "Enter a title, summary and nonblank instructions within their length limits."
                            return
                        }
                        do {
                            try methodDraft.apply(to: &draft)
                            try library.save(draft, expectedUpdatedAt: expectedUpdatedAt)
                            dismiss()
                        }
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
