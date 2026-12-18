import SwiftUI
import Foundation

// MARK: - Shared labels

enum CuppaLabel {
    static func brewer(_ raw: String?) -> String? {
        guard let raw, !raw.isEmpty else { return nil }
        switch raw {
        case "v60": return "V60"
        case "kalita-wave": return "Kalita Wave"
        case "chemex": return "Chemex"
        case "other": return "Other brewer"
        default: return raw.replacingOccurrences(of: "-", with: " ").capitalized
        }
    }

    static func grind(_ raw: String?) -> String? {
        guard let raw, !raw.isEmpty else { return nil }
        switch raw {
        case "fine": return "Fine"
        case "medium-fine": return "Medium-fine"
        case "medium": return "Medium"
        case "medium-coarse": return "Medium-coarse"
        case "coarse": return "Coarse"
        default: return raw.replacingOccurrences(of: "-", with: " ").capitalized
        }
    }
}

// MARK: - Recipe facts

/// The figures the explorer shows for a recipe. Every value is read from the
/// recipe's own data; nothing is rounded beyond a tenth or invented.
struct RecipeFacts {
    let dose: String
    let water: String?
    let ice: String?
    let time: String?
    let ratio: String?
    let temperature: String?
    let grind: String?
    let shotYield: String?

    init(recipe: Recipe) {
        let method = recipe.method
        dose = "\(CuppaFormat.tenths(recipe.doseGrams))g"
        water = method.hotWaterGrams.map { "\(CuppaFormat.tenths($0))g" }
        ice = method.iceGrams.map { "\(CuppaFormat.tenths($0))g" }
        shotYield = method.yieldGrams.map { "\(CuppaFormat.tenths($0))g" }
        let seconds = recipe.category == .pourOver ? method.durationSeconds : method.shotTargetSeconds
        time = seconds.map(CuppaFormat.clock)
        temperature = "\(method.waterTempCelsius)°C"
        grind = CuppaLabel.grind(method.grind)

        let total = recipe.category == .pourOver ? method.hotWaterGrams : method.yieldGrams
        if let total, recipe.doseGrams > 0, total > 0 {
            ratio = "1:" + CuppaFormat.tenths(total / recipe.doseGrams)
        } else {
            ratio = nil
        }
    }

    /// `1:16.7 ratio · 92°C` — the grind already sits in the card's chip, so the
    /// line stays on one row beside the Start action at a 360-wide card.
    var summaryLine: String {
        [ratio.map { "\($0) ratio" }, temperature]
            .compactMap { $0 }
            .joined(separator: " · ")
    }

    /// `18g · 36g Yield · 1:2 ratio · 65°C`
    var figureLine: String {
        var parts: [String] = [dose]
        if let water { parts.append(water) }
        if let ice { parts.append("\(ice) ice") }
        if let shotYield { parts.append("\(shotYield) yield") }
        if let ratio { parts.append("\(ratio) ratio") }
        if let temperature { parts.append(temperature) }
        return parts.joined(separator: " · ")
    }
}

// MARK: - Controls

/// A circular glass button. The sample carries two in the header: add and
/// search. Minimum tap target stays 48 × 48 (doc 01 §Spacing); the 38-unit
/// face sits centred inside it.
struct GlassIconButton: View {
    let systemName: String
    let label: String
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            // The sample draws two thin-rimmed glass discs, not capsules; the
            // rim catches the light at the top-left and fades at the bottom.
            Image(systemName: systemName)
                .font(.system(size: 16, weight: .regular))
                .foregroundStyle(CuppaPalette.ink)
                .frame(width: CuppaLayout.headerDisc, height: CuppaLayout.headerDisc)
                .background {
                    ZStack {
                        CuppaBlur()
                        Circle().fill(CuppaPalette.surfaceFill)
                    }
                    .clipShape(Circle())
                    .overlay {
                        Circle().strokeBorder(
                            LinearGradient(
                                colors: [Color.white.opacity(0.55),
                                         CuppaPalette.glassLine,
                                         Color.white.opacity(0.18)],
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            ),
                            lineWidth: 1
                        )
                    }
                    .compositingGroup()
                    .shadow(color: .black.opacity(0.22), radius: 4, y: 2)
                }
                .frame(width: CuppaLayout.headerTap, height: CuppaLayout.headerTap)
                .contentShape(Rectangle())
        }
        .buttonStyle(CuppaPressStyle())
        .accessibilityLabel(label)
    }
}

