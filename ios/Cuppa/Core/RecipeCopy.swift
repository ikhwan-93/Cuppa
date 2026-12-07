import SwiftUI

/// Viewer-facing chrome on recipe screens. Stock recipe data stays English and
/// is never passed through here. Wrapped in `NSLocalizedString` with an
/// explicit key and comment so a string catalog can translate every call site
/// without the key being widened into a format string.
enum RecipeCopy {
    static func text(_ key: String, _ comment: String) -> String {
        String(localized: String.LocalizationValue(key), comment: comment)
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
    static func deleteRecipeMessage(_ title: String) -> String {
        String(localized: String.LocalizationValue("Delete \(title) and its favorite? This cannot be undone."),
               comment: "Delete confirmation; argument is the recipe title")
    }
    static var ingredientsHeading: String { text("Ingredients", "Method quantities heading in the editor") }
    static var actionHeading: String { text("Action", "Action stage heading in the editor") }
    static var timeHeading: String { text("Time", "Stage time label in the editor") }
    static var targetHeading: String { text("Target", "Stage water target label in the editor") }
    static func brewTime(_ value: String) -> String {
        String(localized: String.LocalizationValue("Time \(value)"), comment: "Brew elapsed time; argument is m:ss")
    }
    static func dose(_ value: String) -> String {
        String(localized: String.LocalizationValue("Coffee dose: \(value) g"), comment: "Calculator dose stepper; argument is grams")
    }
    static var recipeTitle: String { text("Recipe", "Navigation title for recipe detail") }
}
