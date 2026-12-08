import Foundation

/// Conservative filtering for the coffee dose field. It removes only
/// characters that can never appear in a legal dose — further separators and
/// further fraction digits — so complete legal text (`18`, `18.5`, `18,5`,
/// `123`) and text still being typed (`""`, `1`, `18.`) always survive intact.
/// Range checks (5–30 g espresso, 5–100 g pour-over) stay in validation, never
/// in the filter.
enum DoseField {
    static let legalPattern = "^[0-9]+(?:[.,][0-9])?$"
    /// Legal once surrounding whitespace is ignored.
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
    /// At most one `.`/`,` separator and at most one fraction digit; every
    /// digit before the separator is kept, because whole numbers of any length
    /// are legal input. Surrounding whitespace is never part of a dose, so a
    /// legal dose comes back trimmed rather than with the spaces it was typed
    /// or pasted with.
    static func clamp(_ text: String) -> String {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if isValid(trimmed) { return trimmed }
        var result = ""
        var separatorSeen = false
        var fractionSeen = false
        for character in trimmed {
            if character.isASCII, character.isNumber {
                if separatorSeen {
                    guard !fractionSeen else { continue }
                    fractionSeen = true
                }
                result.append(character)
            } else if ((character == "." || character == ",") && result.isEmpty == false && !separatorSeen) {
                separatorSeen = true
                result.append(character)
            }
        }
        return result
    }
}
