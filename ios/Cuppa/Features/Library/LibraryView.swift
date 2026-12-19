import SwiftUI

struct LibraryView: View {
    @Environment(LibraryStore.self) private var library
    @Environment(AccountStore.self) private var account
    @State private var editing: Recipe?
    @State private var deleting: Recipe?
    @State private var creating = false
    @State private var stockExpanded = true
    @State private var stock: [Recipe]
    /// Sections the screen lists, in order. Used by tests to prove stock
    /// recipe detail stays reachable from this tab.
    static func sections(custom: [Recipe], stock: [Recipe], favorites: Set<String>) -> [RecipeListSection] {
        var result = [RecipeListSection(title: RecipeCopy.customHeading, recipes: custom)]
        let saved = stock.filter { favorites.contains($0.id) }
        if !saved.isEmpty { result.append(RecipeListSection(title: RecipeCopy.savedStockHeading, recipes: saved)) }
        if !stock.isEmpty { result.append(RecipeListSection(title: RecipeCopy.stockHeading, recipes: stock)) }
        return result
    }
    init(stock: [Recipe] = []) {
        _stock = State(initialValue: stock)
    }
    var body: some View {
        List {
            Section(RecipeCopy.customHeading) {
                if library.recipes.isEmpty { Text(RecipeCopy.noCustomRecipes) }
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
            let savedStock = stock.filter { library.favorites.contains($0.id) }
            if !savedStock.isEmpty {
                Section(RecipeCopy.savedStockHeading) {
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
                    Text(RecipeCopy.stockHeading)
                }
            }
        }
        .task {
            guard stock.isEmpty else { return }
            stock = (try? await Task.detached { try Catalog.bundled() }.value)?
                .sorted { $0.title.localizedStandardCompare($1.title) == .orderedAscending } ?? []
        }
        .navigationTitle(RecipeCopy.customHeading)
        .scrollContentBackground(.hidden)
        .cuppaBackdrop()
        .toolbar { Button(RecipeCopy.addRecipe) { creating = true }.disabled(!library.available) }
        .sheet(isPresented: $creating) { RecipeEditor(recipe: RecipeEditor.blank(), duplicate: false) }
        .sheet(item: $editing) { RecipeEditor(recipe: $0, duplicate: false) }
        .confirmationDialog(RecipeCopy.deleteRecipeTitle, isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } })) {
            Button(RecipeCopy.deleteRecipe, role: .destructive) {
                guard let deleting else { return }
                do { try library.delete(deleting); account.pushAfterLocalWrite(library: library) } catch { library.errorMessage = RecipeCopy.deleteFailed }
                self.deleting = nil
            }
        } message: { Text(RecipeCopy.deleteRecipeMessage(deleting?.title ?? RecipeCopy.recipeTitle)) }
    }
}

struct RecipeListSection: Identifiable {
    let title: String
    let recipes: [Recipe]
    var id: String { title }
}

struct RecipeEditor: View {
    enum Field: Hashable {
        case title, summary, dose, hotWater
        case preparation(Int), assembly(Int)
        case method(String)
        case stageTime(UUID), stageLabel(UUID), stageInstruction(UUID), stageTarget(UUID)
    }
    static func blank() -> Recipe {
        Recipe(id: "custom-" + UUID().uuidString.lowercased(), title: "", summary: "",
               category: .pourOver, temperature: .hot, doseGrams: 0,
               method: Method(waterTempCelsius: 94, brewer: "v60", grind: "medium-fine", hotWaterGrams: nil, iceGrams: nil, durationSeconds: 180,
                   stages: [Stage(atSeconds: 0, kind: "pour", label: "", instruction: "", cumulativeWaterGrams: nil)],
                   yieldGrams: nil, shotTargetSeconds: nil, milkMl: nil, milkTempCelsius: nil, dilutionWaterMl: nil, condensedMilkGrams: nil, tonicMl: nil, cocoaGrams: nil, sugarGrams: nil, syrupMl: nil, caramelMl: nil),
               preparation: [""], assembly: [""], provenance: nil)
    }
    @Environment(LibraryStore.self) private var library
    @Environment(AccountStore.self) private var account
    @Environment(\.dismiss) private var dismiss
    @State private var draft: Recipe
    /// Field-scoped message. Shown beside its own field and focused on save
    /// so the writer lands on the value that needs fixing.
    @State private var fieldErrors: [Field: String] = [:]
    @State private var saveError: String?
    @FocusState private var focus: Field?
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

