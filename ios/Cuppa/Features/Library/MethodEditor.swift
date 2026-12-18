import SwiftUI

struct MethodDraft: Equatable {
    var values: [String: String] = [:]
    init(_ method: Method) {
        if let data = try? JSONEncoder().encode(method), let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            for (key, value) in object where key != "stages" { values[key] = String(describing: value) }
        }
    }
    func apply(to recipe: inout Recipe) throws {
        let keys = recipe.category == .pourOver
            ? ["waterTempCelsius", "brewer", "grind", "durationSeconds"]
            : ["waterTempCelsius", "yieldGrams", "shotTargetSeconds", "milkMl", "milkTempCelsius", "condensedMilkGrams", "tonicMl", "dilutionWaterMl", "cocoaGrams", "sugarGrams", "syrupMl", "caramelMl"]
        var object: [String: Any] = [:]
        for key in keys + (recipe.temperature == .iced ? ["iceGrams"] : []) {
            if key == "milkTempCelsius" && recipe.temperature != .hot { continue }
            if key == "tonicMl" && recipe.temperature != .iced { continue }
            let text = (values[key] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if text.isEmpty { continue }
            if ["brewer", "grind"].contains(key) { object[key] = text; continue }
            guard text.range(of: "^[0-9]+(?:[.,][0-9])?$", options: .regularExpression) != nil,
                  let value = Double(text.replacingOccurrences(of: ",", with: ".")) else { throw ValidationError(code: "invalid_field", path: key) }
            object[key] = value
        }
        if recipe.category == .pourOver {
            object["hotWaterGrams"] = recipe.method.hotWaterGrams
            object["stages"] = try JSONSerialization.jsonObject(with: JSONEncoder().encode(recipe.method.stages ?? []))
        } else if let stages = recipe.method.stages, !stages.isEmpty {
            // Switching a recipe from pour-over to espresso mid-edit used to
            // carry its pour steps across, and validation then rejected the whole
            // method with "does not match its category" — shown under an
            // unrelated preparation step. An espresso method has no stages.
            recipe.method.stages = nil
            recipe.method.hotWaterGrams = nil
            recipe.method.brewer = nil
            recipe.method.grind = nil
            recipe.method.durationSeconds = nil
        }
        recipe.method = try JSONDecoder().decode(Method.self, from: JSONSerialization.data(withJSONObject: object))
    }
}

struct MethodEditor: View {
    @Binding var draft: MethodDraft
    let category: Category
    let temperature: Temperature
    var focus: FocusState<RecipeEditor.Field?>.Binding
    var errors: [RecipeEditor.Field: String]
    var clear: (RecipeEditor.Field) -> Void

    private func field(_ title: String, _ key: String, decimal: Bool = true) -> some View {
        let binding = Binding(get: { draft.values[key] ?? "" }, set: { draft.values[key] = $0; clear(.method(key)) })
        return VStack(alignment: .leading) {
            TextField(title, text: binding)
                .keyboardType(decimal ? .decimalPad : .default)
                .focused(focus, equals: .method(key))
            if let error = errors[.method(key)] {
                Text(error).foregroundStyle(.red).fixedSize(horizontal: false, vertical: true)
            }
        }
    }
    var body: some View {
        Section(RecipeCopy.ingredientsHeading) {
            field(RecipeCopy.waterTemperature + " (°C)", "waterTempCelsius", decimal: false)
            if category == .pourOver {
                Picker(RecipeCopy.brewer, selection: Binding(get: { draft.values["brewer"] ?? "v60" }, set: { draft.values["brewer"] = $0 })) {
                    // The detail screen shows these through `CuppaLabel`, so the
                    // editor must too: the two used to disagree, showing
                    // "kalita-wave" here and "Kalita Wave" there.
                    ForEach(["v60", "kalita-wave", "chemex", "other"], id: \.self) { Text(CuppaLabel.brewer($0) ?? $0) }
                }
                Picker(RecipeCopy.grind, selection: Binding(get: { draft.values["grind"] ?? "medium-fine" }, set: { draft.values["grind"] = $0 })) {
                    ForEach(["fine", "medium-fine", "medium", "medium-coarse", "coarse"], id: \.self) { Text(CuppaLabel.grind($0) ?? $0) }
                }
                field(RecipeCopy.duration + " (seconds)", "durationSeconds", decimal: false)
            } else {
                field(RecipeCopy.shotYield + " (g)", "yieldGrams")
                field(RecipeCopy.shotTarget + " (seconds)", "shotTargetSeconds", decimal: false)
                field(RecipeCopy.milk + " (mL, optional)", "milkMl")
                if temperature == .hot { field(RecipeCopy.milkTemperature + " (°C, optional)", "milkTempCelsius", decimal: false) }
                field(RecipeCopy.condensedMilk + " (g, optional)", "condensedMilkGrams")
                field(RecipeCopy.dilutionWater + " (mL, optional)", "dilutionWaterMl")
                if temperature == .iced { field(RecipeCopy.tonic + " (mL, optional)", "tonicMl") }
                field(RecipeCopy.cocoa + " (g, optional)", "cocoaGrams")
                field(RecipeCopy.sugar + " (g, optional)", "sugarGrams")
                field(RecipeCopy.syrup + " (mL, optional)", "syrupMl")
                field(RecipeCopy.caramel + " (mL, optional)", "caramelMl")
            }
            if temperature == .iced { field(RecipeCopy.ice + " (g)", "iceGrams") }
        }
    }
}
