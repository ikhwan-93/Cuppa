import Foundation
import SwiftData
import Observation

enum CuppaSchemaV1: VersionedSchema {
    static var versionIdentifier: Schema.Version { .init(1, 0, 0) }
    static var models: [any PersistentModel.Type] { [FavoriteEntity.self, CustomRecipeEntity.self, LibraryMetaEntity.self] }

    @Model final class LibraryMetaEntity {
        @Attribute(.unique) var key: String
        var revision: Int
        init(revision: Int) { key = "library"; self.revision = revision }
    }

    @Model final class CustomRecipeEntity {
        @Attribute(.unique) var id: String
        var recipeJSON: Data
        init(id: String, recipeJSON: Data) { self.id = id; self.recipeJSON = recipeJSON }
    }

    @Model final class FavoriteEntity {
        @Attribute(.unique) var recipeId: String
        init(recipeId: String) { self.recipeId = recipeId }
    }
}

enum CuppaMigrationPlan: SchemaMigrationPlan {
    static var schemas: [any VersionedSchema.Type] { [CuppaSchemaV1.self] }
    static var stages: [MigrationStage] { [] }
}

@MainActor @Observable final class LibraryStore {
    private(set) var favorites: Set<String> = []
    private(set) var recipes: [Recipe] = []
    private(set) var available = false
    private(set) var revision = 0
    var errorMessage: String?
    private var container: ModelContainer?

    init(inMemory: Bool = false, storeURL: URL? = nil) {
        do {
            let schema = Schema(versionedSchema: CuppaSchemaV1.self)
            let configuration: ModelConfiguration
            if let storeURL {
                configuration = ModelConfiguration("CuppaLibrary", schema: schema, url: storeURL, cloudKitDatabase: .none)
            } else {
                if !inMemory {
                    _ = try FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
                }
                configuration = ModelConfiguration("CuppaLibrary", schema: schema,
                    isStoredInMemoryOnly: inMemory, cloudKitDatabase: .none)
            }
            let store = try ModelContainer(for: schema, migrationPlan: CuppaMigrationPlan.self,
                                           configurations: [configuration])
            let context = ModelContext(store)
            context.autosaveEnabled = false
            revision = try context.fetch(FetchDescriptor<CuppaSchemaV1.LibraryMetaEntity>()).first?.revision ?? 0
            favorites = Set(try context.fetch(FetchDescriptor<CuppaSchemaV1.FavoriteEntity>()).map(\.recipeId))
            recipes = try context.fetch(FetchDescriptor<CuppaSchemaV1.CustomRecipeEntity>()).map {
                let recipe = try JSONDecoder().decode(Recipe.self, from: $0.recipeJSON)
                try Validation.customFields(recipe)
                guard recipe.id == $0.id else { throw ValidationError(code: "invalid_field", path: "/id") }
                return recipe
            }.sorted { ($0.updatedAt ?? "") > ($1.updatedAt ?? "") }
            container = store
            available = true
        } catch {
            errorMessage = "Couldn't load your saved data. Existing data has been preserved."
        }
    }

