import SwiftUI

struct BrewView: View {
    @Environment(BrewStore.self) private var brew
    @Environment(\.dismiss) private var dismiss
    @State private var confirmingReset = false
    var body: some View {
        NavigationStack {
            ScrollView {
                if let snapshot = brew.snapshot {
                    VStack(alignment: .leading, spacing: 18) {
                        Text(snapshot.recipe.title)
                            .cuppaType(CuppaType.recipeTitle)
                            .foregroundStyle(CuppaPalette.ink)
                            .fixedSize(horizontal: false, vertical: true)
                        VStack(alignment: .leading, spacing: 4) {
                            TimelineView(.periodic(from: .now, by: 1)) { _ in
                                let clock = String(format: "%02d:%02d", Int(brew.elapsed) / 60, Int(brew.elapsed) % 60)
                                Text(clock)
                                    .font(.custom("Manrope-Medium", size: 64, relativeTo: .largeTitle))
                                    .monospacedDigit()
                                    .foregroundStyle(CuppaPalette.ink)
                                    .fixedSize(horizontal: false, vertical: true)
                                    .accessibilityLabel(RecipeCopy.brewTime(clock))
                            }
                            Text(snapshot.state.capitalized)
                                .cuppaType(CuppaType.label)
                                .tracking(1.2)
                                .foregroundStyle(CuppaPalette.accentInk)
                        }
                        .padding(18)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .cuppaGlass(.featured)

                        if snapshot.state == "finished" {
                            VStack(alignment: .leading, spacing: 12) {
                                Text(snapshot.recipe.category == .espresso ? "Time check — stop at target weight" : "Check drawdown")
                                    .cuppaType(CuppaType.section)
                                    .foregroundStyle(CuppaPalette.ink)
                                ForEach(snapshot.recipe.assembly, id: \.self) { step in
                                    Text(step)
                                        .cuppaType(CuppaType.body)
                                        .foregroundStyle(CuppaPalette.secondaryInk)
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                            }
                            .padding(16)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .cuppaGlass(.surface)
                            Button("Start over") { brew.reset() }
                                .buttonStyle(CuppaBrewButtonStyle())
                        } else {
                            if let stages = snapshot.recipe.method.stages,
                               let stage = stages.last(where: { $0.atSeconds <= brew.displayedSecond }) {
                                VStack(alignment: .leading, spacing: 10) {
                                    Text(stage.label)
                                        .cuppaType(CuppaType.section)
                                        .foregroundStyle(CuppaPalette.ink)
                                    Text(stage.instruction)
                                        .cuppaType(CuppaType.body)
                                        .foregroundStyle(CuppaPalette.secondaryInk)
                                        .fixedSize(horizontal: false, vertical: true)
                                    if let target = stage.cumulativeWaterGrams {
                                        let tenths = Scaling.quantity(baseTenths: Int64((target * 10).rounded()), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded()))
                                        let previous = stages.prefix(while: { $0.atSeconds < stage.atSeconds }).compactMap(\.cumulativeWaterGrams).last ?? 0
                                        let previousTenths = Scaling.quantity(baseTenths: Int64((previous * 10).rounded()), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded()))
                                        HStack(spacing: 12) {
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text("Scale target")
                                                    .cuppaType(CuppaType.label)
                                                    .foregroundStyle(CuppaPalette.mutedInk)
                                                Text(String(format: "%.1f g", Double(tenths) / 10))
                                                    .font(.custom("Manrope-SemiBold", size: 20, relativeTo: .title3))
                                                    .monospacedDigit()
                                                    .foregroundStyle(CuppaPalette.ink)
                                            }
                                            Spacer(minLength: 8)
                                            VStack(alignment: .trailing, spacing: 2) {
                                                Text("This pour")
                                                    .cuppaType(CuppaType.label)
                                                    .foregroundStyle(CuppaPalette.mutedInk)
                                                Text(String(format: "%.1f g", Double(tenths - previousTenths) / 10))
                                                    .font(.custom("Manrope-SemiBold", size: 20, relativeTo: .title3))
                                                    .monospacedDigit()
                                                    .foregroundStyle(CuppaPalette.accentInk)
                                            }
                                        }
                                        .padding(.top, 4)
                                    }
                                    if let next = stages.first(where: { $0.atSeconds > brew.displayedSecond }) {
                                        Text("Next: " + next.label)
                                            .cuppaType(CuppaType.meta)
                                            .foregroundStyle(CuppaPalette.mutedInk)
                                    }
                                }
                                .padding(16)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .cuppaGlass(.surface)
                            } else {
                                VStack(alignment: .leading, spacing: 6) {
                                    Text("Stop at target weight")
                                        .cuppaType(CuppaType.section)
                                        .foregroundStyle(CuppaPalette.ink)
                                    if let yield = snapshot.recipe.method.yieldGrams {
                                        let tenths = Scaling.quantity(baseTenths: Int64((yield * 10).rounded()), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded()))
                                        Text(String(format: "Yield target: %.1f g", Double(tenths) / 10))
                                            .cuppaType(CuppaType.body)
                                            .foregroundStyle(CuppaPalette.secondaryInk)
                                    }
                                }
                                .padding(16)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .cuppaGlass(.surface)
                            }
                            Button(snapshot.state == "running" ? "Pause" : snapshot.state == "paused" ? "Resume" : "Start") { brew.startOrPause() }
                                .buttonStyle(CuppaBrewButtonStyle(prominent: true))
                            if brew.active {
                                Button(snapshot.recipe.category == .espresso ? "Stop shot" : "Finish brew") { brew.finish() }
                                    .buttonStyle(CuppaBrewButtonStyle())
                                Button("Reset", role: .destructive) { confirmingReset = true }
                                    .buttonStyle(CuppaBrewButtonStyle(destructive: true))
                            }
                        }
                        Text("Notifications may be delayed or silenced. Watch your scale.")
                            .cuppaType(CuppaType.meta)
                            .foregroundStyle(CuppaPalette.mutedInk)
                        if let error = brew.errorMessage {
                            Text(error).cuppaType(CuppaType.meta).foregroundStyle(CuppaPalette.errorInk)
                        }
                    }
                    .padding(.horizontal, CuppaLayout.pageMargin)
                    .padding(.vertical, 16)
                    .frame(maxWidth: 720, alignment: .leading)
                    .frame(maxWidth: .infinity)
                } else {
                    ContentUnavailableView("No active brew", systemImage: "cup.and.saucer")
                        .foregroundStyle(CuppaPalette.secondaryInk)
                }
            }
            .scrollIndicators(.hidden)
            .background { CanvasBackdrop() }
            .navigationTitle("Brew")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(.hidden, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Close") { dismiss() }
                        .font(.custom("Manrope-SemiBold", size: 13, relativeTo: .subheadline))
                        .foregroundStyle(CuppaPalette.accentInk)
                }
            }
            .confirmationDialog("Reset brew?", isPresented: $confirmingReset) {
                Button("Reset", role: .destructive) { brew.reset() }
            }
            .task {
                brew.reconcile()
                while !Task.isCancelled {
                    brew.reconcile(cues: true)
                    do { try await Task.sleep(for: .seconds(1)) } catch { return }
                }
            }
        }
    }
}

/// Glass button look for the brew screen actions: a tinted capsule for the
/// primary action, a neutral glass capsule otherwise, and an error-rimmed
/// capsule for destructive resets.
struct CuppaBrewButtonStyle: ButtonStyle {
    var prominent = false
    var destructive = false

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.custom("Manrope-SemiBold", size: 14, relativeTo: .subheadline))
            .foregroundStyle(destructive ? CuppaPalette.errorInk : prominent ? CuppaPalette.onAccent : CuppaPalette.ink)
            .frame(maxWidth: .infinity, minHeight: 48)
            .background {
                ZStack {
                    if prominent {
                        Capsule(style: .continuous).fill(CuppaPalette.accentFill)
                    } else {
                        CuppaBlur()
                        Capsule(style: .continuous).fill(CuppaPalette.recessed)
                    }
                }
                .clipShape(Capsule(style: .continuous))
            }
            .overlay {
                Capsule(style: .continuous)
                    .strokeBorder(destructive ? CuppaPalette.errorInk.opacity(0.7) : CuppaPalette.glassLine, lineWidth: 1)
            }
            .contentShape(Capsule(style: .continuous))
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
            .animation(.easeOut(duration: 0.10), value: configuration.isPressed)
    }
}
