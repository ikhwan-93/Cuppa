package com.cuppa.coffee.data.repository

import androidx.room.withTransaction
import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.MAX_CUSTOM_RECIPES
import com.cuppa.coffee.core.model.MAX_FAVORITE_IDS
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok
import com.cuppa.coffee.data.room.CuppaDatabase
import com.cuppa.coffee.data.room.FavoriteEntity
import com.cuppa.coffee.data.room.LibraryDao
import com.cuppa.coffee.data.room.toCustomRecipe
import com.cuppa.coffee.data.room.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface LibraryRepository {

    /** Emits a fully consistent snapshot, and again after any library change. */
    fun observeLibrary(): Flow<LibrarySnapshot>

    /** One transactional read; fails when any row's stored JSON is untrusted. */
    suspend fun readLibrary(): Result<LibrarySnapshot>

    /** Writes a custom record; returns the revision after the write. */
    suspend fun upsertCustom(recipe: CustomRecipe, expectedRevision: Long): Result<Long>

    /** Removes a custom record and its favourite in one transaction. */
    suspend fun deleteCustom(id: String, expectedRevision: Long): Result<Long>

    /** Adds or removes a favourite; an id must name a curated or custom record. */
    suspend fun setFavorite(id: String, favorite: Boolean, expectedRevision: Long): Result<Long>

    /** Commits a merge preview that was computed against [expectedRevision]. */
    suspend fun applyImport(preview: ImportPreview, expectedRevision: Long): Result<Long>

    /** The only destructive path, for a confirmed storage reset. */
    suspend fun resetLibrary(expectedRevision: Long): Result<Long>
}

