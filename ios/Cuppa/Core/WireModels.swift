import Foundation

enum Category: String, Decodable, Sendable, CaseIterable {
    case espresso, pourOver = "pour-over"
    var label: String { self == .espresso ? "Espresso & Milk" : "Pour-Over" }
}

enum Temperature: String, Decodable, Sendable, CaseIterable { case hot, iced }

struct Recipe: Decodable, Sendable, Identifiable {
    let id, title, summary: String
    let category: Category
    let temperature: Temperature
    let doseGrams: Int
    let method: Method
    let preparation, assembly: [String]
    let provenance: Provenance
}

struct Method: Decodable, Sendable {
    let waterTempCelsius: Int
    let brewer, grind: String?
    let hotWaterGrams, iceGrams, durationSeconds: Int?
    let stages: [Stage]?
    let yieldGrams, shotTargetSeconds, milkMl, milkTempCelsius: Int?
    let dilutionWaterMl, condensedMilkGrams, tonicMl: Int?
}

struct Stage: Decodable, Sendable {
    let atSeconds: Int
    let kind, label, instruction: String
    let cumulativeWaterGrams: Int?
}

struct Provenance: Decodable, Sendable {
    let kind, note: String
    let sources: [Source]
}

struct Source: Decodable, Sendable {
    let title, publisher, url: String
    var checkedURL: URL? {
        guard let link = URL(string: url), link.scheme == "https", link.host != nil,
              link.user == nil, link.password == nil else { return nil }
        return link
    }
}

struct Catalog: Decodable, Sendable {
    let schemaVersion: Int
    let recipes: [Recipe]

    static func bundled() throws -> [Recipe] {
        guard let file = Bundle.main.url(forResource: "recipes", withExtension: "json") else {
            throw CocoaError(.fileNoSuchFile)
        }
        let catalog = try JSONDecoder().decode(Self.self, from: Data(contentsOf: file))
        guard catalog.schemaVersion == 1, !catalog.recipes.isEmpty,
              Set(catalog.recipes.map(\.id)).count == catalog.recipes.count,
              catalog.recipes.allSatisfy({ recipe in
                  recipe.doseGrams > 0 && !recipe.id.isEmpty &&
                  recipe.provenance.sources.allSatisfy { $0.checkedURL != nil } &&
                  (recipe.category == .espresso ? recipe.method.yieldGrams != nil && recipe.method.shotTargetSeconds != nil : recipe.method.hotWaterGrams != nil && recipe.method.stages?.isEmpty == false && recipe.method.durationSeconds != nil)
              }) else { throw CocoaError(.fileReadCorruptFile) }
        return catalog.recipes
    }
}