    private func message(_ field: Field) -> some View {
        Group {
            if let text = fieldErrors[field] {
                Text(text).foregroundStyle(.red)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityLabel(Text(text))
            }
        }
    }
    private func clear(_ field: Field) {
        if fieldErrors[field] != nil { fieldErrors[field] = nil }
    }
    /// Maps a validation path to the editor field that produced it. Nested
    /// paths (preparation/assembly/stage indexes) point at their own row.
    static func field(for path: String) -> (Field, String)? {
        if path == "/title" { return (.title, "Title must be 1–80 characters.") }
        if path == "/summary" { return (.summary, "Summary must be 1–180 characters.") }
        if path == "/doseGrams" { return (.dose, "Coffee dose is out of range for this category.") }
        if path.hasPrefix("/preparation") { return (.preparation(0), "Enter a preparation step of 1–280 characters.") }
        if path.hasPrefix("/assembly") { return (.assembly(0), "Enter an assembly step of 1–280 characters.") }
        if path.hasPrefix("/method/stages") { return (.preparation(0), "Check each stage time and pour target.") }
        if path == "/method/waterTempCelsius" { return (.method("waterTempCelsius"), "Water temperature must be 75–100 °C (80–100 °C for espresso).") }
        if path.hasPrefix("/method/") && path.count > "/method/".count {
            return (.method(String(path.dropFirst("/method/".count))), "Enter a value in the allowed range with at most one decimal place.")
        }
        if path == "/method" { return (.method("waterTempCelsius"), "This recipe's method does not match its category. Check the category and serving.") }
        return nil
    }

    private func validate() -> Bool {
        fieldErrors.removeAll()
        saveError = nil
        let doseInput = doseText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let dose = DoseField.parse(doseInput),
              (5...(draft.category == .espresso ? 30.0 : 100.0)).contains(dose) else {
            fieldErrors[.dose] = "Enter coffee dose between 5 and \(draft.category == .espresso ? 30 : 100) g, with at most one decimal place."
            focus = .dose
            return false
        }
        draft.doseGrams = dose
        if draft.category == .pourOver {
            guard let water = DoseField.parse(waterText), (10...2000).contains(water) else {
                fieldErrors[.hotWater] = "Enter hot water between 10 and 2000 g."
                focus = .hotWater
                return false
            }
            do { draft.method.stages = try stages.map { try $0.decoded() } }
            catch {
                let validation = error as? ValidationError
                let target = validation.flatMap { Self.field(for: $0.path) }
                    ?? (.preparation(0), "Check each stage time and pour target.")
                fieldErrors[target.0] = target.1
                focus = target.0
                return false
            }
            draft.method.hotWaterGrams = water
        }
        guard (1...80).contains(draft.title.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count) else {
            fieldErrors[.title] = "Enter a title of 1–80 characters."
            focus = .title
            return false
        }
        guard (1...180).contains(draft.summary.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count) else {
            fieldErrors[.summary] = "Enter a summary of 1–180 characters."
            focus = .summary
            return false
        }
        for (index, step) in draft.preparation.enumerated() where !(1...280).contains(step.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count) {
            fieldErrors[.preparation(index)] = "Preparation step \(index + 1) must be 1–280 characters."
            focus = .preparation(index)
            return false
        }
        for (index, step) in draft.assembly.enumerated() where !(1...280).contains(step.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count) {
            fieldErrors[.assembly(index)] = "Assembly step \(index + 1) must be 1–280 characters."
            focus = .assembly(index)
            return false
        }
        return true
    }

