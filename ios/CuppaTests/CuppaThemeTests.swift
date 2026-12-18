import XCTest
import SwiftUI
import UIKit
@testable import Cuppa

/// Doc 01 §Color, §Spacing, and the two-family type table. These assertions pin
/// the native tokens to the values the web palette was measured against, so the
/// three platforms cannot drift apart silently.
final class CuppaThemeTests: XCTestCase {
    @MainActor
    private func components(_ color: Color) -> (CGFloat, CGFloat, CGFloat, CGFloat) {
        var red: CGFloat = 0, green: CGFloat = 0, blue: CGFloat = 0, alpha: CGFloat = 0
        XCTAssertTrue(UIColor(color).getRed(&red, green: &green, blue: &blue, alpha: &alpha))
        return (red, green, blue, alpha)
    }

    @MainActor
    func testCanvasAndInkMatchTheReference() {
        // The sample is lighter at the top (#123168 at y=4) and darker at the
        // bottom (#0C1534), so `canvasTop` is the light end. Asserting both
        // ends pins the gradient's direction, not just the pair of hexes.
        let canvasTop = components(CuppaPalette.canvasTop)
        XCTAssertEqual(canvasTop.0, 0x12 / 255, accuracy: 0.005)
        XCTAssertEqual(canvasTop.1, 0x31 / 255, accuracy: 0.005)
        XCTAssertEqual(canvasTop.2, 0x67 / 255, accuracy: 0.005)

        let canvas = components(CuppaPalette.canvas)
        XCTAssertEqual(canvas.0, 0x0C / 255, accuracy: 0.005)
        XCTAssertEqual(canvas.1, 0x15 / 255, accuracy: 0.005)
        XCTAssertEqual(canvas.2, 0x34 / 255, accuracy: 0.005)

        let ink = components(CuppaPalette.ink)
        XCTAssertEqual(ink.0, 1, accuracy: 0.005)
        XCTAssertEqual(ink.1, 1, accuracy: 0.005)
        XCTAssertEqual(ink.2, 1, accuracy: 0.005)

        let accent = components(CuppaPalette.accentInk)
        XCTAssertEqual(accent.0, 0x5C / 255, accuracy: 0.005)
        XCTAssertEqual(accent.1, 0xBA / 255, accuracy: 0.005)
        XCTAssertEqual(accent.2, 0xFF / 255, accuracy: 0.005)

        let muted = components(CuppaPalette.mutedInk)
        XCTAssertEqual(muted.0, 0xB6 / 255, accuracy: 0.005)
        XCTAssertEqual(muted.1, 0xC4 / 255, accuracy: 0.005)
        XCTAssertEqual(muted.2, 0xDE / 255, accuracy: 0.005)
    }

    @MainActor
    func testGlassFillsMatchDoc01() {
        let surface = components(CuppaPalette.surfaceFill)
        XCTAssertEqual(surface.0, 0x5A / 255, accuracy: 0.005)
        XCTAssertEqual(surface.3, 0.20, accuracy: 0.01)

        let raised = components(CuppaPalette.raisedFill)
        XCTAssertEqual(raised.0, 0x7D / 255, accuracy: 0.005)
        XCTAssertEqual(raised.3, 0.13, accuracy: 0.01)

        // The floating pill keeps a controlled fill so scroll cannot change it.
        let pill = components(CuppaPalette.pillFill)
        XCTAssertEqual(pill.0, 0x1F / 255, accuracy: 0.005)
        XCTAssertEqual(pill.1, 0x2E / 255, accuracy: 0.005)
        XCTAssertEqual(pill.2, 0x59 / 255, accuracy: 0.005)
        XCTAssertEqual(pill.3, 0.92, accuracy: 0.01)
    }

    func testPillsAreCapsules() {
        XCTAssertEqual(CuppaShapes.control, 10)
        XCTAssertEqual(CuppaShapes.card, 16)
        XCTAssertEqual(CuppaShapes.featured, 24)
        XCTAssertEqual(CuppaShapes.overlay, 28)
        XCTAssertEqual(CuppaShapes.pill, 999)
        XCTAssertEqual(CuppaGlassRole.pill.radius, 999)
        XCTAssertEqual(CuppaGlassRole.featured.radius, 24)
    }

    func testTypeTableMatchesTheCompactColumn() {
        // The sample puts the wordmark above the recipe title (measured cap
        // heights 50 px vs 34 px), so the wordmark leads and the title follows.
        XCTAssertEqual(CuppaType.wordmark.size, 28)
        XCTAssertEqual(CuppaType.display.size, 36)
        XCTAssertEqual(CuppaType.recipeTitle.size, 24)
        XCTAssertEqual(CuppaType.section.size, 20)
        XCTAssertEqual(CuppaType.cardTitle.size, 16)
        XCTAssertEqual(CuppaType.body.size, 16)
        XCTAssertEqual(CuppaType.control.size, 13)
        XCTAssertEqual(CuppaType.meta.size, 11)
        XCTAssertEqual(CuppaType.figure.size, 22)
        XCTAssertEqual(CuppaType.figureSm.size, 16)
        XCTAssertEqual(CuppaType.figureLine.size, 13)
        XCTAssertEqual(CuppaType.label.size, 9)
    }

    func testExplorerLayoutMatchesTheSampleProportions() {
        // Measured from the reference at 360 x 640 pt: 18 pt page margin,
        // 37 / 33 pt segmented controls, and a 38 pt header disc in a 48 pt
        // tap frame.
        XCTAssertEqual(CuppaLayout.pageMargin, 18)
        XCTAssertEqual(CuppaLayout.controlHeight + CuppaLayout.controlPadding * 2, 37)
        XCTAssertEqual(CuppaLayout.compactControlHeight + CuppaLayout.controlPadding * 2, 33)
        XCTAssertEqual(CuppaLayout.headerTap, 48)
        XCTAssertEqual(CuppaLayout.headerDisc, 38)
        XCTAssertEqual(CuppaLayout.headerTap - CuppaLayout.headerDisc, 10)
        XCTAssertEqual(CuppaLayout.navInset * 2 + 276, 360)
        XCTAssertEqual(CuppaLayout.navDisc, 21)
    }

    func testFactsAreDerivedFromTheRecipe() throws {
        let recipe = try XCTUnwrap(
            try Catalog.bundled().first { $0.id == "hoffmann-ultimate-v60" }
        )
        let facts = RecipeFacts(recipe: recipe)
        XCTAssertEqual(facts.dose, "30g")
        XCTAssertEqual(facts.water, "500g")
        XCTAssertEqual(facts.time, "3:30")
        XCTAssertEqual(facts.ratio, "1:16.7")
        XCTAssertEqual(facts.temperature, "98°C")
        XCTAssertTrue(facts.summaryLine.contains("1:16.7 ratio"))
    }
}
