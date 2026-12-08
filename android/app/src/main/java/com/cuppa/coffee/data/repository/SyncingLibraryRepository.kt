package com.cuppa.coffee.data.repository

import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.data.sync.LibrarySync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Writes locally first, then tells the account. The push is fired into the
 * application scope so a save never waits on the network, and a failed push
 * leaves the local write standing for the next sync to send.
 */
class SyncingLibraryRepository(
    private val local: LibraryRepository,
    private val sync: LibrarySync,
    private val scope: CoroutineScope,
) : LibraryRepository {

    override fun observeLibrary(): Flow<LibrarySnapshot> = local.observeLibrary()

    override suspend fun readLibrary(): Result<LibrarySnapshot> = local.readLibrary()

    override suspend fun upsertCustom(recipe: CustomRecipe, expectedRevision: Long): Result<Long> =
        local.upsertCustom(recipe, expectedRevision).also(::pushIfApplied)

    override suspend fun deleteCustom(id: String, expectedRevision: Long): Result<Long> =
        local.deleteCustom(id, expectedRevision).also(::pushIfApplied)

    override suspend fun setFavorite(id: String, favorite: Boolean, expectedRevision: Long): Result<Long> =
        local.setFavorite(id, favorite, expectedRevision).also(::pushIfApplied)

    override suspend fun applyImport(preview: ImportPreview, expectedRevision: Long): Result<Long> =
        local.applyImport(preview, expectedRevision).also(::pushIfApplied)

    override suspend fun resetLibrary(expectedRevision: Long): Result<Long> =
        local.resetLibrary(expectedRevision)

    private fun pushIfApplied(result: Result<Long>) {
        if (result is Result.Ok) scope.launch { sync.pushAfterLocalWrite() }
    }
}
