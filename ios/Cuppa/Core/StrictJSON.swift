import Foundation

struct ValidationError: Error, LocalizedError, Sendable {
    let code: String
    let path: String
    var errorDescription: String? { "\(path.isEmpty ? "File" : path): \(code.replacingOccurrences(of: "_", with: " ")). Check this value and try again." }
}

/// Token framing runs before Foundation can collapse duplicate object keys.
struct StrictJSON {
    private var bytes: [UInt8]
    private var index = 0
    static func parse(_ data: Data) throws -> Any {
        guard data.count <= 2 * 1024 * 1024 else { throw ValidationError(code: "too_large", path: "") }
        var bytes = Array(data)
        if bytes.starts(with: [239, 187, 191]) { bytes.removeFirst(3) }
        guard String(bytes: bytes, encoding: .utf8) != nil else { throw ValidationError(code: "invalid_json", path: "") }
        var parser = Self(bytes: bytes)
        try parser.value(depth: 1)
        parser.space()
        guard parser.index == bytes.count else { throw ValidationError(code: "invalid_json", path: "") }
        do { return try JSONSerialization.jsonObject(with: Data(bytes), options: [.fragmentsAllowed]) }
        catch { throw ValidationError(code: "invalid_json", path: "") }
    }
    private mutating func space() { while index < bytes.count && [9, 10, 13, 32].contains(bytes[index]) { index += 1 } }
    private mutating func consume(_ byte: UInt8) -> Bool {
        space()
        guard index < bytes.count, bytes[index] == byte else { return false }
        index += 1
        return true
    }
    private mutating func string() throws -> String {
        space()
        let start = index
        guard consume(34) else { throw ValidationError(code: "invalid_json", path: "") }
        while index < bytes.count {
            let byte = bytes[index]
            index += 1
            if byte == 92 { index += 1; continue }
            if byte == 34 {
                let data = Data(bytes[start..<index])
                guard let value = try? JSONSerialization.jsonObject(with: data, options: [.fragmentsAllowed]) as? String else {
                    throw ValidationError(code: "invalid_json", path: "")
                }
                return value
            }
        }
        throw ValidationError(code: "invalid_json", path: "")
    }
    private mutating func value(depth: Int) throws {
        space()
        guard depth <= 12, index < bytes.count else { throw ValidationError(code: "invalid_json", path: "") }
        if consume(123) {
            var keys = Set<String>()
            if consume(125) { return }
            repeat {
                guard keys.insert(try string()).inserted, consume(58) else { throw ValidationError(code: "invalid_json", path: "") }
                try value(depth: depth + 1)
                if consume(125) { return }
            } while consume(44)
            throw ValidationError(code: "invalid_json", path: "")
        }
        if consume(91) {
            if consume(93) { return }
            repeat {
                try value(depth: depth + 1)
                if consume(93) { return }
            } while consume(44)
            throw ValidationError(code: "invalid_json", path: "")
        }
        if bytes[index] == 34 { _ = try string(); return }
        let start = index
        while index < bytes.count && ![9, 10, 13, 32, 44, 93, 125].contains(bytes[index]) { index += 1 }
        guard index > start else { throw ValidationError(code: "invalid_json", path: "") }
        guard (try? JSONSerialization.jsonObject(with: Data(bytes[start..<index]), options: [.fragmentsAllowed])) != nil else {
            throw ValidationError(code: "invalid_json", path: "")
        }
    }
}
