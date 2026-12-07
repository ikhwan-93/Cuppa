import Foundation
import SwiftData
import Observation

enum CuppaSchemaV1: VersionedSchema {
    static var versionIdentifier: Schema.Version { .init(1, 0, 0) }
    static var models: [any PersistentModel.Type] { [FavoriteEntity.self, CustomRecipeEntity.self] }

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
    var errorMessage: String?
    private var container: ModelContainer?

    init(inMemory: Bool = false) {
        do {
            let schema = Schema(versionedSchema: CuppaSchemaV1.self)
            let configuration = ModelConfiguration("CuppaLibrary", schema: schema,
                isStoredInMemoryOnly: inMemory, cloudKitDatabase: .none)
            let store = try ModelContainer(for: schema, migrationPlan: CuppaMigrationPlan.self,
                                           configurations: [configuration])
            let context = ModelContext(store)
            context.autosaveEnabled = false
            favorites = Set(try context.fetch(FetchDescriptor<CuppaSchemaV1.FavoriteEntity>()).map(\.recipeId))
            recipes = try context.fetch(FetchDescriptor<CuppaSchemaV1.CustomRecipeEntity>()).map {
                try JSONDecoder().decode(Recipe.self, from: $0.recipeJSON)
            }.sorted { ($0.updatedAt ?? "") > ($1.updatedAt ?? "") }
            container = store
            available = true
        } catch {
            errorMessage = "Couldn't load your saved data. Existing data has been preserved."
        }
    }

    func save(_ draft: Recipe, expectedUpdatedAt: String?) throws {
        guard let container else { throw ValidationError(code: "storage_failed", path: "") }
        let context = ModelContext(container)
        context.autosaveEnabled = false
        do {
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
            let bytes = try JSONEncoder().encode(recipe)
            if let row { row.recipeJSON = bytes }
            else { context.insert(CuppaSchemaV1.CustomRecipeEntity(id: recipe.id, recipeJSON: bytes)) }
            try context.save()
            recipes.removeAll { $0.id == recipe.id }
            recipes.append(recipe)
            recipes.sort { ($0.updatedAt ?? "", $0.id) > ($1.updatedAt ?? "", $1.id) }
        } catch { context.rollback(); throw error }
    }

    func delete(_ recipe: Recipe) throws {
        guard let container else { throw ValidationError(code: "storage_failed", path: "") }
        let context = ModelContext(container)
        context.autosaveEnabled = false
        do {
            for row in try context.fetch(FetchDescriptor<CuppaSchemaV1.CustomRecipeEntity>()) where row.id == recipe.id { context.delete(row) }
            for row in try context.fetch(FetchDescriptor<CuppaSchemaV1.FavoriteEntity>()) where row.recipeId == recipe.id { context.delete(row) }
            try context.save()
            recipes.removeAll { $0.id == recipe.id }
            favorites.remove(recipe.id)
        } catch { context.rollback(); throw error }
    }

    func toggleFavorite(_ id: String) {
        guard let container else { return }
        let context = ModelContext(container)
        context.autosaveEnabled = false
        do {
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
            favorites = next
        } catch {
            context.rollback()
            errorMessage = "Couldn't save favorite. Your previous favorites are unchanged."
        }
    }
}