/// A segmented glass control. The container is one glass face; the selected
/// segment is an inset capsule so state is never carried by colour alone
/// (doc 01 §State). Heights and padding follow the sample: 29 / 25-unit inner
/// segments inside a 4-unit padding, giving a 37 / 33-unit outer control.
struct CuppaSegmentedControl<Value: Hashable>: View {
    let options: [Value]
    let label: (Value) -> String
    @Binding var selection: Value
    var compact = false
    @Namespace private var thumb

    private var segmentHeight: CGFloat {
        compact ? CuppaLayout.compactControlHeight : CuppaLayout.controlHeight
    }

    var body: some View {
        HStack(spacing: compact ? 2 : 3) {
            ForEach(options, id: \.self) { option in
                let selected = selection == option
                Button {
                    withAnimation(.spring(response: 0.30, dampingFraction: 0.84)) {
                        selection = option
                    }
                } label: {
                    Text(label(option))
                        .font(.custom(selected ? "Manrope-SemiBold" : "Manrope-Medium",
                                      size: 12.5,
                                      relativeTo: .subheadline))
                        .foregroundStyle(selected ? CuppaPalette.ink : CuppaPalette.secondaryInk)
                        .lineLimit(1)
                        .minimumScaleFactor(0.85)
                        .padding(.horizontal, 8)
                        .frame(
                            minWidth: compact ? CuppaLayout.compactSegmentMinWidth : nil,
                            maxWidth: compact ? CuppaLayout.compactSegmentMinWidth : .infinity,
                            minHeight: segmentHeight
                        )
                        .background {
                            if selected {
                                Capsule(style: .continuous)
                                    .fill(CuppaPalette.selected)
                                    .overlay {
                                        Capsule(style: .continuous)
                                            .strokeBorder(
                                                LinearGradient(
                                                    colors: [Color.white.opacity(0.55),
                                                             Color.white.opacity(0.24)],
                                                    startPoint: .top,
                                                    endPoint: .bottom
                                                ),
                                                lineWidth: 1
                                            )
                                    }
                                    .shadow(color: CuppaPalette.accentInk.opacity(0.20), radius: 8, y: 2)
                                    .matchedGeometryEffect(id: "segment-thumb", in: thumb)
                            }
                        }
                        .contentShape(Capsule(style: .continuous))
                }
                .buttonStyle(CuppaPressStyle(scale: 0.96))
                .accessibilityAddTraits(selected ? .isSelected : [])
            }
        }
        .padding(CuppaLayout.controlPadding)
        .frame(maxWidth: compact ? nil : .infinity)
        .background {
            ZStack {
                CuppaBlur()
                CuppaPalette.surfaceFill
            }
            .clipShape(Capsule(style: .continuous))
        }
        .overlay {
            Capsule(style: .continuous).strokeBorder(CuppaPalette.glassLine, lineWidth: 1)
        }
    }
}

/// The primary action on the featured card: a glass capsule with the accent
/// tint, matching the sample's `Start Brew` (84 x 23 — compact beside the meta
/// line rather than a full-width primary button).
struct StartBrewButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: "stopwatch")
                    .font(.system(size: 12, weight: .medium))
                Text("Start Brew")
                    .font(.custom("Manrope-SemiBold", size: 11, relativeTo: .caption))
            }
            .foregroundStyle(CuppaPalette.ink)
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background {
                ZStack {
                    CuppaBlur()
                    Color.rgba(0x5A8CFF, 0.30)
                }
                .clipShape(Capsule(style: .continuous))
            }
            .overlay {
                Capsule(style: .continuous)
                    .strokeBorder(Color.white.opacity(0.28), lineWidth: 1)
            }
            .contentShape(Capsule(style: .continuous))
        }
        .buttonStyle(CuppaPressStyle(scale: 0.96))
        .accessibilityLabel("Start brew")
    }
}

// MARK: - Brewer art

