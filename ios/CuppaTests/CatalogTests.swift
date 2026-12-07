import XCTest
import UIKit
@testable import Cuppa

final class CatalogTests: XCTestCase {
    func testSharedSeed() throws {
        let recipes = try Catalog.bundled()
        XCTAssertEqual(recipes.count, 18)
        XCTAssertEqual(recipes.first?.id, "hoffmann-ultimate-v60")
        XCTAssertEqual(recipes.first?.method.stages?.last?.atSeconds, 105)
        XCTAssertEqual(recipes.first { $0.id == "cortado" }?.method.milkMl, 45)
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
