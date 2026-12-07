import XCTest
@testable import Cuppa

final class LibraryTests: XCTestCase {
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
