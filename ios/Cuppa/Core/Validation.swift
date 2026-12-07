import Foundation

enum Validation {
    static func catalog(_ value: Any) throws {
        guard let root = value as? [String: Any], root.keys.sorted() == ["recipes", "schemaVersion"],
              root["schemaVersion"] as? Int == 1, let recipes = root["recipes"] as? [[String: Any]], (1...1000).contains(recipes.count) else {
            throw ValidationError(code: "invalid_field", path: "")
        }
        var ids = Set<String>()
        for (index, recipe) in recipes.enumerated() {
            guard let id = recipe["id"] as? String, ids.insert(id).inserted,
                  let title = recipe["title"] as? String, !title.isEmpty,
                  recipe["summary"] as? String != nil, recipe["category"] as? String != nil,
                  recipe["temperature"] as? String != nil, recipe["doseGrams"] as? NSNumber != nil,
                  recipe["method"] as? [String: Any] != nil,
                  recipe["preparation"] as? [String] != nil, recipe["assembly"] as? [String] != nil,
                  recipe["provenance"] as? [String: Any] != nil else {
                throw ValidationError(code: ids.contains(recipe["id"] as? String ?? "") ? "duplicate_id" : "invalid_field", path: "/recipes/\(index)")
            }
        }
    }
}

enum Scaling {
    static func round(_ numerator: Int64, _ denominator: Int64) -> Int64 { (2 * numerator + denominator) / (2 * denominator) }
    static func quantity(baseTenths: Int64, doseTenths: Int64, baseDoseTenths: Int64) -> Int64 { round(baseTenths * doseTenths, baseDoseTenths) }
}
