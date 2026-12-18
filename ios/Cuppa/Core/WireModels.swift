import Foundation

enum Category: String, Codable, Sendable, CaseIterable {
    case espresso, pourOver = "pour-over"
    var label: String { self == .espresso ? "Espresso & Milk" : "Pour-Over" }
}

enum Temperature: String, Codable, Sendable, CaseIterable { case hot, iced }

struct Recipe: Codable, Sendable, Identifiable {
    var id, title, summary: String
    var category: Category
    var temperature: Temperature
    var doseGrams: Double
    var method: Method
    var preparation, assembly: [String]
    var provenance: Provenance?
    var createdAt: String? = nil
    var updatedAt: String? = nil
    var isCustom: Bool { id.hasPrefix("custom-") }
}

struct Method: Codable, Sendable {
    var waterTempCelsius: Int
    var brewer, grind: String?
    var hotWaterGrams, iceGrams: Double?
    var durationSeconds: Int?
    var stages: [Stage]?
    var yieldGrams: Double?
    var shotTargetSeconds: Int?
    var milkMl: Double?
    var milkTempCelsius: Int?
    var dilutionWaterMl, condensedMilkGrams, tonicMl: Double?
    /// Optional flavourings; espresso only, allowed hot or iced, scaled with the dose.
    var cocoaGrams, sugarGrams, syrupMl, caramelMl: Double?
}

struct Stage: Codable, Sendable {
    let atSeconds: Int
    let kind, label, instruction: String
    let cumulativeWaterGrams: Double?
}

struct Provenance: Codable, Sendable {
    let kind, note: String
    let sources: [Source]
}

struct Source: Codable, Sendable {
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
        let data = try Data(contentsOf: file)
        let object = try StrictJSON.parse(data)
        try Validation.catalog(object)
        let catalog = try JSONDecoder().decode(Self.self, from: JSONSerialization.data(withJSONObject: object))
        try Validation.releaseRange(of: catalog.recipes.count)
        guard catalog.schemaVersion == 1, !catalog.recipes.isEmpty,
              Set(catalog.recipes.map(\.id)).count == catalog.recipes.count,
              catalog.recipes.allSatisfy({ recipe in
                  recipe.doseGrams > 0 && !recipe.id.isEmpty &&
                  recipe.provenance?.sources.allSatisfy { $0.checkedURL != nil } == true &&
                  (recipe.category == .espresso ? recipe.method.yieldGrams != nil && recipe.method.shotTargetSeconds != nil : recipe.method.hotWaterGrams != nil && recipe.method.stages?.isEmpty == false && recipe.method.durationSeconds != nil)
              }) else { throw CocoaError(.fileReadCorruptFile) }
        return catalog.recipes
    }
}
