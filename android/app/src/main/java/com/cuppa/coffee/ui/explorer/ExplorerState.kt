package com.cuppa.coffee.ui.explorer

import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Temperature

/**
 * The one recipe the featured spread shows. Doc 03: the featured recipe appears
 * in the default unfiltered state only.
 */
const val FEATURED_ID = "hoffmann-ultimate-v60"

enum class CategoryFilter { ALL, ESPRESSO, POUR_OVER }

enum class TemperatureFilter { ALL, HOT, ICED }

/** The three filters doc 03 gives the Explorer. There is no search. */
data class ExplorerFilters(
    val category: CategoryFilter = CategoryFilter.ALL,
    val temperature: TemperatureFilter = TemperatureFilter.ALL,
    val favoritesOnly: Boolean = false,
) {
    val isDefault: Boolean
        get() = category == CategoryFilter.ALL &&
            temperature == TemperatureFilter.ALL &&
            !favoritesOnly
}

/**
 * Curated order first, then custom recipes by `updatedAt` descending, ties by
 * id ascending — exactly `web/src/core/library.ts`.
 */
fun sortLibrary(curated: List<RecipeWire>, custom: List<CustomRecipe>): List<RecipeWire> {
    val sortedCustom = custom
        .map { it.wire }
        .sortedWith(
            compareByDescending<RecipeWire> { it.updatedAt.orEmpty() }.thenBy { it.id },
        )
    return curated + sortedCustom
}

enum class ZeroState { NONE, NO_MATCHES, NO_FAVORITES }

/** Everything the Explorer screen renders, already filtered and ordered. */
data class ExplorerContent(
    val featured: RecipeWire?,
    val results: List<RecipeWire>,
    val zeroState: ZeroState,
    val favoriteIds: Set<String>,
    val revision: Long,
    val storageUnreadable: Boolean,
)

/**
 * Pure: the merged library, the filters and the zero state. The revision and
 * the unreadable flag default so a caller that only cares about the list does
 * not have to invent them.
 */
fun explorerContent(
    curated: List<RecipeWire>,
    custom: List<CustomRecipe>,
    favoriteIds: List<String>,
    filters: ExplorerFilters,
    revision: Long = 0,
    storageUnreadable: Boolean = false,
): ExplorerContent {
    val favorites = favoriteIds.toSet()
    val results = sortLibrary(curated, custom).filter { recipe ->
        filters.category.matches(recipe.category) &&
            filters.temperature.matches(recipe.temperature) &&
            (!filters.favoritesOnly || favorites.contains(recipe.id))
    }

    return ExplorerContent(
        featured = if (filters.isDefault) curated.firstOrNull { it.id == FEATURED_ID } else null,
        results = results,
        zeroState = when {
            results.isNotEmpty() -> ZeroState.NONE
            filters.favoritesOnly && favorites.isEmpty() -> ZeroState.NO_FAVORITES
            else -> ZeroState.NO_MATCHES
        },
        favoriteIds = favorites,
        revision = revision,
        storageUnreadable = storageUnreadable,
    )
}

private fun CategoryFilter.matches(category: Category): Boolean = when (this) {
    CategoryFilter.ALL -> true
    CategoryFilter.ESPRESSO -> category == Category.ESPRESSO
    CategoryFilter.POUR_OVER -> category == Category.POUR_OVER
}

private fun TemperatureFilter.matches(temperature: Temperature): Boolean = when (this) {
    TemperatureFilter.ALL -> true
    TemperatureFilter.HOT -> temperature == Temperature.HOT
    TemperatureFilter.ICED -> temperature == Temperature.ICED
}
