package com.cuppa.coffee.core.model

/**
 * Stable issue codes and JSON Pointer paths. Core modules never leak raw JSON,
 * URLs or exceptions; the UI maps codes to localised copy.
 */
enum class IssueCode {
    INVALID_JSON,
    TOO_LARGE,
    UNSUPPORTED_VERSION,
    INVALID_FIELD,
    REQUIRED,
    OUT_OF_RANGE,
    DUPLICATE_ID,
    SCHEDULE_INVALID,
    LIMIT_EXCEEDED,
    STORAGE_FAILED,
}

/** [path] is a JSON Pointer, e.g. `/method/stages/2/atSeconds`. */
data class Issue(val path: String, val code: IssueCode)

sealed interface Result<out T> {
    data class Ok<T>(val value: T) : Result<T>
    data class Fail(val issues: List<Issue>) : Result<Nothing>
}

fun <T> ok(value: T): Result<T> = Result.Ok(value)

fun <T> fail(issues: List<Issue>): Result<T> = Result.Fail(issues)

fun issue(path: String, code: IssueCode): Issue = Issue(path, code)

fun firstIssue(issues: List<Issue>): Issue? = issues.firstOrNull()