class RoomLibraryRepository(
    private val database: CuppaDatabase,
    private val curatedIds: suspend () -> List<String>,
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

    override suspend fun upsertCustom(recipe: CustomRecipe, expectedRevision: Long): Result<Long> =
        write(expectedRevision) { state ->
            val existing = state.recipes.firstOrNull { it.wire.id == recipe.wire.id }
            if (existing != null && existing.wire == recipe.wire) return@write WriteOutcome.Unchanged
            if (existing == null && state.recipes.size >= MAX_CUSTOM_RECIPES) {
                return@write WriteOutcome.Refused(listOf(issue("/recipes", IssueCode.LIMIT_EXCEEDED)))
            }
            dao.upsertRecipes(listOf(recipe.toEntity()))
            WriteOutcome.Applied
        }

    override suspend fun deleteCustom(id: String, expectedRevision: Long): Result<Long> =
        write(expectedRevision) { state ->
            if (state.recipes.none { it.wire.id == id }) {
                return@write WriteOutcome.Refused(listOf(issue("/recipes/$id", IssueCode.INVALID_FIELD)))
            }
            dao.deleteRecipe(id)
            dao.deleteFavorite(id)
            WriteOutcome.Applied
        }

    /**
     * The catalog is resolved before the transaction opens, so an asset read
     * never runs inside a database transaction. A catalog that fails to load
     * yields no curated ids, which refuses a curated favourite rather than
     * writing an id nothing can resolve.
     */
    override suspend fun setFavorite(id: String, favorite: Boolean, expectedRevision: Long): Result<Long> {
        val curated = curatedIds()
        return write(expectedRevision) { state ->
            val known = curated.contains(id) || state.recipes.any { it.wire.id == id }
            if (!known) {
                return@write WriteOutcome.Refused(listOf(issue("/favorites/$id", IssueCode.INVALID_FIELD)))
            }
            val already = state.favoriteIds.contains(id)
            if (already == favorite) return@write WriteOutcome.Unchanged
            if (favorite) {
                if (state.favoriteIds.size >= MAX_FAVORITE_IDS) {
                    return@write WriteOutcome.Refused(listOf(issue("/favoriteIds", IssueCode.LIMIT_EXCEEDED)))
                }
                dao.upsertFavorites(listOf(FavoriteEntity(id)))
            } else {
                dao.deleteFavorite(id)
            }
            WriteOutcome.Applied
        }
    }

    override suspend fun applyImport(preview: ImportPreview, expectedRevision: Long): Result<Long> {
        val curated = curatedIds()
        return write(expectedRevision) { state ->
            val merged = preview.merged
            if (merged.revision != expectedRevision) {
                return@write WriteOutcome.Refused(
                    listOf(issue("/library_meta/revision", IssueCode.STORAGE_FAILED)),
                )
            }
            if (merged.recipes.size > MAX_CUSTOM_RECIPES) {
                return@write WriteOutcome.Refused(listOf(issue("/recipes", IssueCode.LIMIT_EXCEEDED)))
            }
            if (merged.favoriteIds.size > MAX_FAVORITE_IDS) {
                return@write WriteOutcome.Refused(listOf(issue("/favoriteIds", IssueCode.LIMIT_EXCEEDED)))
            }
            val known = HashSet<String>(curated)
            merged.recipes.forEach { known.add(it.wire.id) }
            val unresolvable = merged.favoriteIds.firstOrNull { !known.contains(it) }
            if (unresolvable != null) {
                return@write WriteOutcome.Refused(
                    listOf(issue("/favorites/$unresolvable", IssueCode.INVALID_FIELD)),
                )
            }
            if (merged.recipes.toSet() == state.recipes.toSet() &&
                merged.favoriteIds.toSet() == state.favoriteIds.toSet()
            ) {
                return@write WriteOutcome.Unchanged
            }

            val mergedIds = merged.recipes.map { it.wire.id }.toSet()
            state.recipes.forEach { if (!mergedIds.contains(it.wire.id)) dao.deleteRecipe(it.wire.id) }
            dao.upsertRecipes(merged.recipes.map { it.toEntity() })

            val mergedFavorites = merged.favoriteIds.toSet()
            state.favoriteIds.forEach { if (!mergedFavorites.contains(it)) dao.deleteFavorite(it) }
            dao.upsertFavorites(merged.favoriteIds.map { FavoriteEntity(it) })

            WriteOutcome.Applied
        }
    }

    override suspend fun resetLibrary(expectedRevision: Long): Result<Long> = database.withTransaction {
        dao.ensureMeta()
        val current = dao.revision()
        if (current != expectedRevision || current == Long.MAX_VALUE) {
            return@withTransaction fail(listOf(issue("/library_meta/revision", IssueCode.STORAGE_FAILED)))
        }
        if (dao.recipes().none { it.toCustomRecipe() is Result.Fail }) {
            return@withTransaction fail(listOf(issue("/recipes", IssueCode.STORAGE_FAILED)))
        }
        dao.deleteAllRecipes()
        dao.deleteAllFavorites()
        dao.setRevision(current + 1)
        ok(current + 1)
    }

    /**
     * The single write path. Inside one transaction it checks the revision it
     * was given, refuses to write against a library with an untrusted row, runs
     * [change], and advances the revision only when something actually changed.
     */
    private suspend fun write(
        expectedRevision: Long,
        change: suspend (LibrarySnapshot) -> WriteOutcome,
    ): Result<Long> = database.withTransaction<Result<Long>> {
        dao.ensureMeta()
        val current = dao.revision()
        if (current != expectedRevision || current == Long.MAX_VALUE) {
            return@withTransaction fail(listOf(issue("/library_meta/revision", IssueCode.STORAGE_FAILED)))
        }

        val recipes = mutableListOf<CustomRecipe>()
        val unreadable = mutableListOf<String>()
        dao.recipes().forEach { row ->
            when (val mapped = row.toCustomRecipe()) {
                is Result.Ok -> recipes.add(mapped.value)
                is Result.Fail -> unreadable.add(row.id)
            }
        }
        if (unreadable.isNotEmpty()) {
            return@withTransaction fail(unreadable.map { issue("/recipes/$it", IssueCode.STORAGE_FAILED) })
        }

        val state = LibrarySnapshot(current, recipes, dao.favoriteIds(), emptyList())
        when (val outcome = change(state)) {
            is WriteOutcome.Refused -> fail(outcome.issues)
            is WriteOutcome.Unchanged -> ok(current)
            is WriteOutcome.Applied -> {
                dao.setRevision(current + 1)
                ok(current + 1)
            }
        }
    }

    private suspend fun readSnapshot(): LibrarySnapshot {
        val (revision, rows, favoriteIds) = database.withTransaction {
            dao.ensureMeta()
            Triple(dao.revision(), dao.recipes(), dao.favoriteIds())
        }

        val recipes = mutableListOf<CustomRecipe>()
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