    var body: some View {
        NavigationStack {
            Form {
                basics
                MethodEditor(draft: $methodDraft, category: draft.category, temperature: draft.temperature, focus: $focus, errors: fieldErrors, clear: clear)
                pourOverFields
                preparationSection
                assemblySection
                if let saveError { Text(saveError).foregroundStyle(.red) }
            }
            .scrollContentBackground(.hidden)
            .cuppaBackdrop()
            .toolbarBackground(.hidden, for: .navigationBar)
            .onChange(of: draft.title) { dirty = true }
            .onChange(of: doseText) { _, value in
                let clamped = DoseField.clamp(value)
                if clamped != value { doseText = clamped }
                clear(.dose)
                dirty = true
            }
            .onChange(of: waterText) { _, value in
                let clamped = DoseField.clamp(value)
                if clamped != value { waterText = clamped }
                clear(.hotWater)
                dirty = true
            }
            .onChange(of: stages) { dirty = true }
            .onChange(of: methodDraft) { dirty = true }
            .onChange(of: draft.category) { dirty = true }
            .onChange(of: draft.temperature) { dirty = true }
            .onChange(of: draft.summary) { dirty = true }
            .onChange(of: draft.preparation) { dirty = true }
            .onChange(of: draft.assembly) { dirty = true }
            .navigationTitle(expectedUpdatedAt == nil ? "New recipe" : "Edit recipe")
            // A decimal pad has no return key, so the only way out of a numeric
            // field was to tap elsewhere. This puts a Done key on the keyboard.
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Done") { focus = nil }
                }
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { if dirty { discard = true } else { dismiss() } } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        guard validate() else { return }
                        do {
                            try methodDraft.apply(to: &draft)
                            try library.save(draft, expectedUpdatedAt: expectedUpdatedAt)
                            account.pushAfterLocalWrite(library: library)
                            dismiss()
                        } catch {
                            if let validation = error as? ValidationError, let mapped = Self.field(for: validation.path) {
                                fieldErrors[mapped.0] = mapped.1
                                focus = mapped.0
                            } else { saveError = error.localizedDescription }
                        }
                    }.disabled(!library.available)
                }
            }
            .confirmationDialog("Discard changes?", isPresented: $discard) {
                Button("Discard", role: .destructive) { dismiss() }
                // Without an explicit `role: .cancel` iOS renders no way out, so
                // a mis-tap on the toolbar Cancel while dirty destroyed a whole
                // recipe's edits with no second chance.
                Button("Keep editing", role: .cancel) {}
            }
        }.interactiveDismissDisabled(dirty)
    }

    // The Form's contents are split into separate properties so each is
    // type-checked on its own. As one expression the checker could not finish:
    // ~40 rows plus a ~20-modifier chain, every modifier inferred against the
    // accumulated result type.

    @ViewBuilder private var basics: some View {
        TextField("Title", text: $draft.title).focused($focus, equals: .title)
        message(.title)
        TextField("Summary", text: $draft.summary, axis: .vertical).focused($focus, equals: .summary)
        message(.summary)
        TextField("Coffee dose (g)", text: $doseText)
            .keyboardType(.decimalPad)
            .focused($focus, equals: .dose)
        message(.dose)
        Picker("Category", selection: $draft.category) {
            ForEach(Category.allCases, id: \.self) { Text($0.label).tag($0) }
        }
        Picker("Serving", selection: $draft.temperature) {
            ForEach(Temperature.allCases, id: \.self) { Text($0.rawValue.capitalized).tag($0) }
        }
    }

    @ViewBuilder private var pourOverFields: some View {
        if draft.category == .pourOver {
            TextField("Hot water (g)", text: $waterText)
                .keyboardType(.decimalPad)
                .focused($focus, equals: .hotWater)
            message(.hotWater)
            StageEditor(stages: $stages, focus: $focus, errors: fieldErrors)
        }
    }

    @ViewBuilder private var preparationSection: some View {
        Section("Preparation") {
            ForEach(draft.preparation.indices, id: \.self) { index in
                VStack(alignment: .leading) {
                    InstructionRow(text: $draft.preparation[index], focus: $focus, field: .preparation(index))
                    message(.preparation(index))
                }
            }
            Button("Add preparation step") { draft.preparation.append("") }.disabled(draft.preparation.count >= 12)
            Button("Remove last preparation step") { draft.preparation.removeLast() }.disabled(draft.preparation.count <= 1)
        }
    }

    @ViewBuilder private var assemblySection: some View {
        Section("Assembly") {
            ForEach(draft.assembly.indices, id: \.self) { index in
                VStack(alignment: .leading) {
                    InstructionRow(text: $draft.assembly[index], focus: $focus, field: .assembly(index))
                    message(.assembly(index))
                }
            }
            Button("Add assembly step") { draft.assembly.append("") }.disabled(draft.assembly.count >= 12)
            Button("Remove last assembly step") { draft.assembly.removeLast() }.disabled(draft.assembly.count <= 1)
        }
    }
}


/// One instruction step in the recipe editor.
///
/// The inline form - a `TextField` bound into a nested array element, with an
/// `axis:` argument and a `.focused` modifier taking an enum case with an
/// associated value - could not be type-checked in reasonable time. Naming the
/// binding and the focus field gives each modifier a concrete type.
struct InstructionRow: View {
    @Binding var text: String
    @FocusState.Binding var focus: RecipeEditor.Field?
    let field: RecipeEditor.Field

    var body: some View {
        TextField("Instruction", text: $text, axis: .vertical)
            .focused($focus, equals: field)
    }
}
