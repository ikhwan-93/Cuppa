package com.cuppa.coffee.core.backup

import com.cuppa.coffee.core.model.Backup
import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok
import kotlinx.serialization.json.Json

const val MAX_BACKUP_BYTES = 2 * 1024 * 1024

data class ExportResult(val json: String, val fileName: String, val byteLength: Int)

/**
 * The export document is pretty-printed for a human reading the file; every
 * other setting is inherited from [CuppaJson] so the bytes stay comparable
 * with the web export.
 */
private val ExportJson: Json = Json(CuppaJson) {
    prettyPrint = true
    prettyPrintIndent = "  "
}

/**
 * Exports only committed valid custom recipes and favourites that still
 * resolve. Timestamps and text are already canonical on committed records.
 *
 * Kotlin's `String` ordering is UTF-16 code-unit order, which matches the web
 * comparison.
 */
fun exportBackup(
    library: LibraryRecord,
    curatedIds: List<String>,
    exportedAt: String,
): Result<ExportResult> {
    val known = HashSet<String>(curatedIds)
    library.recipes.forEach { known.add(it.wire.id) }

    val recipes = library.recipes.map { it.wire }.sortedBy { it.id }
    val favoriteIds = library.favoriteIds.filter { known.contains(it) }.distinct().sorted()

    val backup = Backup(
        format = "cuppa-backup",
        schemaVersion = 1,
        exportedAt = exportedAt,
        recipes = recipes,
        favoriteIds = favoriteIds,
    )

    val json = ExportJson.encodeToString(Backup.serializer(), backup) + "\n"
    val byteLength = json.toByteArray(Charsets.UTF_8).size
    if (byteLength > MAX_BACKUP_BYTES) {
        return fail(listOf(issue("", IssueCode.LIMIT_EXCEEDED)))
    }

    return ok(
        ExportResult(
            json = json,
            fileName = "cuppa-backup-${exportedAt.substring(0, 10)}.json",
            byteLength = byteLength,
        ),
    )
}