/// Decorative brewer silhouette: a paper cone over a glass server with ice,
/// drawn from the same monochrome line language as the web's illustration.
/// It is ornamental only and never carries meaning.
struct BrewerArt: View {
    var body: some View {
        Canvas { context, size in
            let w = size.width
            let h = size.height
            func point(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
                CGPoint(x: x * w, y: y * h)
            }
            let stroke = Color.white.opacity(0.62)
            let softStroke = Color.white.opacity(0.34)
            let glass = Color.rgba(0xBFE4FF, 0.14)
            let line: CGFloat = 1.4

            // Cone
            var cone = Path()
            cone.move(to: point(0.14, 0.05))
            cone.addLine(to: point(0.86, 0.05))
            cone.addLine(to: point(0.63, 0.34))
            cone.addLine(to: point(0.37, 0.34))
            cone.closeSubpath()
            context.fill(cone, with: .linearGradient(
                Gradient(colors: [glass, glass.opacity(0.4)]),
                startPoint: point(0.5, 0.05), endPoint: point(0.5, 0.34)))
            context.stroke(cone, with: .color(stroke), lineWidth: line)

            // Paper filter, drawn as the cone's inner fold
            var filter = Path()
            filter.move(to: point(0.26, 0.11))
            filter.addLine(to: point(0.74, 0.11))
            filter.addLine(to: point(0.60, 0.30))
            filter.addLine(to: point(0.40, 0.30))
            filter.closeSubpath()
            context.stroke(filter, with: .color(softStroke), lineWidth: 1)

            // Rim
            context.stroke(
                Path(ellipseIn: CGRect(x: 0.14 * w, y: 0.035 * h, width: 0.72 * w, height: 0.05 * h)),
                with: .color(stroke), lineWidth: line)

            // Collar
            var collar = Path()
            collar.addRect(CGRect(x: 0.30 * w, y: 0.34 * h, width: 0.40 * w, height: 0.045 * h))
            context.fill(collar, with: .color(Color.white.opacity(0.16)))
            context.stroke(collar, with: .color(stroke), lineWidth: line)

            // Server body
            var server = Path()
            server.move(to: point(0.32, 0.385))
            server.addLine(to: point(0.68, 0.385))
            server.addLine(to: point(0.74, 0.60))
            server.addLine(to: point(0.74, 0.86))
            server.addLine(to: point(0.69, 0.93))
            server.addLine(to: point(0.31, 0.93))
            server.addLine(to: point(0.26, 0.86))
            server.addLine(to: point(0.26, 0.60))
            server.closeSubpath()
            context.fill(server, with: .linearGradient(
                Gradient(colors: [Color.white.opacity(0.13), Color.white.opacity(0.05)]),
                startPoint: point(0.3, 0.39), endPoint: point(0.7, 0.93)))
            context.stroke(server, with: .color(stroke), lineWidth: line)

            // Handle
            var handle = Path()
            handle.move(to: point(0.74, 0.52))
            handle.addCurve(to: point(0.72, 0.76),
                            control1: point(0.90, 0.56),
                            control2: point(0.88, 0.74))
            context.stroke(handle, with: .color(softStroke), lineWidth: 1.2)

            // Ice
            let ice = CGRect(x: 0.38 * w, y: 0.72 * h, width: 0.11 * w, height: 0.09 * h)
            let ice2 = CGRect(x: 0.52 * w, y: 0.755 * h, width: 0.10 * w, height: 0.08 * h)
            for cube in [ice, ice2] {
                let path = Path(roundedRect: cube, cornerRadius: 1.5)
                context.fill(path, with: .color(Color.white.opacity(0.32)))
                context.stroke(path, with: .color(Color.white.opacity(0.55)), lineWidth: 0.8)
            }

            // Water line
            var water = Path()
            water.move(to: point(0.28, 0.66))
            water.addLine(to: point(0.72, 0.66))
            water.addQuadCurve(to: point(0.70, 0.70), control: point(0.50, 0.665))
            water.addQuadCurve(to: point(0.28, 0.66), control: point(0.50, 0.695))
            context.stroke(water, with: .color(softStroke), lineWidth: 1)
        }
        .accessibilityHidden(true)
    }
}

// MARK: - Cards

