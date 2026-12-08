import XCTest
@testable import Cuppa

final class ScalingTests: XCTestCase {
    func testIntegerRounding() {
        XCTAssertEqual(Scaling.quantity(baseTenths: 50, doseTenths: 205, baseDoseTenths: 200), 51)
        XCTAssertEqual(Scaling.quantity(baseTenths: 20, doseTenths: 205, baseDoseTenths: 200), 21)
        XCTAssertEqual(Scaling.quantity(baseTenths: 3000, doseTenths: 233, baseDoseTenths: 200), 3495)
    }
    func testStrictFraming() throws {
        XCTAssertThrowsError(try StrictJSON.parse(Data(#"{"a":1,"\u0061":2}"#.utf8)))
        XCTAssertThrowsError(try StrictJSON.parse(Data(#"{"a":NaN}"#.utf8)))
        XCTAssertThrowsError(try StrictJSON.parse(Data(repeating: 32, count: 2 * 1024 * 1024 + 1)))
        XCTAssertNoThrow(try StrictJSON.parse(Data(#"{"a":1.0}"#.utf8)))
    }
}
