package com.cuppa.coffee.data.repository

import androidx.room.withTransaction
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok
import com.cuppa.coffee.data.room.CuppaDatabase
import com.cuppa.coffee.data.room.LibraryDao
import com.cuppa.coffee.data.room.toCustomRecipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface LibraryRepository {

    /** Emits a fully consistent snapshot, and again after any library change. */
    fun observeLibrary(): Flow<LibrarySnapshot>

    /** One transactional read; fails when any row's stored JSON is untrusted. */
    suspend fun readLibrary(): Result<LibrarySnapshot>
}

class RoomLibraryRepository(
    private val database: CuppaDatabase,
) : LibraryRepository {

    private val dao: LibraryDao get() = database.libraryDao()

    /**
     * Every emission is one full read inside a transaction, so the revision,
     * the rows and the favourites can never disagree. The two row flows are a
     * complete trigger because every revision bump in this app accompanies a
     * row change.
     */
    override fun observeLibrary(): Flow<LibrarySnapshot> =
        combine(dao.observeRecipes(), dao.observeFavoriteIds()) { _, _ -> Unit }
            .map { readSnapshot() }
            .distinctUntilChanged()

    override suspend fun readLibrary(): Result<LibrarySnapshot> {
        val snapshot = readSnapshot()
        if (snapshot.unreadableIds.isEmpty()) return ok(snapshot)
        return fail(
            snapshot.unreadableIds.map { id -> issue("/recipes/$id", IssueCode.STORAGE_FAILED) },
        )
    }

    private suspend fun readSnapshot(): LibrarySnapshot {
        val (revision, rows, favoriteIds) = database.withTransaction {
            dao.ensureMeta()
            Triple(dao.revision(), dao.recipes(), dao.favoriteIds())
        }

        val recipes = mutableListOf<com.cuppa.coffee.core.model.CustomRecipe>()
        val unreadable = mutableListOf<String>()
        rows.forEach { row ->
            when (val mapped = row.toCustomRecipe()) {
                is Result.Ok -> recipes.add(mapped.value)
                is Result.Fail -> unreadable.add(row.id)
            }
        }

        return LibrarySnapshot(
            revision = revision,
            recipes = recipes,
            favoriteIds = favoriteIds,
            unreadableIds = unreadable,
        )
    }
}
