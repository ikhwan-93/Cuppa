import XCTest
@testable import Cuppa

final class LibraryTests: XCTestCase {
    @MainActor func testReopenPersistentLibrary() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        let url = directory.appendingPathComponent("library.store")
        var recipe = try XCTUnwrap(Catalog.bundled().first)
        recipe.id = "custom-" + UUID().uuidString.lowercased()
        recipe.provenance = nil
        do {
            let store = LibraryStore(storeURL: url)
            XCTAssertTrue(store.available)
            try store.save(recipe, expectedUpdatedAt: nil)
            store.toggleFavorite(recipe.id)
        }
        let reopened = LibraryStore(storeURL: url)
        XCTAssertTrue(reopened.available)
        XCTAssertEqual(reopened.recipes.first?.id, recipe.id)
        XCTAssertTrue(reopened.favorites.contains(recipe.id))
    }
    @MainActor func testBackupMergeIsIdempotentAndRejectsStalePreview() throws {
        let store = LibraryStore(inMemory: true)
        var recipe = try XCTUnwrap(Catalog.bundled().first)
        recipe.id = "custom-" + UUID().uuidString.lowercased()
        recipe.provenance = nil
        recipe.createdAt = "2026-12-07T00:00:00.000Z"
        recipe.updatedAt = recipe.createdAt
        let backup = Backup(format: "cuppa-backup", schemaVersion: 1, exportedAt: recipe.createdAt!, recipes: [recipe], favoriteIds: [recipe.id])
        let decoded = try BackupImport.decode(JSONEncoder().encode(backup))
        try store.merge(decoded, expectedRevision: 0, stockIDs: [])
        XCTAssertEqual(store.recipes.count, 1)
        XCTAssertTrue(store.favorites.contains(recipe.id))
        XCTAssertThrowsError(try store.merge(decoded, expectedRevision: 0, stockIDs: []))
        try store.merge(decoded, expectedRevision: store.revision, stockIDs: [])
        XCTAssertEqual(store.recipes.count, 1)
    }
    @MainActor func testDuplicateEditDeleteAndConflict() throws {
        let store = LibraryStore(inMemory: true)
        var recipe = try XCTUnwrap(Catalog.bundled().first)
        recipe.id = "custom-" + UUID().uuidString.lowercased()
        recipe.provenance = nil
        try store.save(recipe, expectedUpdatedAt: nil)
        let saved = try XCTUnwrap(store.recipes.first)
        XCTAssertNotNil(saved.updatedAt)
        recipe.title = "Edited"
        try store.save(recipe, expectedUpdatedAt: saved.updatedAt)
        XCTAssertEqual(store.recipes.first?.title, "Edited")
        XCTAssertThrowsError(try store.save(recipe, expectedUpdatedAt: saved.updatedAt))
        store.toggleFavorite(recipe.id)
        try store.delete(recipe)
        XCTAssertTrue(store.recipes.isEmpty)
        XCTAssertTrue(store.favorites.isEmpty)
    }
    @MainActor func testFavoriteCommitAndRemoval() {
        let store = LibraryStore(inMemory: true)
        XCTAssertTrue(store.available)
        store.toggleFavorite("hoffmann-ultimate-v60")
        XCTAssertTrue(store.favorites.contains("hoffmann-ultimate-v60"))
        store.toggleFavorite("hoffmann-ultimate-v60")
        XCTAssertTrue(store.favorites.isEmpty)
        XCTAssertNil(store.errorMessage)
    }
}
