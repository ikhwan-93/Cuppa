import XCTest
import UIKit
@testable import Cuppa

final class CatalogTests: XCTestCase {
    func testSharedSeed() throws {
        let recipes = try Catalog.bundled()
        XCTAssertEqual(recipes.count, 24)
        XCTAssertEqual(recipes.first?.id, "hoffmann-ultimate-v60")
        XCTAssertEqual(recipes.first?.method.stages?.last?.atSeconds, 105)
        XCTAssertEqual(recipes.first { $0.id == "cortado" }?.method.milkMl, 45)
    }

    func testReleaseRangeIsEnforcedAtBothEnds() throws {
        // The shipped catalog is inside the range.
        XCTAssertNoThrow(try Validation.releaseRange(of: 24))
        XCTAssertNoThrow(try Validation.releaseRange(of: 16))
        XCTAssertThrowsError(try Validation.releaseRange(of: 15)) { error in
            XCTAssertEqual((error as? ValidationError)?.code, "limit_exceeded")
            XCTAssertEqual((error as? ValidationError)?.path, "/recipes")
        }
        XCTAssertThrowsError(try Validation.releaseRange(of: 25)) { error in
            XCTAssertEqual((error as? ValidationError)?.code, "limit_exceeded")
        }
    }

    func testFlavourFieldsDecodeAndValidate() throws {
        let recipes = try Catalog.bundled()
        let mocha = try XCTUnwrap(recipes.first { $0.id == "mocha" })
        XCTAssertEqual(mocha.method.cocoaGrams, 5)
        XCTAssertEqual(mocha.method.sugarGrams, 8)
        XCTAssertNil(mocha.method.syrupMl)
        let macchiato = try XCTUnwrap(recipes.first { $0.id == "iced-caramel-macchiato" })
        XCTAssertEqual(macchiato.method.syrupMl, 10)
        XCTAssertEqual(macchiato.method.caramelMl, 10)

        // Field rules live in `customFields`, which also requires a custom id, so give the copies one.
        func asCustom(_ recipe: Recipe) -> Recipe { var copy = recipe; copy.id = "custom-00000000-0000-4000-8000-000000000001"; return copy }
        XCTAssertNoThrow(try Validation.customFields(asCustom(mocha)), "A mocha with valid flavour fields passes")

        var tooMuch = asCustom(mocha)
        tooMuch.method.cocoaGrams = 201
        XCTAssertThrowsError(try Validation.customFields(tooMuch)) { error in
            XCTAssertEqual((error as? ValidationError)?.path, "/method/cocoaGrams", "A flavour field above its range is rejected at its own path")
        }

        var pourOverWithCocoa = asCustom(try XCTUnwrap(recipes.first { $0.id == "hoffmann-ultimate-v60" }))
        pourOverWithCocoa.method.cocoaGrams = 5
        XCTAssertThrowsError(try Validation.customFields(pourOverWithCocoa)) { error in
            XCTAssertEqual((error as? ValidationError)?.path, "/method", "A flavour field on a pour-over is rejected")
        }
    }

    @MainActor func testFontsAndManifest() throws {
        let fonts = try XCTUnwrap(Bundle.main.object(forInfoDictionaryKey: "UIAppFonts") as? [String])
        XCTAssertEqual(fonts.count, 6)
        for file in fonts {
            XCTAssertNotNil(Bundle.main.url(forResource: file, withExtension: nil))
            XCTAssertNotNil(UIFont(name: (file as NSString).deletingPathExtension, size: 16))
        }
        XCTAssertNotNil(Bundle.main.url(forResource: "PrivacyInfo", withExtension: "xcprivacy"))
    }
}
