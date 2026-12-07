import Foundation
import SwiftData
import Observation

enum CuppaSchemaV1: VersionedSchema {
    static var versionIdentifier: Schema.Version { .init(1, 0, 0) }
    static var models: [any PersistentModel.Type] { [FavoriteEntity.self] }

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
            container = store
            available = true
        } catch {
            errorMessage = "Couldn't load your saved data. Existing data has been preserved."
        }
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
