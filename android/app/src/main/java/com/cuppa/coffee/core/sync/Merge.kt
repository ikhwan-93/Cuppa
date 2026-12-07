package com.cuppa.coffee.core.sync

import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.backup.LibraryRecord
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.MAX_CUSTOM_RECIPES
import com.cuppa.coffee.core.model.MAX_FAVORITE_IDS
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok

/** What one arrival merge did, counted for the summary the tests pin. */
data class ArrivalSummary(
    val recipesAdded: Int = 0,
    val recipesChanged: Int = 0,
    val favoritesAdded: Int = 0,
    val deletionsHonoured: Int = 0,
) {
    val isEmpty: Boolean
        get() = recipesAdded == 0 && recipesChanged == 0 &&
            favoritesAdded == 0 && deletionsHonoured == 0
}

/** The merged library, what arrived, and the ids the device now knows. */
data class ArrivalMerge(
    val preview: ImportPreview,
    val summary: ArrivalSummary,
    val syncedIds: Set<String>,
)

/**
 * The spec's merge, applied silently on sign-in and on each pull.
 *
 * - Same id on both sides: the later `updatedAt` wins; an exact tie keeps the
 *   device copy so a pull never churns the revision.
 * - A record on only one side is added, never removed, on the first merge.
 * - Favorites are the union, limited to ids either side can resolve.
 * - An account-side deletion is honoured only for an id in [lastSyncedIds]:
 *   the device has seen that record on the account, so its absence there is a
 *   deletion. An unseen local record is kept, because the device cannot know a
 *   deletion was meant for it.
 *
 * The merged library keeps the device's revision, so the caller writes it
 * through the revision-checked repository and a stale preview is refused.
 */
fun mergeForArrival(
    local: LibraryRecord,
    remote: LibraryRecord,
    lastSyncedIds: Set<String>,
    curatedIds: List<String> = emptyList(),
): Result<ArrivalMerge> {
    val added = mutableListOf<CustomRecipe>()
    val replaced = mutableListOf<CustomRecipe>()
    val kept = mutableListOf<String>()

    val mergedRecipes = local.recipes.toMutableList()
    val indexById = HashMap<String, Int>()
    mergedRecipes.forEachIndexed { index, recipe -> indexById[recipe.wire.id] = index }

    remote.recipes.forEach { incoming ->
        val localIndex = indexById[incoming.wire.id]
        if (localIndex == null) {
            indexById[incoming.wire.id] = mergedRecipes.size
            mergedRecipes.add(incoming)
            added.add(incoming)
            return@forEach
        }
        val mine = mergedRecipes[localIndex]
        if (incoming.wire.updatedAt.orEmpty() > mine.wire.updatedAt.orEmpty()) {
            mergedRecipes[localIndex] = incoming
            replaced.add(incoming)
        } else {
            kept.add(incoming.wire.id)
        }
    }

    // A record the device has seen on the account, now absent there, was
    // deleted on the account; remove it and its favourite with it.
    val remoteIds = remote.recipes.mapTo(HashSet()) { it.wire.id }
    val deletedIds = mergedRecipes
        .map { it.wire.id }
        .filterTo(HashSet()) { it in lastSyncedIds && it !in remoteIds }
    if (deletedIds.isNotEmpty()) mergedRecipes.removeAll { it.wire.id in deletedIds }

    val known = HashSet<String>(curatedIds)
    mergedRecipes.forEach { known.add(it.wire.id) }

    val mergedFavorites = local.favoriteIds.filterTo(mutableListOf()) { it !in deletedIds }
    val seenFavorites = HashSet(mergedFavorites)
    val favoritesAdded = mutableListOf<String>()
    val favoritesSkipped = mutableListOf<String>()

    remote.favoriteIds.forEach { id ->
        if (id in deletedIds) return@forEach
        if (seenFavorites.contains(id)) return@forEach
        if (known.contains(id)) {
            seenFavorites.add(id)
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
        ArrivalMerge(
            preview = ImportPreview(
                added = added,
                replaced = replaced,
                kept = kept,
                favoritesAdded = favoritesAdded,
                favoritesSkipped = favoritesSkipped,
                merged = LibraryRecord(
                    revision = local.revision,
                    recipes = mergedRecipes,
                    favoriteIds = mergedFavorites,
                ),
            ),
            summary = ArrivalSummary(
                recipesAdded = added.size,
                recipesChanged = replaced.size,
                favoritesAdded = favoritesAdded.size,
                deletionsHonoured = deletedIds.size,
            ),
            syncedIds = mergedRecipes.mapTo(HashSet()) { it.wire.id },
        ),
    )
}
