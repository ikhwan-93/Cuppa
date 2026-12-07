import SwiftUI

struct RecipeDetail: View {
    @State private var duplicating = false
    @Environment(BrewStore.self) private var brew
    @State private var replacingBrew = false
    let recipe: Recipe
    @State private var dose: Int
    init(recipe: Recipe) {
        self.recipe = recipe
        _dose = State(initialValue: Int((recipe.doseGrams * 10).rounded()))
    }
    private var method: Method { recipe.method }
    private func scaled(_ grams: Double) -> Int {
        Int(Scaling.quantity(baseTenths: Int64((grams * 10).rounded()), doseTenths: Int64(dose), baseDoseTenths: Int64((recipe.doseGrams * 10).rounded())))
    }
    private func decimal(_ tenths: Int) -> String {
        tenths % 10 == 0 ? String(tenths / 10) : "\(tenths / 10).\(tenths % 10)"
    }
    @ViewBuilder private func figure(_ title: String, _ value: Double?, _ unit: String, scales: Bool = true) -> some View {
        if let value {
            LabeledContent(title) {
                Text(scales ? decimal(scaled(value)) : String(Int(value))).font(.custom("IBMPlexMono-Medium", size: 16, relativeTo: .body)).monospacedDigit()
                Text(unit)
            }
        }
    }
    private var calculator: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("At a glance").font(.title2)
            Stepper("Coffee dose: \(decimal(dose)) g", value: $dose, in: 50...(recipe.category == .espresso ? 300 : 1000), step: 5)
            Button("Reset dose") { dose = Int((recipe.doseGrams * 10).rounded()) }
            figure("Hot water", method.hotWaterGrams, "g")
            figure("Shot yield", method.yieldGrams, "g")
            figure("Ice", method.iceGrams, "g")
            figure("Milk", method.milkMl, "mL")
            figure("Condensed milk", method.condensedMilkGrams, "g")
            figure("Dilution water", method.dilutionWaterMl, "mL")
            figure("Tonic", method.tonicMl, "mL")
            figure("Water temperature", Double(method.waterTempCelsius), "°C", scales: false)
            figure("Milk temperature", method.milkTempCelsius.map(Double.init), "°C", scales: false)
            figure("Shot target", method.shotTargetSeconds.map(Double.init), "s", scales: false)
            figure("Duration", method.durationSeconds.map(Double.init), "s", scales: false)
            if let grind = method.grind { LabeledContent("Grind", value: grind) }
            if let brewer = method.brewer { LabeledContent("Brewer", value: brewer.uppercased()) }
        }
    }
    private var directions: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Preparation").font(.title2)
            ForEach(recipe.preparation, id: \.self) { Text($0) }
            if let stages = method.stages {
                Text("Schedule").font(.title2)
                ForEach(stages.indices, id: \.self) { i in
                    let stage = stages[i]
                    Text(String(format: "%d:%02d", stage.atSeconds / 60, stage.atSeconds % 60) + " · " + stage.label).font(.headline)
                    Text(stage.instruction)
                    if let target = stage.cumulativeWaterGrams {
                        let previous = stages.prefix(i).compactMap(\.cumulativeWaterGrams).last ?? 0
                        Text("This pour: \(decimal(scaled(target) - scaled(previous))) g · Total: \(decimal(scaled(target))) g")
                    }
                }
            }
            Text("Assembly").font(.title2)
            ForEach(recipe.assembly, id: \.self) { Text($0) }
            if let provenance = recipe.provenance {
              DisclosureGroup("Sources and attribution") {
                Text(provenance.kind.replacingOccurrences(of: "-", with: " ").capitalized)
                Text(provenance.note)
                ForEach(provenance.sources, id: \.url) { source in
                    if let url = source.checkedURL { Link(source.title + " · " + source.publisher, destination: url) }
                }
              }
            }
        }
    }
    var body: some View {
        GeometryReader { geometry in
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    Text(recipe.category.label + " · " + recipe.temperature.rawValue.capitalized).font(.caption)
                    Text(recipe.title).font(.custom("PlayfairDisplay-SemiBold", size: 32, relativeTo: .largeTitle)).accessibilityAddTraits(.isHeader)
                    Text(recipe.summary)
                    if geometry.size.width >= 960 {
                        HStack(alignment: .top, spacing: 24) {
                            calculator.frame(width: (min(geometry.size.width, 1280) - 72) * 7 / 12)
                            directions
                        }
                    } else { calculator; Divider(); directions }
                }.padding(24).frame(maxWidth: 1280, alignment: .leading)
            }
        }.navigationTitle("Recipe").navigationBarTitleDisplayMode(.inline)
            .toolbar { Button("Duplicate") { duplicating = true } }
            .sheet(isPresented: $duplicating) { RecipeEditor(recipe: recipe, duplicate: true) }
            .safeAreaInset(edge: .bottom) {
                Button("Start guided brew") {
                    if brew.active { replacingBrew = true } else { brew.prepare(recipe, dose: dose) }
                }.padding()
            }
            .confirmationDialog("A brew is already active", isPresented: $replacingBrew) {
                Button("Return to brew") { brew.presented = true }
                Button("Discard and start new", role: .destructive) { brew.reset(); brew.prepare(recipe, dose: dose) }
            }
    }
}
