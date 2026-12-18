import SwiftUI

/// The recipe screen, on the same navy glass language as Explore: category
/// and title, then a glass dose card, an "At a glance" card, numbered
/// preparation, one glass card per pour stage (time, label, targets,
/// instruction), assembly and sources. A pinned Start Brew bar owns the
/// bottom while this screen is open; the tab pill steps aside.
struct RecipeDetail: View {
    @State private var duplicating = false
    @Environment(BrewStore.self) private var brew
    @Environment(NavChrome.self) private var chrome
    @Environment(\.dismiss) private var dismiss
    @State private var replacingBrew = false
    let recipe: Recipe
    @State private var dose: Int
    init(recipe: Recipe) {
        self.recipe = recipe
        _dose = State(initialValue: Int((recipe.doseGrams * 10).rounded()))
    }
    private var method: Method { recipe.method }
    private var baseTenths: Int { Int((recipe.doseGrams * 10).rounded()) }
    private var doseChanged: Bool { dose != baseTenths }
    private var doseStep: Int { recipe.category == .espresso ? 5 : 10 }
    private var doseRange: ClosedRange<Int> { 50...(recipe.category == .espresso ? 300 : 1000) }
    private var doseText: String { decimal(dose) }
    private func scaled(_ grams: Double) -> Int {
        Int(Scaling.quantity(baseTenths: Int64((grams * 10).rounded()), doseTenths: Int64(dose), baseDoseTenths: Int64(baseTenths)))
    }
    private func decimal(_ tenths: Int) -> String {
        tenths % 10 == 0 ? String(tenths / 10) : "\(tenths / 10).\(tenths % 10)"
    }
    private func grams(_ value: Double) -> String { decimal(scaled(value)) + " g" }

    private func sectionHeading(_ title: String) -> some View {
        Text(title)
            .cuppaType(CuppaType.section)
            .foregroundStyle(CuppaPalette.ink)
            .dynamicTypeSize(...DynamicTypeSize.accessibility3)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
    }

    private var chip: String {
        [CuppaLabel.brewer(method.brewer), CuppaLabel.grind(method.grind)]
            .compactMap { $0 }
            .joined(separator: " · ")
    }

    // MARK: - Header

