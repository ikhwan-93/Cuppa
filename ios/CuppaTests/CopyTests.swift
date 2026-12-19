import XCTest
@testable import Cuppa

final class CopyTests: XCTestCase {
    /// Builds an editable copy of a stock recipe the same way the Duplicate
    /// action does, without constructing the editor view.
    static func customCopy(of recipe: Recipe, id: String = "custom-" + UUID().uuidString.lowercased()) -> Recipe {
        var copy = recipe
        copy.id = id
        copy.createdAt = nil
        copy.updatedAt = nil
        copy.provenance = nil
        return copy
    }
    func testDoseFilterKeepsLegalText() {
        for legal in ["5", "18", "18.5", "18,5", "100", "30.0", "7,2"] {
            XCTAssertEqual(DoseField.clamp(legal), legal, "Legal dose \(legal) must pass untouched")
            XCTAssertNotNil(DoseField.parse(legal), "Legal dose \(legal) must parse")
        }
    }
    func testDoseFilterDropsExtraCharacters() {
        XCTAssertEqual(DoseField.clamp("1a8.5g"), "18.5")
        XCTAssertEqual(DoseField.clamp("123"), "123", "Every whole digit is kept; range is validated, not filtered")
        XCTAssertEqual(DoseField.clamp("18.55"), "18.5")
        XCTAssertEqual(DoseField.clamp("1.2.3"), "1.2")
        XCTAssertEqual(DoseField.clamp("18,5"), "18,5", "A comma separator is legal input")
        XCTAssertEqual(DoseField.clamp("abc"), "")
        XCTAssertEqual(DoseField.clamp("."), "")
        XCTAssertEqual(DoseField.clamp(".5"), "5", "A leading separator is dropped with the digits before it intact")
        XCTAssertEqual(DoseField.clamp(""), "")
    }
    func testDoseFilterPreservesPartiallyTypedText() {
        XCTAssertEqual(DoseField.clamp("18."), "18.")
        XCTAssertEqual(DoseField.clamp("9"), "9")
        XCTAssertEqual(DoseField.clamp(" 18"), "18", "Leading whitespace is never part of a legal dose")
        XCTAssertEqual(DoseField.clamp("18 "), "18", "Trailing whitespace is trimmed by parse, not kept in the field")
    }
    func testEditorFieldMappingIgnoresNonFieldPaths() {
        XCTAssertEqual(RecipeEditor.field(for: "/title")?.0, .title)
        XCTAssertEqual(RecipeEditor.field(for: "/summary")?.0, .summary)
        XCTAssertEqual(RecipeEditor.field(for: "/doseGrams")?.0, .dose)
        XCTAssertEqual(RecipeEditor.field(for: "/preparation/2")?.0, .preparation(0))
        XCTAssertEqual(RecipeEditor.field(for: "/assembly/0")?.0, .assembly(0))
        XCTAssertEqual(RecipeEditor.field(for: "/method/hotWaterGrams")?.0, .method("hotWaterGrams"))
        XCTAssertEqual(RecipeEditor.field(for: "/method/waterTempCelsius")?.0, .method("waterTempCelsius"))
        XCTAssertNil(RecipeEditor.field(for: "Recipe changed; reopen editor"))
        XCTAssertNil(RecipeEditor.field(for: ""))
    }
    @MainActor func testRecipeCopyIsLocalizedWithoutFormatVerbs() throws {
        let strings = [RecipeCopy.quantityHeading, RecipeCopy.scheduleHeading, RecipeCopy.preparationHeading,
                       RecipeCopy.assemblyHeading, RecipeCopy.ingredientsHeading, RecipeCopy.actionHeading,
                       RecipeCopy.timeHeading, RecipeCopy.targetHeading, RecipeCopy.stockHeading,
                       RecipeCopy.savedStockHeading, RecipeCopy.customHeading, RecipeCopy.noCustomRecipes,
                       RecipeCopy.emptyActions, RecipeCopy.thisPour, RecipeCopy.totalWater]
        for value in strings {
            XCTAssertFalse(value.isEmpty)
            XCTAssertFalse(value.contains("%"), "Static copy must not contain format verbs: \(value)")
        }
        XCTAssertEqual(RecipeCopy.dose("18.5"), "Coffee dose: 18.5 g")
        XCTAssertEqual(RecipeCopy.deleteRecipeMessage("V60"), "Delete V60 and its favorite? This cannot be undone.")
        XCTAssertEqual(RecipeCopy.brewTime("01:05"), "Time 01:05")
        for extra in ["At a glance", "Schedule", "Preparation", "Assembly", "Ingredients", "Action",
                      "Time", "Target", "Stock recipes", "Saved from stock", "My recipes", "No custom recipes yet"] {
            XCTAssertFalse(RecipeCopy.localized(extra, "test").isEmpty, "Every wrapped key resolves")
        }
        // Call sites must agree with the catalog values, not just the keys.
        XCTAssertEqual(RecipeCopy.quantityHeading, RecipeCopy.localized("At a glance", "test"))
        XCTAssertEqual(RecipeCopy.stockHeading, RecipeCopy.localized("Stock recipes", "test"))
        XCTAssertEqual(RecipeCopy.emptyActions, RecipeCopy.localized("Actions have no water target.", "test"))
        // The catalog ships compiled as `<lang>.lproj/RecipeCopy.strings`; a build
        // that copies the source instead leaves `RecipeCopy.xcstrings` in the
        // bundle. Either way the English values must be the ones the app looks up.
        let lprojs = (Bundle.main.urls(forResourcesWithExtension: "lproj", subdirectory: nil) ?? [])
            .compactMap { Bundle(url: $0) }
        let compiled = lprojs.compactMap { $0.url(forResource: "RecipeCopy", withExtension: "strings") }.first
        let url = try XCTUnwrap(compiled ?? Bundle.main.url(forResource: "RecipeCopy", withExtension: "xcstrings"),
                                "String catalog must ship in the app bundle")
        var entries: [String: String] = [:]
        if compiled != nil {
            entries = try XCTUnwrap(NSDictionary(contentsOf: url) as? [String: String],
                                    "The compiled catalog must be a string table")
        } else {
            let catalog = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
            let strings = try XCTUnwrap(catalog["strings"] as? [String: Any])
            for (key, value) in strings {
                let entry = try XCTUnwrap(value as? [String: Any], "Malformed catalog entry for \(key)")
                let english = try XCTUnwrap((entry["localizations"] as? [String: Any])?["en"] as? [String: Any])
                entries[key] = try XCTUnwrap((english["stringUnit"] as? [String: Any])?["value"] as? String)
            }
        }
        for key in ["At a glance", "Schedule", "Preparation", "Assembly", "Ingredients", "Action", "Time",
                    "Target", "Stock recipes", "Saved from stock", "My recipes", "No custom recipes yet",
                    "Actions have no water target.", "Coffee dose: %@ g", "Delete %@ and its favorite? This cannot be undone.",
                    "Time %@", "Cocoa", "Sugar", "Vanilla syrup", "Caramel"] {
            let unit = try XCTUnwrap(entries[key], "Missing string catalog entry for \(key)")
            if key.contains("%@") {
                XCTAssertEqual(unit.components(separatedBy: "%@").count - 1, 1, "\(key) must carry exactly one %@")
            } else {
                XCTAssertFalse(unit.contains("%"), "\(unit) must not be treated as a format string")
            }
            XCTAssertEqual(RecipeCopy.localized(key, "test"), unit, "Looked-up key must resolve in this bundle")
        }
        XCTAssertEqual(entries.count, 44)
        XCTAssertNotNil(Bundle.main.object(forInfoDictionaryKey: "CFBundleDevelopmentRegion"))
    }
    func testStockRecipesStayReachableFromMyRecipes() throws {
        let stock = try Catalog.bundled()
        let custom = [Self.customCopy(of: stock[0], id: "custom-11111111-1111-4111-8111-111111111111")]
        let sections = LibraryView.sections(custom: custom, stock: stock, favorites: [])
        XCTAssertEqual(sections.map(\.title), [RecipeCopy.customHeading, RecipeCopy.stockHeading])
        XCTAssertEqual(sections.last?.recipes.count, stock.count, "Every stock recipe has a detail link in the library tab")
        XCTAssertTrue(sections.last!.recipes.contains { $0.id == "hoffmann-ultimate-v60" })
        let duplicated = Self.customCopy(of: stock[0])
        XCTAssertNotEqual(duplicated.id, stock[0].id)
        XCTAssertTrue(duplicated.isCustom, "Duplicate produces an editable custom identity")
        XCTAssertNil(duplicated.provenance)
        XCTAssertNoThrow(try Validation.customFields(duplicated))
    }
    func testFavoriteStockAppearsInSavedSection() throws {
        let stock = try Catalog.bundled()
        let sections = LibraryView.sections(custom: [], stock: stock, favorites: [stock[1].id])
        XCTAssertEqual(sections.map(\.title), [RecipeCopy.customHeading, RecipeCopy.savedStockHeading, RecipeCopy.stockHeading])
        XCTAssertEqual(sections[1].recipes.map(\.id), [stock[1].id])
        let unfavorited = LibraryView.sections(custom: [], stock: stock, favorites: ["unknown-id"])
        XCTAssertEqual(unfavorited.map(\.title), [RecipeCopy.customHeading, RecipeCopy.stockHeading])
        let empty = LibraryView.sections(custom: [], stock: [], favorites: [])
        XCTAssertEqual(empty.map(\.title), [RecipeCopy.customHeading])
    }
}
