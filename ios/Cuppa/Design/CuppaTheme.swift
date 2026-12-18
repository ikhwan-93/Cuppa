import SwiftUI
import Foundation

extension Color {
    /// sRGB hex, e.g. `Color(hex: 0x0B1538)`.
    init(hex: UInt32, alpha: Double = 1) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255,
            opacity: alpha
        )
    }

    /// A translucent colour written the way doc 01 writes a token,
    /// e.g. `rgb(90 140 255 / 0.20)`.
    static func rgba(_ rgb: UInt32, _ alpha: Double) -> Color {
        Color(hex: rgb, alpha: alpha)
    }
}

/// Doc 01 §Color. One navy palette for every surface; the app has no light
/// mode, so nothing here reads the colour scheme.
enum CuppaPalette {
    // Canvas — a vertical gradient from `canvasTop` at the top to `canvas` at
    // the bottom, with three ambient pools above it.
    static let canvasTop = Color(hex: 0x123167)
    static let canvas = Color(hex: 0x0B1538)

    /// The reference's upper half is a horizontal ramp from near the left edge
    /// to a bright peak in the upper right; its lower half is almost untouched
    /// canvas. Three edge-anchored ellipses fit that shape.
    struct AmbientPool {
        let centerX: CGFloat
        let centerY: CGFloat
        let radiusX: CGFloat
        let radiusY: CGFloat
        let color: Color
        let alpha: Double
        let stop: CGFloat
    }

    static let ambientPools: [AmbientPool] = [
        AmbientPool(centerX: 0.98, centerY: 0.21, radiusX: 1.00, radiusY: 0.77,
                    color: Color(hex: 0x2496E1), alpha: 0.85, stop: 0.72),
        AmbientPool(centerX: 1.00, centerY: 0.375, radiusX: 1.40, radiusY: 0.45,
                    color: Color(hex: 0x2496E1), alpha: 0.28, stop: 0.84),
        AmbientPool(centerX: 1.30, centerY: 0.19, radiusX: 0.48, radiusY: 0.34,
                    color: Color(hex: 0x30BCF5), alpha: 0.45, stop: 0.70),
    ]

    // Ink
    static let ink = Color(hex: 0xFFFFFF)
    static let secondaryInk = Color(hex: 0xDFECFC)
    static let mutedInk = Color(hex: 0xB6C4DE)
    static let accentInk = Color(hex: 0x5CBAFF)
    static let accentFill = Color(hex: 0x5CBAFF)
    static let onAccent = Color(hex: 0x06122E)
    static let errorInk = Color(hex: 0xFF8A80)
    static let successInk = Color(hex: 0x8FD6A0)

    // Glass faces, straight from doc 01 §Color. A face is a blur of what is
    // behind it plus one of these controlled fills.
    static let surfaceFill = Color.rgba(0x5A8CFF, 0.20)      // surface, E1
    static let raisedFill = Color.rgba(0x7D91FA, 0.13)       // raised, E2
    static let pillFill = Color.rgba(0x1F2E59, 0.92)         // floating nav pill
    static let overlayFill = Color.rgba(0x101A3C, 0.72)      // modal, E3

    static let selected = Color.rgba(0x5A8CFF, 0.38)
    static let recessed = Color.white.opacity(0.08)
    static let glassLine = Color.rgba(0x96C8FF, 0.40)
    static let controlLine = Color.rgba(0x96C8FF, 0.55)
    static let hairline = Color.rgba(0x96C8FF, 0.18)
}

/// Doc 01 §Spacing, shape, and layout.
enum CuppaShapes {
    static let control: CGFloat = 10
    static let card: CGFloat = 16
    static let featured: CGFloat = 24
    static let overlay: CGFloat = 28
    /// A capsule; any value at or above this is drawn as `Capsule`.
    static let pill: CGFloat = 999
}

/// Layout proportions measured from the reference screen at 360 x 640 pt:
/// an 18 pt page margin, 37 pt and 33 pt segmented controls, 38 pt header
/// discs inside 48 pt tap frames, and a 276 pt floating nav pill.
enum CuppaLayout {
    static let pageMargin: CGFloat = 18
    static let sectionGap: CGFloat = 17
    static let cardGap: CGFloat = 10.5
    static let headerBottomGap: CGFloat = 2

    static let controlHeight: CGFloat = 29
    static let compactControlHeight: CGFloat = 25
    static let controlPadding: CGFloat = 4
    static let compactSegmentMinWidth: CGFloat = 54

    static let headerDisc: CGFloat = 38
    static let headerTap: CGFloat = 48
    static let headerActionGap: CGFloat = 4