    private var heading: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(recipe.category.label + " · " + recipe.temperature.rawValue)
                .cuppaType(CuppaType.meta)
                .foregroundStyle(CuppaPalette.accentInk)
            Text(recipe.title)
                .cuppaType(CuppaType.recipeTitle)
                .foregroundStyle(CuppaPalette.ink)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            Text(recipe.summary)
                .cuppaType(CuppaType.body)
                .foregroundStyle(CuppaPalette.secondaryInk)
                .fixedSize(horizontal: false, vertical: true)
            if !chip.isEmpty {
                Text(chip)
                    .cuppaType(CuppaType.meta)
                    .foregroundStyle(CuppaPalette.secondaryInk)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background {
                        Capsule(style: .continuous)
                            .fill(CuppaPalette.recessed)
                            .overlay {
                                Capsule(style: .continuous)
                                    .strokeBorder(CuppaPalette.controlLine, lineWidth: 1)
                            }
                    }
                    .padding(.top, 2)
            }
        }
    }

    // MARK: - Dose card

    private var doseCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Coffee dose")
                        .cuppaType(CuppaType.meta)
                        .foregroundStyle(CuppaPalette.mutedInk)
                    HStack(alignment: .firstTextBaseline, spacing: 4) {
                        Text(doseText)
                            .cuppaType(CuppaType.figure)
                            .monospacedDigit()
                            .foregroundStyle(CuppaPalette.ink)
                        Text("g")
                            .cuppaType(CuppaType.meta)
                            .foregroundStyle(CuppaPalette.secondaryInk)
                    }
                }
                Spacer(minLength: 8)
                HStack(spacing: 0) {
                    doseButton(systemName: "minus", label: "Decrease dose") {
                        dose = max(doseRange.lowerBound, dose - doseStep)
                    }
                    Rectangle()
                        .fill(CuppaPalette.hairline)
                        .frame(width: 1, height: 24)
                    doseButton(systemName: "plus", label: "Increase dose") {
                        dose = min(doseRange.upperBound, dose + doseStep)
                    }
                }
                .background {
                    Capsule(style: .continuous).fill(CuppaPalette.recessed)
                }
                .overlay {
                    Capsule(style: .continuous).strokeBorder(CuppaPalette.controlLine, lineWidth: 1)
                }
            }
            HStack(spacing: 8) {
                Text("Times, temperatures and grind do not change.")
                    .cuppaType(CuppaType.meta)
                    .foregroundStyle(CuppaPalette.mutedInk)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 4)
                if doseChanged {
                    Button(RecipeCopy.resetDose) {
                        withAnimation(.easeOut(duration: 0.14)) { dose = baseTenths }
                    }
                    .font(.custom("Manrope-SemiBold", size: 12, relativeTo: .caption))
                    .foregroundStyle(CuppaPalette.accentInk)
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cuppaGlass(.raised)
    }

    private func doseButton(systemName: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(CuppaPalette.ink)
                .frame(width: 44, height: 40)
                .contentShape(Rectangle())
        }
        .buttonStyle(CuppaPressStyle(scale: 0.94))
        .accessibilityLabel(label)
    }

    // MARK: - At a glance

    private struct GlanceRow: Identifiable {
        let label: String
        let value: String
        var id: String { label }
    }

    private var glanceRows: [GlanceRow] {
        var rows: [GlanceRow] = []
        if let value = method.hotWaterGrams { rows.append(GlanceRow(label: RecipeCopy.hotWater, value: grams(value))) }
        if let value = method.yieldGrams { rows.append(GlanceRow(label: RecipeCopy.shotYield, value: grams(value))) }
        if let value = method.iceGrams { rows.append(GlanceRow(label: RecipeCopy.ice, value: grams(value))) }
        if let value = method.milkMl { rows.append(GlanceRow(label: RecipeCopy.milk, value: decimal(scaled(value)) + " mL")) }
        if let value = method.condensedMilkGrams { rows.append(GlanceRow(label: RecipeCopy.condensedMilk, value: grams(value))) }
        if let value = method.dilutionWaterMl { rows.append(GlanceRow(label: RecipeCopy.dilutionWater, value: decimal(scaled(value)) + " mL")) }
        if let value = method.tonicMl { rows.append(GlanceRow(label: RecipeCopy.tonic, value: decimal(scaled(value)) + " mL")) }
        if let value = method.cocoaGrams { rows.append(GlanceRow(label: RecipeCopy.cocoa, value: grams(value))) }
        if let value = method.sugarGrams { rows.append(GlanceRow(label: RecipeCopy.sugar, value: grams(value))) }
        if let value = method.syrupMl { rows.append(GlanceRow(label: RecipeCopy.syrup, value: decimal(scaled(value)) + " mL")) }
        if let value = method.caramelMl { rows.append(GlanceRow(label: RecipeCopy.caramel, value: decimal(scaled(value)) + " mL")) }
        rows.append(GlanceRow(label: RecipeCopy.waterTemperature, value: "\(method.waterTempCelsius)°C"))
        if let value = method.milkTempCelsius { rows.append(GlanceRow(label: RecipeCopy.milkTemperature, value: "\(value)°C")) }
        if let value = method.shotTargetSeconds { rows.append(GlanceRow(label: RecipeCopy.shotTarget, value: "\(value) s")) }
        if let value = method.durationSeconds { rows.append(GlanceRow(label: RecipeCopy.duration, value: "\(value) s")) }
        if let value = CuppaLabel.grind(method.grind) { rows.append(GlanceRow(label: RecipeCopy.grind, value: value)) }
        if let value = CuppaLabel.brewer(method.brewer) { rows.append(GlanceRow(label: RecipeCopy.brewer, value: value)) }
        return rows
    }

    private var glanceCard: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionHeading(RecipeCopy.quantityHeading)
                .padding(.bottom, 6)
            ForEach(glanceRows.indices, id: \.self) { index in
                let row = glanceRows[index]
                if index > 0 {
                    Rectangle().fill(CuppaPalette.hairline).frame(height: 1)
                }
                HStack(alignment: .firstTextBaseline, spacing: 12) {
                    Text(row.label)
                        .cuppaType(CuppaType.body)
                        .foregroundStyle(CuppaPalette.secondaryInk)
                    Spacer(minLength: 8)
                    Text(row.value)
                        .font(.custom("Manrope-Medium", size: 16, relativeTo: .body))
                        .monospacedDigit()
                        .foregroundStyle(CuppaPalette.ink)
                        .multilineTextAlignment(.trailing)
                }
                .padding(.vertical, 11)
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cuppaGlass(.surface)
    }

    // MARK: - Preparation & assembly

    private func numberedSteps(_ items: [String], start: Int = 1) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            ForEach(items.indices, id: \.self) { index in
                let item = items[index]
                HStack(alignment: .firstTextBaseline, spacing: 12) {
                    Text("\(index + start)")
                        .font(.custom("Manrope-SemiBold", size: 12, relativeTo: .caption))
                        .monospacedDigit()
                        .foregroundStyle(CuppaPalette.accentInk)
                        .frame(width: 24, height: 24)
                        .background {
                            Circle().fill(CuppaPalette.recessed)
                                .overlay { Circle().strokeBorder(CuppaPalette.hairline, lineWidth: 1) }
                        }
                    Text(item)
                        .cuppaType(CuppaType.body)
                        .foregroundStyle(CuppaPalette.secondaryInk)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
        }
    }

    // MARK: - Schedule

    private var schedule: some View {
        let stages = method.stages ?? []
        return VStack(alignment: .leading, spacing: 10) {
            sectionHeading(RecipeCopy.scheduleHeading)
            Text("Times are when to start the step. Weights are cumulative hot water on a tared scale.")
                .cuppaType(CuppaType.meta)
                .foregroundStyle(CuppaPalette.mutedInk)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.bottom, 4)
            ForEach(stages.indices, id: \.self) { index in
                let stage = stages[index]
                let previous = stages.prefix(index).compactMap(\.cumulativeWaterGrams).last ?? 0
                VStack(alignment: .leading, spacing: 10) {
                    HStack(alignment: .center, spacing: 10) {
                        Text(String(format: "%d:%02d", stage.atSeconds / 60, stage.atSeconds % 60))
                            .font(.custom("Manrope-SemiBold", size: 13, relativeTo: .subheadline))
                            .monospacedDigit()
                            .foregroundStyle(CuppaPalette.accentInk)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background {
                                Capsule(style: .continuous)
                                    .fill(CuppaPalette.accentFill.opacity(0.18))
                                    .overlay {
                                        Capsule(style: .continuous)
                                            .strokeBorder(CuppaPalette.accentFill.opacity(0.45), lineWidth: 1)
                                    }
                            }
                        Text(stage.label)
                            .cuppaType(CuppaType.cardTitle)
                            .foregroundStyle(CuppaPalette.ink)
                            .fixedSize(horizontal: false, vertical: true)
                            .accessibilityAddTraits(.isHeader)
                        Spacer(minLength: 4)
                        Text("\(index + 1)/\(stages.count)")
                            .cuppaType(CuppaType.label)
                            .monospacedDigit()
                            .foregroundStyle(CuppaPalette.mutedInk)
                    }
                    Text(stage.instruction)
                        .cuppaType(CuppaType.body)
                        .foregroundStyle(CuppaPalette.secondaryInk)
                        .fixedSize(horizontal: false, vertical: true)
                    if let target = stage.cumulativeWaterGrams {
                        Rectangle().fill(CuppaPalette.hairline).frame(height: 1)
                        HStack(alignment: .top, spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Scale target")
                                    .cuppaType(CuppaType.label)
                                    .foregroundStyle(CuppaPalette.mutedInk)
                                Text(grams(target))
                                    .font(.custom("Manrope-SemiBold", size: 18, relativeTo: .headline))
                                    .monospacedDigit()
                                    .foregroundStyle(CuppaPalette.ink)
                            }
                            Spacer(minLength: 8)
                            VStack(alignment: .trailing, spacing: 2) {
                                Text("This pour")
                                    .cuppaType(CuppaType.label)
                                    .foregroundStyle(CuppaPalette.mutedInk)
                                Text(grams(target - previous))
                                    .font(.custom("Manrope-SemiBold", size: 18, relativeTo: .headline))
                                    .monospacedDigit()
                                    .foregroundStyle(CuppaPalette.accentInk)
                            }
                        }
                    } else {
                        Text("No water target")
                            .cuppaType(CuppaType.meta)
                            .foregroundStyle(CuppaPalette.mutedInk)
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .cuppaGlass(.raised)
            }
        }
    }

    // MARK: - Body

    private var startBar: some View {
        Button {
            if brew.active { replacingBrew = true } else { brew.prepare(recipe, dose: dose) }
        } label: {
            HStack(spacing: 8) {
                Image(systemName: "play.fill")
                    .font(.system(size: 13, weight: .semibold))
                Text(RecipeCopy.startBrew)
                    .font(.custom("Manrope-SemiBold", size: 15, relativeTo: .body))
            }
            .foregroundStyle(CuppaPalette.onAccent)
            .frame(maxWidth: .infinity, minHeight: 48)
            .background {
                Capsule(style: .continuous)
                    .fill(CuppaPalette.accentFill)
                    .overlay {
                        Capsule(style: .continuous)
                            .strokeBorder(Color.white.opacity(0.35), lineWidth: 1)
                    }
                    .shadow(color: .black.opacity(0.22), radius: 6, y: 2)
            }
            .contentShape(Capsule(style: .continuous))
        }
        .buttonStyle(CuppaPressStyle())
        .padding(.horizontal, CuppaLayout.pageMargin)
        .padding(.top, 10)
        .padding(.bottom, 8)
        .background {
            LinearGradient(
                colors: [CuppaPalette.canvas.opacity(0), CuppaPalette.canvas.opacity(0.92)],
                startPoint: .top, endPoint: .bottom
            )
            .ignoresSafeArea()
        }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                heading
                doseCard
                glanceCard
                preparationSection
                if method.stages?.isEmpty == false { schedule }
                assemblySection
                sourcesSection
            }
            .padding(.horizontal, CuppaLayout.pageMargin)
            .padding(.top, 8)
            .padding(.bottom, 24)
            .frame(maxWidth: 720, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
        .scrollIndicators(.hidden)
        .background { CanvasBackdrop() }
        .navigationTitle(RecipeCopy.recipeTitle)
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(true)
        .toolbarBackground(.hidden, for: .navigationBar)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Text(RecipeCopy.recipeTitle)
                    .cuppaType(CuppaType.cardTitle)
                    .foregroundStyle(CuppaPalette.ink)
            }
            ToolbarItem(placement: .topBarLeading) {
                Button { dismiss() } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(CuppaPalette.ink)
                        .frame(width: 38, height: 38)
                        .background {
                            ZStack {
                                CuppaBlur()
                                Circle().fill(CuppaPalette.surfaceFill)
                            }
                            .clipShape(Circle())
                            .overlay {
                                Circle().strokeBorder(CuppaPalette.controlLine, lineWidth: 1)
                            }
                        }
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(CuppaPressStyle(scale: 0.94))
                .accessibilityLabel("Back")
            }
            ToolbarItem(placement: .topBarTrailing) {
                Button(RecipeCopy.duplicate) { duplicating = true }
                    .font(.custom("Manrope-SemiBold", size: 13, relativeTo: .subheadline))
                    .foregroundStyle(CuppaPalette.accentInk)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background {
                        Capsule(style: .continuous)
                            .fill(CuppaPalette.surfaceFill)
                            .overlay {
                                Capsule(style: .continuous)
                                    .strokeBorder(CuppaPalette.glassLine, lineWidth: 1)
                            }
                    }
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) { startBar }
        .onAppear { chrome.detailOpen = true }
        .onDisappear { chrome.detailOpen = false }
        .sheet(isPresented: $duplicating) { RecipeEditor(recipe: recipe, duplicate: true) }
        .confirmationDialog("A brew is already active", isPresented: $replacingBrew) {
            Button("Return to brew") { brew.presented = true }
            Button("Discard and start new", role: .destructive) { brew.reset(); brew.prepare(recipe, dose: dose) }
        }
    }

    private var preparationSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionHeading(RecipeCopy.preparationHeading)
            numberedSteps(recipe.preparation)
        }
    }

    private var assemblySection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionHeading(RecipeCopy.assemblyHeading)
            numberedSteps(recipe.assembly)
        }
    }

    @ViewBuilder private var sourcesSection: some View {
        if let provenance = recipe.provenance {
            VStack(alignment: .leading, spacing: 10) {
                sectionHeading(RecipeCopy.sourcesHeading)
                Text(provenance.kind.replacingOccurrences(of: "-", with: " ").capitalized)
                    .cuppaType(CuppaType.meta)
                    .foregroundStyle(CuppaPalette.accentInk)
                Text(provenance.note)
                    .cuppaType(CuppaType.body)
                    .foregroundStyle(CuppaPalette.secondaryInk)
                    .fixedSize(horizontal: false, vertical: true)
                ForEach(provenance.sources, id: \.url) { source in
                    if let url = source.checkedURL {
                        Link(destination: url) {
                            HStack(alignment: .firstTextBaseline, spacing: 8) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(source.title)
                                        .font(.custom("Manrope-SemiBold", size: 13, relativeTo: .subheadline))
                                        .foregroundStyle(CuppaPalette.accentInk)
                                    Text(source.publisher)
                                        .cuppaType(CuppaType.meta)
                                        .foregroundStyle(CuppaPalette.mutedInk)
                                }
                                Spacer(minLength: 4)
                                Image(systemName: "arrow.up.right")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(CuppaPalette.accentInk)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background {
                                RoundedRectangle(cornerRadius: CuppaShapes.control, style: .continuous)
                                    .fill(CuppaPalette.recessed)
                            }
                        }
                    }
                }
            }
        }
    }
}