    func save(_ draft: Recipe, expectedUpdatedAt: String?) throws {
        try Validation.customFields(draft)
        guard let container else { throw ValidationError(code: "storage_failed", path: "") }
        let context = ModelContext(container)
        context.autosaveEnabled = false
        do {
            try advanceRevision(in: context)
            let rows = try context.fetch(FetchDescriptor<CuppaSchemaV1.CustomRecipeEntity>())
            let row = rows.first { $0.id == draft.id }
            let previous = try row.map { try JSONDecoder().decode(Recipe.self, from: $0.recipeJSON) }
            guard previous?.updatedAt == expectedUpdatedAt else { throw ValidationError(code: "Recipe changed; reopen editor", path: "") }
            guard row != nil || rows.count < 500 else { throw ValidationError(code: "limit_exceeded", path: "") }
            var recipe = draft
            let formatter = ISO8601DateFormatter()
            formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
            let previousDate = (previous?.updatedAt).flatMap { formatter.date(from: $0) } ?? .distantPast
            let timestamp = formatter.string(from: max(Date(), previousDate.addingTimeInterval(0.001)))
            recipe.createdAt = previous?.createdAt ?? timestamp
            recipe.updatedAt = timestamp
            recipe.provenance = nil
            recipe.title = recipe.title.trimmingCharacters(in: .whitespacesAndNewlines).precomposedStringWithCanonicalMapping
            recipe.summary = recipe.summary.trimmingCharacters(in: .whitespacesAndNewlines).precomposedStringWithCanonicalMapping
            recipe.preparation = recipe.preparation.map { $0.trimmingCharacters(in: .whitespacesAndNewlines).precomposedStringWithCanonicalMapping }
            recipe.assembly = recipe.assembly.map { $0.trimmingCharacters(in: .whitespacesAndNewlines).precomposedStringWithCanonicalMapping }
            recipe.method.stages = recipe.method.stages?.map {
                Stage(atSeconds: $0.atSeconds, kind: $0.kind,
                      label: $0.label.trimmingCharacters(in: .whitespacesAndNewlines).precomposedStringWithCanonicalMapping,
                      instruction: $0.instruction.trimmingCharacters(in: .whitespacesAndNewlines).precomposedStringWithCanonicalMapping,
                      cumulativeWaterGrams: $0.cumulativeWaterGrams)
            }
            let bytes = try JSONEncoder().encode(recipe)
            if let row { row.recipeJSON = bytes }
            else { context.insert(CuppaSchemaV1.CustomRecipeEntity(id: recipe.id, recipeJSON: bytes)) }
            try context.save()
            revision += 1
            recipes.removeAll { $0.id == recipe.id }
            recipes.append(recipe)
            recipes.sort { ($0.updatedAt ?? "") == ($1.updatedAt ?? "") ? $0.id < $1.id : ($0.updatedAt ?? "") > ($1.updatedAt ?? "") }
        } catch { context.rollback(); throw error }
    }

    func delete(_ recipe: Recipe) throws {
        guard let container else { throw ValidationError(code: "storage_failed", path: "") }
        let context = ModelContext(container)
        context.autosaveEnabled = false
        do {
            try advanceRevision(in: context)
            for row in try context.fetch(FetchDescriptor<CuppaSchemaV1.CustomRecipeEntity>()) where row.id == recipe.id { context.delete(row) }
            for row in try context.fetch(FetchDescriptor<CuppaSchemaV1.FavoriteEntity>()) where row.recipeId == recipe.id { context.delete(row) }
            try context.save()
            revision += 1
            recipes.removeAll { $0.id == recipe.id }
            favorites.remove(recipe.id)
        } catch { context.rollback(); throw error }
    }

    func toggleFavorite(_ id: String) {
        guard let container else { return }
        let context = ModelContext(container)
        context.autosaveEnabled = false
        do {
            try advanceRevision(in: context)
            let rows = try context.fetch(FetchDescriptor<CuppaSchemaV1.FavoriteEntity>())
            var next = Set(rows.map(\.recipeId))
            if let row = rows.first(where: { $0.recipeId == id }) {
                context.delete(row)
                next.remove(id)
            } else {
                guard next.count < 1500 else { throw ValidationError(code: "limit_exceeded", path: "/favoriteIds") }
                context.insert(CuppaSchemaV1.FavoriteEntity(recipeId: id))
                next.insert(id)
            }
            try context.save()
            revision += 1
            favorites = next
        } catch {
            context.rollback()
            errorMessage = "Couldn't save favorite. Your previous favorites are unchanged."
        }
    }

    /// What the sync engine reads before a merge: everything the account copy can hold.
    var snapshot: LibrarySnapshot {
        LibrarySnapshot(recipes: recipes, favoriteIds: favorites.sorted())
    }

