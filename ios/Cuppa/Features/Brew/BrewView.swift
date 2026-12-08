import SwiftUI

struct BrewView: View {
    @Environment(BrewStore.self) private var brew
    @Environment(\.dismiss) private var dismiss
    @State private var confirmingReset = false
    var body: some View {
        NavigationStack {
            ScrollView {
                if let snapshot = brew.snapshot {
                    VStack(alignment: .leading, spacing: 20) {
                        Text(snapshot.recipe.title).font(.title)
                        TimelineView(.periodic(from: .now, by: 1)) { _ in
                            let clock = String(format: "%02d:%02d", Int(brew.elapsed) / 60, Int(brew.elapsed) % 60)
                            Text(clock)
                                .font(.largeTitle.monospacedDigit())
                                .fixedSize(horizontal: false, vertical: true)
                                .accessibilityLabel(RecipeCopy.brewTime(clock))
                        }
                        Text(snapshot.state.capitalized)
                        if snapshot.state == "finished" {
                            Text(snapshot.recipe.category == .espresso ? "Time check — stop at target weight" : "Check drawdown").font(.headline)
                            ForEach(snapshot.recipe.assembly, id: \.self) { Text($0) }
                            Button("Start over") { brew.reset() }
                        } else {
                            if let stages = snapshot.recipe.method.stages,
                               let stage = stages.last(where: { $0.atSeconds <= brew.displayedSecond }) {
                                Text(stage.label).font(.title2)
                                Text(stage.instruction)
                                if let target = stage.cumulativeWaterGrams {
                                    let tenths = Scaling.quantity(baseTenths: Int64((target * 10).rounded()), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded()))
                                    let previous = stages.prefix(while: { $0.atSeconds < stage.atSeconds }).compactMap(\.cumulativeWaterGrams).last ?? 0
                                    let previousTenths = Scaling.quantity(baseTenths: Int64((previous * 10).rounded()), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded()))
                                    Text("Scale target: \(Double(tenths) / 10, specifier: "%.1f") g")
                                    Text("This pour: \(Double(tenths - previousTenths) / 10, specifier: "%.1f") g")
                                }
                                if let next = stages.first(where: { $0.atSeconds > brew.displayedSecond }) { Text("Next: " + next.label) }
                            } else {
                                Text("Stop at target weight")
                                if let yield = snapshot.recipe.method.yieldGrams {
                                    let tenths = Scaling.quantity(baseTenths: Int64((yield * 10).rounded()), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded()))
                                    Text("Yield target: \(Double(tenths) / 10, specifier: "%.1f") g")
                                }
                            }
                            Button(snapshot.state == "running" ? "Pause" : snapshot.state == "paused" ? "Resume" : "Start") { brew.startOrPause() }
                            if brew.active {
                                Button(snapshot.recipe.category == .espresso ? "Stop shot" : "Finish brew") { brew.finish() }
                                Button("Reset", role: .destructive) { confirmingReset = true }
                            }
                        }
                        Text("Notifications may be delayed or silenced. Watch your scale.").font(.footnote)
                        if let error = brew.errorMessage { Text(error).foregroundStyle(.red) }
                    }.padding()
                } else { ContentUnavailableView("No active brew", systemImage: "cup.and.saucer") }
            }
            .navigationTitle("Brew")
            .toolbar { Button("Close") { dismiss() } }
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
