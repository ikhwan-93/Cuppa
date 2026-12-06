package com.cuppa.coffee.data.repository

import com.cuppa.coffee.core.backup.LibraryRecord
import com.cuppa.coffee.core.model.CustomRecipe

/**
 * One consistent read of the library: the revision, the custom records and the
 * favourite ids all come from the same transaction.
 *
 * [unreadableIds] names rows whose stored JSON could not be trusted. Such a
 * row is never deleted; the library is read-only until the user confirms a
 * storage reset.
 */
data class LibrarySnapshot(
    val revision: Long,
    val recipes: List<CustomRecipe>,
    val favoriteIds: List<String>,
    val unreadableIds: List<String>,
)

/** The same state in the shape the backup merge works on. */
fun LibrarySnapshot.toRecord(): LibraryRecord =
    LibraryRecord(revision = revision, recipes = recipes, favoriteIds = favoriteIds)
