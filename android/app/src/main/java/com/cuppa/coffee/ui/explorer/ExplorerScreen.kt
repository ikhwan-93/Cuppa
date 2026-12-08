package com.cuppa.coffee.ui.explorer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.components.CuppaButton
import com.cuppa.coffee.ui.components.CuppaButtonVariant
import com.cuppa.coffee.ui.components.CuppaCard
import com.cuppa.coffee.ui.components.Skeleton
import com.cuppa.coffee.ui.components.StorageNotice
import com.cuppa.coffee.ui.components.StorageNoticeState
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.CuppaWidth

/**
 * The Explorer. One `LazyVerticalGrid` holds everything — the storage notice,
 * the featured spread, the filters, the results header and the cards — so there
 * is no nested vertical scrolling and the whole page moves as one surface.
 *
 * The column count comes from the available width, never from a device name.
 */
@Composable
fun ExplorerScreen(
    state: ExplorerUiState,
    filters: ExplorerFilters,
    onCategory: (CategoryFilter) -> Unit,
    onTemperature: (TemperatureFilter) -> Unit,
    onFavoritesOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onOpenRecipe: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
    notice: ExplorerNotice? = null,
    onSettings: (() -> Unit)? = null,
) {
    when (state) {
        ExplorerUiState.Loading -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(CuppaTheme.spacing.margin),
        ) {
            Skeleton(Modifier.fillMaxWidth())
        }

        is ExplorerUiState.Failed -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(CuppaTheme.spacing.margin),
        ) {
            Text(
                text = stringResource(R.string.explorer_load_failed),
                style = CuppaTheme.type.body,
                color = CuppaTheme.colors.secondaryInk,
            )
        }

        is ExplorerUiState.Ready -> ExplorerGrid(
            content = state.content,
            filters = filters,
            onSettings = onSettings,
            notice = notice,
            onCategory = onCategory,
            onTemperature = onTemperature,
            onFavoritesOnly = onFavoritesOnly,
            onClearFilters = onClearFilters,
            onOpenRecipe = onOpenRecipe,
            onToggleFavorite = onToggleFavorite,
            modifier = modifier,
        )
    }
}

@Composable
private fun ExplorerGrid(
    content: ExplorerContent,
    filters: ExplorerFilters,
    notice: ExplorerNotice?,
    onSettings: (() -> Unit)?,
    onCategory: (CategoryFilter) -> Unit,
    onTemperature: (TemperatureFilter) -> Unit,
    onFavoritesOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onOpenRecipe: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = CuppaTheme.spacing
    val columns = when (CuppaTheme.width) {
        CuppaWidth.COMPACT -> 1
        CuppaWidth.MEDIUM -> 2
        CuppaWidth.EXPANDED -> 3
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("explorer-grid-columns-$columns"),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .testTag("explorer-grid"),
            contentPadding = PaddingValues(
                horizontal = spacing.margin,
                vertical = spacing.margin,
            ),
            horizontalArrangement = Arrangement.spacedBy(spacing.gridGap),
            verticalArrangement = Arrangement.spacedBy(spacing.gridGap),
        ) {
            if (content.storageUnreadable) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    StorageNotice(StorageNoticeState.UNREADABLE, onSettings = onSettings)
                }
            }

            val featured = content.featured
            if (featured != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FeaturedSpread(recipe = featured, onOpen = onOpenRecipe)
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                ExplorerFilterBar(
                    filters = filters,
                    onCategory = onCategory,
                    onTemperature = onTemperature,
                    onFavoritesOnly = onFavoritesOnly,
                    onClearFilters = onClearFilters,
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                ResultsHeader(count = content.results.size, notice = notice)
            }

            if (content.results.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ZeroStateCard(
                        zeroState = content.zeroState,
                        onClearFilters = onClearFilters,
                        onShowAll = { onFavoritesOnly(false) },
                    )
                }
            } else {
                items(content.results, key = { it.id }) { recipe ->
                    RecipeCard(
                        recipe = recipe,
                        isFavorite = content.favoriteIds.contains(recipe.id),
                        favoriteEnabled = !content.storageUnreadable,
                        onOpen = onOpenRecipe,
                        onToggleFavorite = onToggleFavorite,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultsHeader(count: Int, notice: ExplorerNotice?) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    Column(verticalArrangement = Arrangement.spacedBy(CuppaSpace.s8)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = stringResource(R.string.explorer_recipes_heading),
                style = type.section,
                color = colors.ink,
            )
            Text(
                text = pluralStringResource(R.plurals.explorer_result_count, count, count),
                style = type.meta,
                color = colors.mutedInk,
            )
        }

        if (notice != null) {
            Text(
                text = stringResource(
                    when (notice) {
                        ExplorerNotice.LIBRARY_FULL -> R.string.notice_library_full
                        ExplorerNotice.SAVE_FAILED -> R.string.notice_save_failed
                    },
                ),
                style = type.meta,
                color = colors.errorInk,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
    }
}

@Composable
private fun ZeroStateCard(
    zeroState: ZeroState,
    onClearFilters: () -> Unit,
    onShowAll: () -> Unit,
) {
    val noFavorites = zeroState == ZeroState.NO_FAVORITES

    CuppaCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
        ) {
            Text(
                text = stringResource(
                    if (noFavorites) R.string.explorer_no_favorites else R.string.explorer_no_matches,
                ),
                style = CuppaTheme.type.body,
                color = CuppaTheme.colors.secondaryInk,
            )
            CuppaButton(
                text = stringResource(
                    if (noFavorites) R.string.explorer_show_all else R.string.explorer_reset_filters,
                ),
                onClick = if (noFavorites) onShowAll else onClearFilters,
                variant = CuppaButtonVariant.NEUTRAL,
            )
        }
    }
}
