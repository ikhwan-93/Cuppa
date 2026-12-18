import Foundation

enum Validation {
    /// Release builds ship a curated catalog of this size; web and Android
    /// assert the same range, so iOS refuses a catalog they would refuse.
    static let releaseMinEntries = 16
    static let releaseMaxEntries = 24

    static func releaseRange(of count: Int) throws {
        guard (releaseMinEntries...releaseMaxEntries).contains(count) else {
            throw ValidationError(code: "limit_exceeded", path: "/recipes")
        }
    }

    static func customFields(_ recipe: Recipe) throws {
        func require(_ valid: Bool, _ path: String) throws {
            if !valid { throw ValidationError(code: "invalid_field", path: path) }
        }
        func text(_ value: String, _ max: Int) -> Bool {
            let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
            return (1...max).contains(trimmed.unicodeScalars.count) && !trimmed.unicodeScalars.contains { $0.value < 32 || (127...159).contains($0.value) }
        }
        func amount(_ value: Double?, _ bounds: ClosedRange<Double>) -> Bool {
            guard let value, value.isFinite, bounds.contains(value) else { return false }
            return abs(value * 10 - (value * 10).rounded()) < 1e-7
        }
        try require(recipe.id.range(of: "^custom-[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$", options: .regularExpression) != nil, "/id")
        try require(text(recipe.title, 80), "/title")
        try require(text(recipe.summary, 180), "/summary")
        try require((1...12).contains(recipe.preparation.count) && recipe.preparation.allSatisfy { text($0, 280) }, "/preparation")
        try require((1...12).contains(recipe.assembly.count) && recipe.assembly.allSatisfy { text($0, 280) }, "/assembly")
        try require(amount(recipe.doseGrams, 5...(recipe.category == .espresso ? 30 : 100)), "/doseGrams")
        let method = recipe.method
        try require((recipe.category == .espresso ? 80...100 : 75...100).contains(method.waterTempCelsius), "/method/waterTempCelsius")
        if recipe.temperature == .hot { try require(method.iceGrams == nil, "/method/iceGrams") }
        else { try require(amount(method.iceGrams, 1...(recipe.category == .espresso ? 500 : 1500)), "/method/iceGrams") }
        if recipe.category == .espresso {
            try require(method.brewer == nil && method.grind == nil && method.stages == nil && method.durationSeconds == nil && method.hotWaterGrams == nil, "/method")
            try require(amount(method.yieldGrams, 5...150), "/method/yieldGrams")
            try require((5...120).contains(method.shotTargetSeconds ?? 0), "/method/shotTargetSeconds")
            for (key, value, maximum) in [("milkMl", method.milkMl, 600.0), ("tonicMl", method.tonicMl, 600.0), ("dilutionWaterMl", method.dilutionWaterMl, 600.0), ("condensedMilkGrams", method.condensedMilkGrams, 200.0), ("cocoaGrams", method.cocoaGrams, 200.0), ("sugarGrams", method.sugarGrams, 200.0), ("syrupMl", method.syrupMl, 600.0), ("caramelMl", method.caramelMl, 600.0)] {
                if value != nil { try require(amount(value, 1...maximum), "/method/" + key) }
            }
            if let temperature = method.milkTempCelsius { try require(method.milkMl != nil && recipe.temperature == .hot && (40...75).contains(temperature), "/method/milkTempCelsius") }
            try require(method.tonicMl == nil || recipe.temperature == .iced, "/method/tonicMl")
        } else {
            try require(method.yieldGrams == nil && method.shotTargetSeconds == nil && method.milkMl == nil && method.milkTempCelsius == nil && method.tonicMl == nil && method.dilutionWaterMl == nil && method.condensedMilkGrams == nil && method.cocoaGrams == nil && method.sugarGrams == nil && method.syrupMl == nil && method.caramelMl == nil, "/method")
            try require(amount(method.hotWaterGrams, 10...2000), "/method/hotWaterGrams")
            try require(["v60", "kalita-wave", "chemex", "other"].contains(method.brewer ?? ""), "/method/brewer")
            try require(["fine", "medium-fine", "medium", "medium-coarse", "coarse"].contains(method.grind ?? ""), "/method/grind")
            try require((15...1800).contains(method.durationSeconds ?? 0), "/method/durationSeconds")
            let stages = method.stages ?? []
            try require((1...20).contains(stages.count) && stages.first?.kind == "pour" && stages.first?.atSeconds == 0, "/method/stages")
            var time = -1
            var target = 0.0
            for (index, stage) in stages.enumerated() {
                let path = "/method/stages/\(index)"
                try require(stage.atSeconds > time && stage.atSeconds < (method.durationSeconds ?? 0), path + "/atSeconds")
                try require(text(stage.label, 48) && text(stage.instruction, 280), path)
                if stage.kind == "pour" {
                    try require(amount(stage.cumulativeWaterGrams, 0.1...(method.hotWaterGrams ?? 0.1)) && (stage.cumulativeWaterGrams ?? 0) > target, path + "/cumulativeWaterGrams")
                    target = stage.cumulativeWaterGrams ?? 0
                } else { try require(stage.kind == "action" && stage.cumulativeWaterGrams == nil, path + "/kind") }
                time = stage.atSeconds
            }
            try require(target == method.hotWaterGrams, "/method/stages")
        }
    }
    static func catalog(_ value: Any) throws {
        guard let root = value as? [String: Any], root.keys.sorted() == ["recipes", "schemaVersion"],
              root["schemaVersion"] as? Int == 1, let recipes = root["recipes"] as? [[String: Any]], (1...1000).contains(recipes.count) else {
            throw ValidationError(code: "invalid_field", path: "")
        }
        var ids = Set<String>()
        for (index, recipe) in recipes.enumerated() {
            guard let id = recipe["id"] as? String else { throw ValidationError(code: "invalid_field", path: "/recipes/\(index)/id") }
            guard ids.insert(id).inserted else { throw ValidationError(code: "duplicate_id", path: "/recipes/\(index)/id") }
            guard
                  let title = recipe["title"] as? String, !title.isEmpty,
                  recipe["summary"] as? String != nil, recipe["category"] as? String != nil,
                  recipe["temperature"] as? String != nil, recipe["doseGrams"] as? NSNumber != nil,
                  recipe["method"] as? [String: Any] != nil,
                  recipe["preparation"] as? [String] != nil, recipe["assembly"] as? [String] != nil,
                  recipe["provenance"] as? [String: Any] != nil else {
                throw ValidationError(code: "invalid_field", path: "/recipes/\(index)")
            }
        }
    }
}

enum Scaling {
    static func round(_ numerator: Int64, _ denominator: Int64) -> Int64 { (2 * numerator + denominator) / (2 * denominator) }
    static func quantity(baseTenths: Int64, doseTenths: Int64, baseDoseTenths: Int64) -> Int64 { round(baseTenths * doseTenths, baseDoseTenths) }
}