/// The featured recipe: the sample's hero card. Title and chip at the top, the
/// brewer art floating to the right, four figures across, then the ratio line
/// and the start action.
struct FeaturedRecipeCard: View {
    let recipe: Recipe
    let favorite: Bool
    let onStart: () -> Void
    let onToggleFavorite: () -> Void

    private var facts: RecipeFacts { RecipeFacts(recipe: recipe) }
    private var chip: String {
        [CuppaLabel.brewer(recipe.method.brewer), facts.grind]
            .compactMap { $0 }
            .joined(separator: " · ")
    }

    var body: some View {
        VStack(alignment: .leading, spacing: CuppaLayout.featuredRowGap) {
            HStack(alignment: .top, spacing: 10) {
                VStack(alignment: .leading, spacing: 0) {
                    NavigationLink {
                        RecipeDetail(recipe: recipe)
                    } label: {
                        Text(recipe.title)
                            .cuppaType(CuppaType.recipeTitle)
                            .foregroundStyle(CuppaPalette.ink)
                            .multilineTextAlignment(.leading)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .buttonStyle(CuppaPressStyle(scale: 0.98))

                    if !chip.isEmpty {
                        Text(chip)
                            .cuppaType(CuppaType.meta)
                            .foregroundStyle(CuppaPalette.secondaryInk)
                            .lineLimit(1)
                            .minimumScaleFactor(0.85)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 2)
                            .background {
                                Capsule(style: .continuous)
                                    .fill(CuppaPalette.recessed)
                                    .overlay {
                                        Capsule(style: .continuous)
                                            .strokeBorder(CuppaPalette.controlLine, lineWidth: 1)
                                    }
                            }
                            .padding(.top, 5)
                            .accessibilityLabel("Brewer and grind: \(chip)")
                    }

                    figures
                        .padding(.top, 12)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                // The brewer art floats to the right of the title, chip and
                // figures, so it never adds height of its own to the card.
                BrewerArt()
                    .frame(width: CuppaLayout.featuredArtWidth,
                           height: CuppaLayout.featuredArtHeight)
                    .offset(y: -4)
            }

            HStack(alignment: .center, spacing: 8) {
                Text(facts.summaryLine)
                    .cuppaType(CuppaType.meta)
                    .foregroundStyle(CuppaPalette.mutedInk)
                    .lineLimit(2)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 4)
                Button(action: onToggleFavorite) {
                    Image(systemName: favorite ? "heart.fill" : "heart")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(favorite ? CuppaPalette.accentInk : CuppaPalette.mutedInk)
                        .frame(width: 44, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(CuppaPressStyle(scale: 0.9))
                .accessibilityLabel((favorite ? "Unfavorite " : "Favorite ") + recipe.title)
                StartBrewButton(action: onStart)
            }
        }
        .padding(CuppaLayout.featuredPadding)
        .cuppaGlass(.featured)
        .contentShape(RoundedRectangle(cornerRadius: CuppaShapes.featured, style: .continuous))
    }

    /// The four figures across the featured card, each column an equal share
    /// of the space left of the brewer art.
    private var figures: some View {
        let columns: [(String, String)] = [
            (facts.dose, "Coffee"),
            (facts.water ?? "—", "Water"),
            (facts.ice ?? "—", "Ice"),
            (facts.time ?? "—", "Time"),
        ]
        return HStack(alignment: .top, spacing: 0) {
            ForEach(columns.indices, id: \.self) { index in
                if index > 0 {
                    Rectangle()
                        .fill(CuppaPalette.hairline)
                        .frame(width: 1, height: 32)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(columns[index].0)
                        .cuppaType(CuppaType.figureSm)
                        .monospacedDigit()
                        .foregroundStyle(CuppaPalette.ink)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                    Text(columns[index].1)
                        .cuppaType(CuppaType.label)
                        .foregroundStyle(CuppaPalette.mutedInk)
                        .lineLimit(1)
                }
                .padding(.leading, index > 0 ? 8 : 0)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }
}

/// A list card under the featured one. Title, summary, then the figures line.
struct RecipeListCard: View {
    let recipe: Recipe

    private var facts: RecipeFacts { RecipeFacts(recipe: recipe) }

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(recipe.title)
                .cuppaType(CuppaType.cardTitle)
                .foregroundStyle(CuppaPalette.ink)
                .multilineTextAlignment(.leading)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.trailing, 44)

            // Title, summary, then the derived figure line, as the sample does:
            // the summary is muted, the figures carry the full ink weight.
            Text(recipe.summary)
                .cuppaType(CuppaType.meta)
                .foregroundStyle(CuppaPalette.mutedInk)
                .fixedSize(horizontal: false, vertical: true)

            Text(facts.figureLine)
                .cuppaType(CuppaType.figureLine)
                .monospacedDigit()
                .foregroundStyle(CuppaPalette.ink)
                .padding(.top, 2)
        }
        // The sample's list card is about 80 units tall: the horizontal inset
        // is the card padding, the vertical one is tighter.
        .padding(.horizontal, CuppaLayout.listCardPaddingH)
        .padding(.vertical, CuppaLayout.listCardPaddingV)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cuppaGlass(.surface)
        .contentShape(RoundedRectangle(cornerRadius: CuppaShapes.card, style: .continuous))
    }
}

// MARK: - Floating pill nav

struct CuppaTab: Identifiable {
    let id: Int
    let title: String
    let systemName: String
}

/// The one piece of chrome that stays on top: a floating glass pill with the
/// current tab in an inset capsule. Doc 01 gives a floating face a controlled
/// fill, so this bar keeps its colour over any content. The sample's selected
/// item also carries an accent disc behind its dark icon and a lighter label;
/// the inset rim and heavier label keep selection readable without the disc.
struct CuppaPillNav: View {
    let tabs: [CuppaTab]
    @Binding var selection: Int
    @Namespace private var pillSpace

