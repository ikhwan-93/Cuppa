import Foundation

/// Conservative filtering for the coffee dose text field. It only ever
/// removes characters that can never form a legal dose, so complete legal
/// text — including pasted `18.5`, `18,5` or a trailing separator typed
/// mid-entry — passes through unchanged.
enum DoseField {
    static let legalPattern = "^[0-9]+(?:[.,][0-9])?$"
    /// Legal input once surrounding whitespace is ignored.
    static func isValid(_ text: String) -> Bool {
        isLegal(text.trimmingCharacters(in: .whitespacesAndNewlines))
    }
    private static func isLegal(_ text: String) -> Bool {
        text.range(of: legalPattern, options: .regularExpression) != nil
    }
    static func parse(_ text: String) -> Double? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard isLegal(trimmed) else { return nil }
        return Double(trimmed.replacingOccurrences(of: ",", with: "."))
    }
    /// At most one whole digit, at most one `.`/`,` separator and at most one
    /// fraction digit. Legal text comes back unchanged, and text that is still
    /// being typed (`""`, `"1"`, `"18."`) is preserved so the caret never
    /// fights the writer.
    static func clamp(_ text: String) -> String {
        if isValid(text) { return text }
        var whole: Character?
        var separator: Character?
        var fraction: Character?
        for character in text {
            if character.isASCII, character.isNumber {
                if separator == nil {
                    if whole == nil { whole = character }
                } else if fraction == nil {
                    fraction = character
                }
            } else if character == "." || character == "," {
                if whole != nil, separator == nil { separator = character }
            }
        }
        guard let whole else { return "" }
        return String(whole) + (separator.map { String($0) } ?? "") + (fraction.map { String($0) } ?? "")
    }
}
