package com.cuppa.coffee.core.backup

import com.cuppa.coffee.core.model.Backup
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.MAX_CUSTOM_RECIPES
import com.cuppa.coffee.core.model.MAX_FAVORITE_IDS
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok

data class ImportPreview(
    val added: List<CustomRecipe>,
    val replaced: List<CustomRecipe>,
    /** Local ids kept because the incoming record was older or the same. */
    val kept: List<String>,
    val favoritesAdded: List<String>,
    /** Syntactically valid ids that do not resolve after the merge. */
    val favoritesSkipped: List<String>,
    val merged: LibraryRecord,
)

/**
 * Full merge preview. Nothing is written until the user confirms; committing
 * the returned [ImportPreview.merged] record is a single storage update.
 *
 * Timestamps are compared as plain strings, which is correct for canonical
 * `YYYY-MM-DDTHH:MM:SS.sssZ` values.
 */
fun prepareImport(
    current: LibraryRecord,
    incoming: Backup,
    curatedIds: List<String>,
): Result<ImportPreview> {
    val added = mutableListOf<CustomRecipe>()
    val replaced = mutableListOf<CustomRecipe>()
    val kept = mutableListOf<String>()

    val mergedRecipes = current.recipes.toMutableList()
    val indexById = HashMap<String, Int>()
    mergedRecipes.forEachIndexed { index, recipe -> indexById[recipe.wire.id] = index }

    incoming.recipes.forEach { incomingWire ->
        val incomingRecipe = CustomRecipe(incomingWire)
        val localIndex = indexById[incomingWire.id]
        if (localIndex == null) {
            indexById[incomingWire.id] = mergedRecipes.size
            mergedRecipes.add(incomingRecipe)
            added.add(incomingRecipe)
            return@forEach
        }
        val local = mergedRecipes[localIndex]
        if (incomingWire.updatedAt.orEmpty() > local.wire.updatedAt.orEmpty()) {
            mergedRecipes[localIndex] = incomingRecipe
            replaced.add(incomingRecipe)
        } else {
            kept.add(incomingWire.id)
        }
    }

    val known = HashSet<String>(curatedIds)
    mergedRecipes.forEach { known.add(it.wire.id) }

    val mergedFavorites = current.favoriteIds.toMutableList()
    val existingFavorites = HashSet(mergedFavorites)
    val favoritesAdded = mutableListOf<String>()
    val favoritesSkipped = mutableListOf<String>()

    incoming.favoriteIds.forEach { id ->
        if (existingFavorites.contains(id)) return@forEach
        if (known.contains(id)) {
            existingFavorites.add(id)
            mergedFavorites.add(id)
            favoritesAdded.add(id)
        } else {
            favoritesSkipped.add(id)
        }
    }

    if (mergedRecipes.size > MAX_CUSTOM_RECIPES) {
        return fail(listOf(issue("/recipes", IssueCode.LIMIT_EXCEEDED)))
    }
    if (mergedFavorites.size > MAX_FAVORITE_IDS) {
        return fail(listOf(issue("/favoriteIds", IssueCode.LIMIT_EXCEEDED)))
    }

    return ok(
        ImportPreview(
            added = added,
            replaced = replaced,
            kept = kept,
            favoritesAdded = favoritesAdded,
            favoritesSkipped = favoritesSkipped,
            merged = LibraryRecord(
                revision = current.revision,
                recipes = mergedRecipes,
                favoriteIds = mergedFavorites,
            ),
        ),
    )
}