    static let featuredPadding: CGFloat = 16
    static let featuredRowGap: CGFloat = 5
    static let featuredArtWidth: CGFloat = 74
    static let featuredArtHeight: CGFloat = 108

    static let listCardPaddingH: CGFloat = 16
    static let listCardPaddingV: CGFloat = 10

    static let navInset: CGFloat = 42
    static let navItemHeight: CGFloat = 44
    static let navPadding: CGFloat = 4
    static let navDisc: CGFloat = 21
}

/// Doc 01 §Type. Two families: Playfair Display for the five display roles and
/// Manrope for everything else. Sizes follow the compact column of the table.
struct CuppaTextStyle: Sendable {
    let font: Font
    let size: CGFloat
    let tracking: CGFloat
    let lineSpacing: CGFloat
}

extension View {
    /// Applies one role from the doc 01 type table.
    func cuppaType(_ style: CuppaTextStyle) -> some View {
        font(style.font)
            .tracking(style.tracking)
            .lineSpacing(style.lineSpacing)
    }
}

enum CuppaType {
    // Display roles — Playfair Display.
    static let wordmark = CuppaTextStyle(
        font: .custom("PlayfairDisplay-SemiBold", size: 28, relativeTo: .title2),
        size: 28,
        tracking: -0.015 * 28,
        lineSpacing: 4
    )
    static let display = CuppaTextStyle(
        font: .custom("PlayfairDisplay-Medium", size: 36, relativeTo: .largeTitle),
        size: 36,
        tracking: -0.025 * 36,
        lineSpacing: 8
    )
    static let recipeTitle = CuppaTextStyle(
        font: .custom("PlayfairDisplay-Medium", size: 24, relativeTo: .title),
        size: 24,
        tracking: -0.020 * 24,
        lineSpacing: 4
    )
    static let section = CuppaTextStyle(
        font: .custom("PlayfairDisplay-Medium", size: 20, relativeTo: .title2),
        size: 20,
        tracking: -0.010 * 20,
        lineSpacing: 4
    )
    static let cardTitle = CuppaTextStyle(
        font: .custom("PlayfairDisplay-Medium", size: 16, relativeTo: .title3),
        size: 16,
        tracking: 0,
        lineSpacing: 4
    )

    // Everything else — Manrope.
    static let body = CuppaTextStyle(
        font: .custom("Manrope-Regular", size: 16, relativeTo: .body),
        size: 16,
        tracking: 0,
        lineSpacing: 4
    )
    static let control = CuppaTextStyle(
        font: .custom("Manrope-SemiBold", size: 13, relativeTo: .subheadline),
        size: 13,
        tracking: 0,
        lineSpacing: 2
    )
    static let meta = CuppaTextStyle(
        font: .custom("Manrope-Medium", size: 11, relativeTo: .caption),
        size: 11,
        tracking: 0.015 * 11,
        lineSpacing: 2
    )
    /// The tiny caption under a featured figure (`Coffee`, `Water`).
    static let label = CuppaTextStyle(
        font: .custom("Manrope-Medium", size: 9, relativeTo: .caption2),
        size: 9,
        tracking: 0.02 * 9,
        lineSpacing: 1
    )
    static let figure = CuppaTextStyle(
        font: .custom("Manrope-Medium", size: 22, relativeTo: .title3),
        size: 22,
        tracking: 0,
        lineSpacing: 2
    )
    /// The four figures across the featured card (`15g`, `2:45`). Measured from
    /// the sample: a 23 px cap at 2x is a 16 unit face.
    static let figureSm = CuppaTextStyle(
        font: .custom("Manrope-Medium", size: 16, relativeTo: .subheadline),
        size: 16,
        tracking: 0,
        lineSpacing: 2
    )
    /// The inline figure line on a list card (`18g · 36g Yield · 1:2 Ratio`).
    static let figureLine = CuppaTextStyle(
        font: .custom("Manrope-Medium", size: 13, relativeTo: .footnote),
        size: 13,
        tracking: 0,
        lineSpacing: 2
    )
}

/// Number formatting shared by the explorer figures. Tenths are dropped when
/// the value is whole, so a dose reads `18g`, not `18.0g`.
enum CuppaFormat {
    static func tenths(_ value: Double) -> String {
        let rounded = (value * 10).rounded() / 10
        if rounded == rounded.rounded() { return String(Int(rounded.rounded())) }
        return String(format: "%.1f", rounded)
    }

    static func clock(_ seconds: Int) -> String {
        String(format: "%d:%02d", seconds / 60, seconds % 60)
    }
}

