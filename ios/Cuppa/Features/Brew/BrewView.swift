import SwiftUI

struct BrewView: View {
    @Environment(BrewStore.self) private var brew
    @Environment(\.dismiss) private var dismiss
    @State private var confirmingReset = false
    /// The last cue VoiceOver was told about, so a pre-cue announces once per
    /// stage exactly as its sound plays once.
    @State private var spokenCue: String?
    var body: some View {
        NavigationStack {
            ScrollView {
                if let snapshot = brew.snapshot {
                    VStack(alignment: .leading, spacing: 18) {
                        VStack(alignment: .leading, spacing: 6) {
                            // One clock for the whole screen: the digits read
                            // `displayedSecond`, which the app-root ticker
                            // advances through `reconcile`. A separate
                            // `TimelineView` ticker here would let the digits and
                            // the cue logic disagree by up to a second at a stage
                            // boundary — exactly when a cue matters.
                            let clock = brewClock(brew.displayedSecond)
                            Text(clock)
                                .font(.custom("Manrope-Medium", size: 64, relativeTo: .largeTitle))
                                .monospacedDigit()
                                .foregroundStyle(CuppaPalette.ink)
                                // At an accessibility text size the digits would
                                // otherwise outgrow the card; the clock shrinks
                                // to fit rather than clipping or wrapping.
                                .lineLimit(1)
                                .minimumScaleFactor(0.5)
                                .accessibilityLabel(RecipeCopy.brewTime(clock))
                            Text(brewStateLabel(snapshot.state))
                                .cuppaType(CuppaType.meta)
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
                                    if let timing = BrewStageTiming(stages: stages, second: brew.displayedSecond, precise: brew.elapsed, totalSeconds: Int(brew.duration), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded())) {
                                        BrewStageTimingView(timing: timing)
                                    }
                                    if let target = stage.cumulativeWaterGrams {
                                        let tenths = Scaling.quantity(baseTenths: Int64((target * 10).rounded()), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded()))
                                        let previous = stages.prefix(while: { $0.atSeconds < stage.atSeconds }).compactMap(\.cumulativeWaterGrams).last ?? 0
                                        let previousTenths = Scaling.quantity(baseTenths: Int64((previous * 10).rounded()), doseTenths: Int64(snapshot.doseTenths), baseDoseTenths: Int64((snapshot.recipe.doseGrams * 10).rounded()))
                                        HStack(spacing: 12) {
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text("Scale target")
                                                    .cuppaType(CuppaType.label)
                                                    .foregroundStyle(CuppaPalette.mutedInk)
                                                Text(CuppaFormat.grams(tenths))
                                                    .font(.custom("Manrope-SemiBold", size: 20, relativeTo: .title3))
                                                    .monospacedDigit()
                                                    .foregroundStyle(CuppaPalette.ink)
                                            }
                                            Spacer(minLength: 8)
                                            VStack(alignment: .trailing, spacing: 2) {
                                                Text("This pour")
                                                    .cuppaType(CuppaType.label)
                                                    .foregroundStyle(CuppaPalette.mutedInk)
                                                Text(CuppaFormat.grams(tenths - previousTenths))
                                                    .font(.custom("Manrope-SemiBold", size: 20, relativeTo: .title3))
                                                    .monospacedDigit()
                                                    .foregroundStyle(CuppaPalette.accentInk)
                                            }
                                        }
                                        .padding(.top, 4)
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
                                        Text("Yield target: " + CuppaFormat.grams(tenths))
                                            .cuppaType(CuppaType.body)
                                            .foregroundStyle(CuppaPalette.secondaryInk)
                                    }
                                    // A shot has no pour steps, but it still has
                                    // a target time to hit; without this the
                                    // espresso screen showed no countdown at all.
                                    if let shot = snapshot.recipe.method.shotTargetSeconds {
                                        BrewShotTimingView(second: brew.displayedSecond, precise: brew.elapsed, targetSeconds: shot)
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
                        if UserDefaults.standard.bool(forKey: "cuppa.backgroundCues.v1") {
                            Text("Notifications may be delayed or silenced. Watch your scale.")
                                .cuppaType(CuppaType.meta)
                                .foregroundStyle(CuppaPalette.mutedInk)
                        }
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
            .navigationTitle(brew.snapshot?.recipe.title ?? "Brew")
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
                Button("Keep brewing", role: .cancel) {}
            }
            // A cue is a state change the clock digits alone do not convey, so
            // each one is announced. The text comes from the same stage
            // boundaries the sound uses, so the two can never disagree.
            .onChange(of: brew.displayedSecond) { _, second in
                guard let cue = brewCueAnnouncement(recipe: brew.snapshot?.recipe, state: brew.snapshot?.state,
                                                    second: second, totalSeconds: Int(brew.duration),
                                                    lead: BrewStore.preCueLeadSeconds),
                      cue.key != spokenCue else { return }
                spokenCue = cue.key
                // A pour cue is an instruction to act now, so it must interrupt
                // whatever VoiceOver happens to be reading.
                AccessibilityNotification.Announcement(cue.text).post()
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

/// A stage's timing at one moment: when it started, how long it has been
/// running and how long until the next cue. Pure, so the brew screen and its
/// tests read the same numbers.
///
/// The last stage has no next cue, so `nextIn` then counts down to the end of
/// the brew and `nextTarget` is nil; nothing further is poured.
struct BrewStageTiming: Equatable {
    var startedAt: Int
    var elapsed: Int
    /// Whole seconds until the next cue, rounded up so it reads `0:01` until
    /// the cue has truly arrived, never `0:00` a beat early.
    var nextIn: Int
    var duration: Int
    /// False on an action stage, which has no pour to time.
    var isPour = true
    /// The label of the stage the countdown points at.
    var nextLabel: String?
    /// Scaled cumulative scale target of the next pour, in tenths of a gram.
    var nextTargetTenths: Int64?

    /// - Parameter second: the displayed whole second.
    /// - Parameter precise: the true elapsed time; the countdown rounds up from
    ///   it so it never reads `0:00` before the cue has actually arrived.
    init?(stages: [Stage], second: Int, precise: Double, totalSeconds: Int, doseTenths: Int64, baseDoseTenths: Int64) {
        guard let index = stages.lastIndex(where: { $0.atSeconds <= second }) else { return nil }
        startedAt = stages[index].atSeconds
        isPour = stages[index].kind == "pour"
        elapsed = max(0, second - startedAt)
        if stages.indices.contains(index + 1) {
            let next = stages[index + 1]
            nextIn = max(0, Int((Double(next.atSeconds) - precise).rounded(.up)))
            duration = max(1, next.atSeconds - startedAt)
            nextLabel = next.label
            nextTargetTenths = next.cumulativeWaterGrams.map {
                Scaling.quantity(baseTenths: Int64(($0 * 10).rounded()), doseTenths: doseTenths, baseDoseTenths: baseDoseTenths)
            }
        } else {
            nextIn = max(0, Int((Double(totalSeconds) - precise).rounded(.up)))
            duration = max(1, totalSeconds - startedAt)
        }
    }

    /// Fraction of the stage that has run, 0...1.
    var progress: Double {
        min(1, Double(elapsed) / Double(duration))
    }
}

/// True on the tick when the light pre-cue should sound: the next cue is
/// within `lead` seconds and no pre-cue has played for the current stage yet.
/// - Parameter playedBoundary: the stage index the last pre-cue played for, or
///   nil when none has. The first stage's index is 0, so a plain `-1` sentinel
///   would never match it and the bloom's pre-cue would never sound.
func brewPreCueDue(stages: [Stage], second: Int, totalSeconds: Int, lead: Int, playedBoundary: Int?) -> Bool {
    guard let boundary = stages.lastIndex(where: { $0.atSeconds <= second }) else { return false }
    let upcoming = stages.dropFirst(boundary + 1).first?.atSeconds ?? totalSeconds
    guard upcoming - second <= lead, upcoming > second else { return false }
    return boundary != playedBoundary
}

func brewStateLabel(_ state: String) -> String {
    switch state {
    case "running": return "Running"
    case "paused": return "Paused"
    case "finished": return "Finished"
    default: return "Ready"
    }
}

func brewClock(_ seconds: Int) -> String {
    String(format: "%d:%02d", seconds / 60, seconds % 60)
}

/// What VoiceOver should say for the cue at `second`, or nil when nothing new
/// is due. Pure, so the spoken cue is tested exactly as the screen uses it.
///
/// `key` identifies the cue rather than the wording, so the countdown text
/// changing each second cannot make one pre-cue announce three times.
///
/// A VoiceOver user had no way to know a pour had come due: the clock is a
/// single label and nothing announced the change, which made the whole guided
/// brew unusable by ear.
func brewCueAnnouncement(recipe: Recipe?, state: String?, second: Int, totalSeconds: Int, lead: Int) -> (key: String, text: String)? {
    guard let recipe, state == "running" else { return nil }
    if second >= totalSeconds {
        return ("finish", recipe.category == .espresso
            ? "Shot target reached. Stop the shot."
            : "Brew finished. Check the drawdown.")
    }
    let stages = recipe.method.stages ?? []
    guard let boundary = stages.lastIndex(where: { $0.atSeconds <= second }) else { return nil }
    // On the cue itself the full cue speaks; the first stage is the brew
    // starting, which the Start button already announced.
    if stages[boundary].atSeconds == second, boundary > 0 {
        return ("stage-\(boundary)", stages[boundary].label)
    }
    // Inside the lead window, but only before the cue the tick is warning about.
    let upcoming = stages.dropFirst(boundary + 1).first?.atSeconds ?? totalSeconds
    guard upcoming - second <= lead, upcoming > second else { return nil }
    let what = stages.dropFirst(boundary + 1).first?.label
    return ("pre-\(boundary)", what.map { "Next pour coming up: \($0)" } ?? "Brew finishing soon")
}

/// The timing block on a live stage card: time spent in the current stage, the
/// countdown to the next cue, what that cue is, and a thin progress track.
struct BrewStageTimingView: View {
    let timing: BrewStageTiming

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 12) {
                column(timing.isPour ? "In this pour" : "Elapsed", brewClock(timing.elapsed), CuppaPalette.ink)
                Spacer(minLength: 8)
                VStack(alignment: .trailing, spacing: 2) {
                    Text(timing.nextTargetTenths == nil ? "Until finish" : "Next pour in")
                        .cuppaType(CuppaType.label)
                        .foregroundStyle(CuppaPalette.mutedInk)
                    Text(brewClock(timing.nextIn))
                        .font(.custom("Manrope-SemiBold", size: 20, relativeTo: .title3))
                        .monospacedDigit()
                        .foregroundStyle(CuppaPalette.accentInk)
                }
            }
            // What the countdown points at: the next stage, and the scale
            // reading it asks for when it is a pour.
            if let label = timing.nextLabel {
                Text(label + (timing.nextTargetTenths.map { " \u{2192} " + CuppaFormat.grams($0) } ?? ""))
                    .cuppaType(CuppaType.meta)
                    .foregroundStyle(CuppaPalette.mutedInk)
                    .monospacedDigit()
                    .lineLimit(2)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Rectangle()
                .fill(CuppaPalette.recessed)
                .frame(height: 4)
                .overlay(alignment: .leading) {
                    GeometryReader { proxy in
                        Capsule(style: .continuous)
                            .fill(CuppaPalette.accentFill)
                            .frame(width: max(0, proxy.size.width * timing.progress))
                    }
                }
                .clipShape(Capsule(style: .continuous))
                .accessibilityHidden(true)
        }
        .padding(.top, 4)
        .accessibilityElement(children: .combine)
    }

    private func column(_ label: String, _ value: String, _ color: Color) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .cuppaType(CuppaType.label)
                .foregroundStyle(CuppaPalette.mutedInk)
            Text(value)
                .font(.custom("Manrope-SemiBold", size: 20, relativeTo: .title3))
                .monospacedDigit()
                .foregroundStyle(color)
        }
    }
}

/// The timing block on an espresso shot: there are no pour steps, so it shows
/// the elapsed time against the target and how long is left.
struct BrewShotTimingView: View {
    let second: Int
    let precise: Double
    let targetSeconds: Int

