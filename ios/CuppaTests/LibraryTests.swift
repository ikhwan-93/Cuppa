import XCTest
@testable import Cuppa

final class LibraryTests: XCTestCase {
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
