import SwiftUI

/// Viewer-facing chrome on recipe screens. Stock recipe data stays English and
/// is never passed through here. Copy is wrapped in `NSLocalizedString` with an
/// explicit key and comment so the string catalog can translate every call
/// site; argument-taking keys carry `%@` in the catalog and are filled after
/// lookup so the catalog holds a single stable format string.
enum RecipeCopy {
    /// The catalog file is `RecipeCopy.xcstrings`, so its table is `RecipeCopy`.
    /// `NSLocalizedString`'s default table is `Localizable`, which would never
    /// find this catalog and would silently fall back to the key.
    static let table = "RecipeCopy"

    static func text(_ key: String, _ comment: String) -> String {
        localized(key, comment)
    }
    /// Looks the key up in this app's `main` bundle in the catalog's own table.
    /// `XCTest` asserts that the table is found, so a missing catalog fails CI
    /// instead of silently falling back to the key.
    static func localized(_ key: String, _ comment: String) -> String {
        Bundle.main.localizedString(forKey: key, value: nil, table: table)
    }
    static func formatted(_ key: String, _ comment: String, _ arguments: CVarArg...) -> String {
        String(format: localized(key, comment), arguments: arguments)
    }
    static var quantityHeading: String { text("At a glance", "Calculator heading on recipe detail") }
    static var scheduleHeading: String { text("Schedule", "Pour stage schedule heading on recipe detail") }
    static var preparationHeading: String { text("Preparation", "Preparation heading on recipe detail") }
    static var assemblyHeading: String { text("Assembly", "Assembly heading on recipe detail") }
    static var sourcesHeading: String { text("Sources and attribution", "Provenance disclosure on recipe detail") }
    static var duplicate: String { text("Duplicate", "Copies a recipe into an editable custom recipe") }
    static var resetDose: String { text("Reset dose", "Restores the saved coffee dose in the calculator") }
    static var startBrew: String { text("Start guided brew", "Starts the guided brew for this recipe") }
    static var hotWater: String { text("Hot water", "Method quantity label") }
    static var shotYield: String { text("Shot yield", "Method quantity label") }
    static var ice: String { text("Ice", "Method quantity label") }
    static var milk: String { text("Milk", "Method quantity label") }
    static var condensedMilk: String { text("Condensed milk", "Method quantity label") }
    static var dilutionWater: String { text("Dilution water", "Method quantity label") }
    static var tonic: String { text("Tonic", "Method quantity label") }
    static var cocoa: String { text("Cocoa", "Method quantity label") }
    static var sugar: String { text("Sugar", "Method quantity label") }
    static var syrup: String { text("Vanilla syrup", "Method quantity label") }
    static var caramel: String { text("Caramel", "Method quantity label") }
    static var waterTemperature: String { text("Water temperature", "Method quantity label") }
    static var milkTemperature: String { text("Milk temperature", "Method quantity label") }
    static var shotTarget: String { text("Shot target", "Method time label") }
    static var duration: String { text("Duration", "Method time label") }
    static var grind: String { text("Grind", "Method label") }
    static var brewer: String { text("Brewer", "Method label") }
    static var thisPour: String { text("This pour", "Water added by one stage") }
    static var totalWater: String { text("Total", "Cumulative water at a stage") }
    static var emptyActions: String { text("Actions have no water target.", "Shown for an action stage in the editor") }
    static var stockHeading: String { text("Stock recipes", "Library section listing read-only stock recipes") }
    static var savedStockHeading: String { text("Saved from stock", "Library section listing favorited stock recipes") }
    static var customHeading: String { text("My recipes", "Library section listing editable custom recipes") }
    static var noCustomRecipes: String { text("No custom recipes yet", "Empty state for the custom recipe section") }
    static var addRecipe: String { text("Add recipe", "Creates a new custom recipe") }
    static var deleteRecipeTitle: String { text("Delete recipe?", "Delete confirmation title") }
    static var deleteRecipe: String { text("Delete", "Delete confirmation action") }
    static var deleteFailed: String { text("Couldn't delete recipe.", "Delete failure notice") }
    static var ingredientsHeading: String { text("Ingredients", "Method quantities heading in the editor") }
    static var actionHeading: String { text("Action", "Action stage heading in the editor") }
    static var timeHeading: String { text("Time", "Stage time label in the editor") }
    static var targetHeading: String { text("Target", "Stage water target label in the editor") }
    static var recipeTitle: String { text("Recipe", "Navigation title for recipe detail") }

    static func deleteRecipeMessage(_ title: String) -> String {
        formatted("Delete %@ and its favorite? This cannot be undone.",
                  "Delete confirmation; argument is the recipe title", title)
    }
    static func brewTime(_ value: String) -> String {
        formatted("Time %@", "Brew elapsed time; argument is m:ss", value)
    }
    static func dose(_ value: String) -> String {
        formatted("Coffee dose: %@ g", "Calculator dose stepper; argument is grams", value)
    }
}