    private var remaining: Int { max(0, Int((Double(targetSeconds) - precise).rounded(.up))) }
    private var progress: Double { min(1, Double(second) / Double(max(1, targetSeconds))) }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Elapsed")
                        .cuppaType(CuppaType.label)
                        .foregroundStyle(CuppaPalette.mutedInk)
                    Text(brewClock(second))
                        .font(.custom("Manrope-SemiBold", size: 20, relativeTo: .title3))
                        .monospacedDigit()
                        .foregroundStyle(CuppaPalette.ink)
                }
                Spacer(minLength: 8)
                VStack(alignment: .trailing, spacing: 2) {
                    Text("Until target")
                        .cuppaType(CuppaType.label)
                        .foregroundStyle(CuppaPalette.mutedInk)
                    Text(brewClock(remaining))
                        .font(.custom("Manrope-SemiBold", size: 20, relativeTo: .title3))
                        .monospacedDigit()
                        .foregroundStyle(CuppaPalette.accentInk)
                }
            }
            Rectangle()
                .fill(CuppaPalette.recessed)
                .frame(height: 4)
                .overlay(alignment: .leading) {
                    GeometryReader { proxy in
                        Capsule(style: .continuous)
                            .fill(CuppaPalette.accentFill)
                            .frame(width: max(0, proxy.size.width * progress))
                    }
                }
                .clipShape(Capsule(style: .continuous))
                .accessibilityHidden(true)
        }
        .padding(.top, 4)
        .accessibilityElement(children: .combine)
    }
}