    var body: some View {
        HStack(spacing: 0) {
            ForEach(tabs) { tab in
                let selected = selection == tab.id
                Button {
                    withAnimation(.spring(response: 0.32, dampingFraction: 0.82)) {
                        selection = tab.id
                    }
                } label: {
                    VStack(spacing: 1.5) {
                        ZStack {
                            if selected {
                                Circle()
                                    .fill(
                                        LinearGradient(
                                            colors: [Color(hex: 0xB9EDFF), Color(hex: 0x7BD6FF), Color(hex: 0x4FB6F5)],
                                            startPoint: .top,
                                            endPoint: .bottom
                                        )
                                    )
                                    .shadow(color: CuppaPalette.accentInk.opacity(0.45), radius: 4)
                                    .matchedGeometryEffect(id: "nav-disc", in: pillSpace)
                            }
                            Image(systemName: tab.systemName)
                                .font(.system(size: selected ? 12 : 15,
                                              weight: selected ? .semibold : .regular))
                                .foregroundStyle(selected ? CuppaPalette.onAccent : CuppaPalette.mutedInk)
                        }
                        .frame(width: CuppaLayout.navDisc, height: CuppaLayout.navDisc)

                        Text(tab.title)
                            .font(.custom(selected ? "Manrope-SemiBold" : "Manrope-Medium",
                                          size: 10,
                                          relativeTo: .caption2))
                            .foregroundStyle(selected ? Color(hex: 0x9ED8FB) : CuppaPalette.mutedInk)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                    }
                    // Sample: pill 276 x 48.5, item 40.5 inside 4-unit padding.
                    .frame(maxWidth: .infinity, minHeight: CuppaLayout.navItemHeight)
                    .background {
                        if selected {
                            Capsule(style: .continuous)
                                .fill(Color.rgba(0x8FA8E8, 0.16))
                                .overlay {
                                    Capsule(style: .continuous)
                                        .strokeBorder(
                                            LinearGradient(
                                                colors: [Color.white.opacity(0.46),
                                                         Color(hex: 0x9CC7FF).opacity(0.18),
                                                         Color.white.opacity(0.26)],
                                                startPoint: .topLeading,
                                                endPoint: .bottomTrailing
                                            ),
                                            lineWidth: 1
                                        )
                                }
                                .matchedGeometryEffect(id: "nav-oval", in: pillSpace)
                        }
                    }
                    .contentShape(Capsule(style: .continuous))
                }
                .buttonStyle(CuppaPressStyle(scale: 0.96))
                .accessibilityAddTraits(selected ? .isSelected : [])
            }
        }
        .padding(CuppaLayout.navPadding)
        .cuppaGlass(.pill)
    }
}