    /// Writes a merge result in one revision-checked step: recipes present in
    /// `incoming` are upserted, recipes absent from it are deleted, and the
    /// favorites become exactly the incoming set. A stale revision is refused so
    /// a merge built on an older library never clobbers a newer local edit.
    func applyArrival(_ incoming: LibrarySnapshot) throws {
        guard let container else { throw ValidationError(code: "storage_failed", path: "") }
        guard incoming.recipes.count <= 500 else { throw ValidationError(code: "limit_exceeded", path: "/recipes") }
        guard incoming.favoriteIds.count <= 1500 else { throw ValidationError(code: "limit_exceeded", path: "/favoriteIds") }

        var encoded: [String: Data] = [:]
        for recipe in incoming.recipes {
            try Validation.customFields(recipe)
            encoded[recipe.id] = try JSONEncoder().encode(recipe)
        }

        let context = ModelContext(container)
        context.autosaveEnabled = false
        do {
            try advanceRevision(in: context)
            for row in try context.fetch(FetchDescriptor<CuppaSchemaV1.CustomRecipeEntity>()) {
                if let bytes = encoded[row.id] { row.recipeJSON = bytes }
                else { context.delete(row) }
            }
            let existing = Set(try context.fetch(FetchDescriptor<CuppaSchemaV1.CustomRecipeEntity>()).map(\.id))
            for (id, bytes) in encoded where !existing.contains(id) {
                context.insert(CuppaSchemaV1.CustomRecipeEntity(id: id, recipeJSON: bytes))
            }
            for row in try context.fetch(FetchDescriptor<CuppaSchemaV1.FavoriteEntity>()) { context.delete(row) }
            for id in incoming.favoriteIds { context.insert(CuppaSchemaV1.FavoriteEntity(recipeId: id)) }
            try context.save()

            recipes = incoming.recipes.sorted {
                ($0.updatedAt ?? "") == ($1.updatedAt ?? "") ? $0.id < $1.id : ($0.updatedAt ?? "") > ($1.updatedAt ?? "")
            }
            favorites = Set(incoming.favoriteIds)
            revision += 1
        } catch { context.rollback(); throw error }
    }

    func merge(_ backup: Backup, expectedRevision: Int, stockIDs: Set<String>) throws {
        guard expectedRevision == revision, let container else { throw ValidationError(code: "Library changed; preview again", path: "") }
        let context = ModelContext(container)
        context.autosaveEnabled = false
        do {
            try advanceRevision(in: context)
            let rows = try context.fetch(FetchDescriptor<CuppaSchemaV1.CustomRecipeEntity>())
            var merged = Dictionary(uniqueKeysWithValues: recipes.map { ($0.id, $0) })
            for incoming in backup.recipes {
                if let local = merged[incoming.id], (local.updatedAt ?? "") >= (incoming.updatedAt ?? "") { continue }
                merged[incoming.id] = incoming
                let bytes = try JSONEncoder().encode(incoming)
                if let row = rows.first(where: { $0.id == incoming.id }) { row.recipeJSON = bytes }
                else { context.insert(CuppaSchemaV1.CustomRecipeEntity(id: incoming.id, recipeJSON: bytes)) }
            }
            let known = stockIDs.union(merged.keys)
            let nextFavorites = favorites.union(backup.favoriteIds.filter { known.contains($0) })
            guard merged.count <= 500, nextFavorites.count <= 1500 else { throw ValidationError(code: "limit_exceeded", path: "") }
            for id in nextFavorites.subtracting(favorites) { context.insert(CuppaSchemaV1.FavoriteEntity(recipeId: id)) }
            try context.save()
            recipes = merged.values.sorted { ($0.updatedAt ?? "") == ($1.updatedAt ?? "") ? $0.id < $1.id : ($0.updatedAt ?? "") > ($1.updatedAt ?? "") }
            favorites = nextFavorites
            revision += 1
        } catch { context.rollback(); throw error }
    }
    private func advanceRevision(in context: ModelContext) throws {
        let meta = try context.fetch(FetchDescriptor<CuppaSchemaV1.LibraryMetaEntity>()).first
        guard (meta?.revision ?? 0) == revision else { throw ValidationError(code: "Library changed; reopen app", path: "") }
        if let meta { meta.revision += 1 }
        else { context.insert(CuppaSchemaV1.LibraryMetaEntity(revision: revision + 1)) }
    }
}
