import Foundation

enum BackupImport {
    static func decode(_ data: Data) throws -> Backup {
        let raw = try StrictJSON.parse(data)
        let normalized = try JSONSerialization.data(withJSONObject: raw)
        let backup = try JSONDecoder().decode(Backup.self, from: normalized)
        let encoded = try JSONSerialization.jsonObject(with: JSONEncoder().encode(backup))
        try exactShape(raw, encoded)
        guard backup.format == "cuppa-backup", backup.schemaVersion == 1 else { throw ValidationError(code: "unsupported_version", path: "") }
        guard backup.recipes.count <= 500, backup.favoriteIds.count <= 1500,
              Set(backup.recipes.map(\.id)).count == backup.recipes.count,
              Set(backup.favoriteIds).count == backup.favoriteIds.count else { throw ValidationError(code: "limit_exceeded", path: "") }
        try timestamp(backup.exportedAt)
        for recipe in backup.recipes {
            try Validation.customFields(recipe)
            guard recipe.provenance == nil, let created = recipe.createdAt, let updated = recipe.updatedAt, created <= updated else { throw ValidationError(code: "invalid_field", path: "/recipes") }
            try timestamp(created)
            try timestamp(updated)
        }
        for id in backup.favoriteIds {
            let pattern = id.hasPrefix("custom-") ? "^custom-[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$" : "^[a-z0-9]+(?:-[a-z0-9]+)*$"
            guard (3...64).contains(id.count), id.range(of: pattern, options: .regularExpression) != nil else { throw ValidationError(code: "invalid_field", path: "/favoriteIds") }
        }
        return backup
    }
    private static func timestamp(_ text: String) throws {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        guard text.range(of: "^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}\\.[0-9]{3}Z$", options: .regularExpression) != nil,
              !text.hasPrefix("0000"), let date = formatter.date(from: text), formatter.string(from: date) == text else {
            throw ValidationError(code: "invalid_field", path: "/timestamp")
        }
    }
    private static func exactShape(_ raw: Any, _ encoded: Any) throws {
        if let object = raw as? [String: Any], let other = encoded as? [String: Any] {
            guard Set(object.keys) == Set(other.keys) else { throw ValidationError(code: "invalid_field", path: "") }
            for key in object.keys { try exactShape(object[key]!, other[key]!) }
        } else if let array = raw as? [Any], let other = encoded as? [Any] {
            guard array.count == other.count else { throw ValidationError(code: "invalid_field", path: "") }
            for (a, b) in zip(array, other) { try exactShape(a, b) }
        } else if raw is NSNull { throw ValidationError(code: "invalid_field", path: "") }
    }

    static func read(_ url: URL) throws -> Data {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        var coordinationError: NSError?
        var result: Result<Data, Error> = .failure(ValidationError(code: "storage_failed", path: ""))
        NSFileCoordinator().coordinate(readingItemAt: url, options: [], error: &coordinationError) { coordinated in
            result = Result {
                let handle = try FileHandle(forReadingFrom: coordinated)
                defer { try? handle.close() }
                let data = try handle.read(upToCount: 2 * 1024 * 1024 + 1) ?? Data()
                guard data.count <= 2 * 1024 * 1024 else { throw ValidationError(code: "too_large", path: "") }
                return data
            }
        }
        if let coordinationError { throw coordinationError }
        return try result.get()
    }
}
