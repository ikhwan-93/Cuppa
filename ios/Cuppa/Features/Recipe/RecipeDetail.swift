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
    private func sectionHeading(_ title: String) -> some View {
        Text(title)
            .font(.title2)
            .dynamicTypeSize(...DynamicTypeSize.accessibility3)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
    }
    /// Value in the mono face plus its unit. Both scale with the text size and
    /// wrap under the label instead of squeezing at large sizes.
    private func measurement(_ text: String, _ unit: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 4) {
            Text(text)
                .font(.custom("IBMPlexMono-Medium", size: 16, relativeTo: .body))
                .monospacedDigit()
            Text(unit)
        }
        .multilineTextAlignment(.trailing)
        .fixedSize(horizontal: false, vertical: true)
    }
    @ViewBuilder private func figure(_ title: String, _ value: Double?, _ unit: String, scales: Bool = true) -> some View {
        if let value {
            LabeledContent(title) {
                measurement(scales ? decimal(scaled(value)) : String(Int(value)), unit)
            }
        }
    }
    private var calculator: some View {
        VStack(alignment: .leading, spacing: 12) {
            sectionHeading(RecipeCopy.quantityHeading)
            Stepper(RecipeCopy.dose(decimal(dose)), value: $dose, in: 50...(recipe.category == .espresso ? 300 : 1000), step: 5)
            Button(RecipeCopy.resetDose) { dose = Int((recipe.doseGrams * 10).rounded()) }
            figure(RecipeCopy.hotWater, method.hotWaterGrams, "g")
            figure(RecipeCopy.shotYield, method.yieldGrams, "g")
            figure(RecipeCopy.ice, method.iceGrams, "g")
            figure(RecipeCopy.milk, method.milkMl, "mL")
            figure(RecipeCopy.condensedMilk, method.condensedMilkGrams, "g")
            figure(RecipeCopy.dilutionWater, method.dilutionWaterMl, "mL")
            figure(RecipeCopy.tonic, method.tonicMl, "mL")
            figure(RecipeCopy.waterTemperature, Double(method.waterTempCelsius), "°C", scales: false)
            figure(RecipeCopy.milkTemperature, method.milkTempCelsius.map(Double.init), "°C", scales: false)
            figure(RecipeCopy.shotTarget, method.shotTargetSeconds.map(Double.init), "s", scales: false)
            figure(RecipeCopy.duration, method.durationSeconds.map(Double.init), "s", scales: false)
            if let grind = method.grind { LabeledContent(RecipeCopy.grind, value: grind) }
            if let brewer = method.brewer { LabeledContent(RecipeCopy.brewer, value: brewer.uppercased()) }
        }
    }
    private func pourLine(_ target: Double, previous: Double) -> String {
        RecipeCopy.thisPour + ": \(decimal(scaled(target) - scaled(previous))) g · "
            + RecipeCopy.totalWater + ": \(decimal(scaled(target))) g"
    }
    private var directions: some View {
        VStack(alignment: .leading, spacing: 12) {
            sectionHeading(RecipeCopy.preparationHeading)
            ForEach(recipe.preparation, id: \.self) { Text($0) }
            if let stages = method.stages {
                sectionHeading(RecipeCopy.scheduleHeading)
                ForEach(stages.indices, id: \.self) { i in
                    let stage = stages[i]
                    Text(String(format: "%d:%02d", stage.atSeconds / 60, stage.atSeconds % 60) + " · " + stage.label)
                        .font(.headline)
                        .fixedSize(horizontal: false, vertical: true)
                        .accessibilityAddTraits(.isHeader)
                    Text(stage.instruction)
                    if let target = stage.cumulativeWaterGrams {
                        let previous = stages.prefix(i).compactMap(\.cumulativeWaterGrams).last ?? 0
                        Text(pourLine(target, previous: previous)).fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
            sectionHeading(RecipeCopy.assemblyHeading)
            ForEach(recipe.assembly, id: \.self) { Text($0) }
            if let provenance = recipe.provenance {
              DisclosureGroup(RecipeCopy.sourcesHeading) {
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
                    Text(recipe.title).font(.custom("PlayfairDisplay-SemiBold", size: 32, relativeTo: .largeTitle))
                        .fixedSize(horizontal: false, vertical: true)
                        .accessibilityAddTraits(.isHeader)
                    Text(recipe.summary)
                    if geometry.size.width >= 960 {
                        HStack(alignment: .top, spacing: 24) {
                            calculator.frame(width: (min(geometry.size.width, 1280) - 72) * 7 / 12)
                            directions
                        }
                    } else { calculator; Divider(); directions }
                }.padding(24).frame(maxWidth: 1280, alignment: .leading)
            }
        }.navigationTitle(RecipeCopy.recipeTitle).navigationBarTitleDisplayMode(.inline)
            .toolbar { Button(RecipeCopy.duplicate) { duplicating = true } }
            .sheet(isPresented: $duplicating) { RecipeEditor(recipe: recipe, duplicate: true) }
            .safeAreaInset(edge: .bottom) {
                Button(RecipeCopy.startBrew) {
                    if brew.active { replacingBrew = true } else { brew.prepare(recipe, dose: dose) }
                }.padding()
            }
            .confirmationDialog("A brew is already active", isPresented: $replacingBrew) {
                Button("Return to brew") { brew.presented = true }
                Button("Discard and start new", role: .destructive) { brew.reset(); brew.prepare(recipe, dose: dose) }
            }
    }
}
