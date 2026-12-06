package com.cuppa.coffee.data.backup

import com.cuppa.coffee.core.backup.ExportResult
import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.backup.MAX_BACKUP_BYTES
import com.cuppa.coffee.core.backup.exportBackup
import com.cuppa.coffee.core.backup.prepareImport as prepareMerge
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.validation.parseImportBytes
import com.cuppa.coffee.data.catalog.CatalogRepository
import com.cuppa.coffee.data.repository.LibraryRepository
import com.cuppa.coffee.data.repository.toRecord

/** The Storage Access Framework contracts the transfer screens use. */
object BackupContracts {

    /** A backup is JSON, but a file manager may label it as plain text. */
    val openDocument: Array<String> = arrayOf("application/json", "text/plain", "*/*")

    const val createDocumentMime = "application/json"
}

/**
 * Backup file transfer. The byte cap is enforced here as well as in
 * [readCapped], so no caller can hand the validator an oversized document.
 */
class BackupTransfer(
    private val repository: LibraryRepository,
    private val catalog: CatalogRepository,
) {

    suspend fun prepareImport(bytes: ByteArray): Result<ImportPreview> {
        if (bytes.size > MAX_BACKUP_BYTES) {
            return fail(listOf(issue("", IssueCode.TOO_LARGE)))
        }
        val backup = when (val parsed = parseImportBytes(bytes)) {
            is Result.Fail -> return parsed
            is Result.Ok -> parsed.value
        }
        val current = when (val read = repository.readLibrary()) {
            is Result.Fail -> return read
            is Result.Ok -> read.value.toRecord()
        }
        val curatedIds = when (val ids = catalog.curatedIds()) {
            is Result.Fail -> return ids
            is Result.Ok -> ids.value
        }
        return prepareMerge(current, backup, curatedIds)
    }

    suspend fun export(exportedAt: String): Result<ExportResult> {
        val library = when (val read = repository.readLibrary()) {
            is Result.Fail -> return read
            is Result.Ok -> read.value.toRecord()
        }
        val curatedIds = when (val ids = catalog.curatedIds()) {
            is Result.Fail -> return ids
            is Result.Ok -> ids.value
        }
        return exportBackup(library, curatedIds, exportedAt)
    }
}
