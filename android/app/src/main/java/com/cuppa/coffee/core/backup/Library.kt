package com.cuppa.coffee.core.backup

import com.cuppa.coffee.core.model.CustomRecipe

/**
 * The committed custom library: the records the user wrote, the ids they
 * marked as favourites, and the revision the storage layer bumps on write.
 */
data class LibraryRecord(
    val revision: Long,
    val recipes: List<CustomRecipe>,
    val favoriteIds: List<String>,
)

fun emptyLibrary(): LibraryRecord = LibraryRecord(0, emptyList(), emptyList())
