package com.cuppa.coffee.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.components.CuppaCard
import com.cuppa.coffee.ui.components.Skeleton
import com.cuppa.coffee.ui.components.StorageNotice
import com.cuppa.coffee.ui.components.StorageNoticeState
import com.cuppa.coffee.ui.explorer.RecipeCard
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.CuppaWidth

/**
 * The user's own recipes. The same `RecipeCard` as the Explorer, so the two
 * lists cannot drift, and the same column count from the available width.
 */
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onOpen: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
    notice: LibraryNotice? = null,
    storageNotice: Boolean = true,
    onAdd: () -> Unit = {},
) {
    val spacing = CuppaTheme.spacing

    when (state) {
        LibraryUiState.Loading -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(spacing.margin),
        ) {
            Skeleton(Modifier.fillMaxWidth())
        }

        is LibraryUiState.Ready -> {
            val columns = when (CuppaTheme.width) {
                CuppaWidth.COMPACT -> 1
                CuppaWidth.MEDIUM -> 2
                CuppaWidth.EXPANDED -> 3
            }
            val unreadable = storageNotice && state.storageUnreadable

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = modifier
                    .fillMaxSize()
                    .testTag("library-list"),
                contentPadding = PaddingValues(
                    horizontal = spacing.margin,
                    vertical = spacing.margin,
                ),
                horizontalArrangement = Arrangement.spacedBy(spacing.gridGap),
                verticalArrangement = Arrangement.spacedBy(spacing.gridGap),
            ) {
                if (unreadable) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        StorageNotice(StorageNoticeState.UNREADABLE, onSettings = onSettings)
                    }
                }

                if (notice != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(
                                when (notice) {
                                    LibraryNotice.LIBRARY_FULL -> R.string.notice_library_full
                                    LibraryNotice.SAVE_FAILED -> R.string.notice_save_failed
                                },
                            ),
                            style = CuppaTheme.type.meta,
                            color = CuppaTheme.colors.errorInk,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        )
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    com.cuppa.coffee.ui.components.CuppaButton(stringResource(R.string.add_recipe), onAdd, enabled = !state.storageUnreadable)
                }
                if (state.recipes.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyLibrary()
                    }
                } else {
                    items(state.recipes, key = { it.id }) { recipe ->
                        RecipeCard(
                            recipe = recipe,
                            isFavorite = state.favoriteIds.contains(recipe.id),
                            favoriteEnabled = !state.storageUnreadable,
                            onOpen = onOpen,
                            onToggleFavorite = onToggleFavorite,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibrary() {
    CuppaCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
        ) {
            Text(
                text = stringResource(R.string.library_empty),
                style = CuppaTheme.type.body,
                color = CuppaTheme.colors.secondaryInk,
            )
        }
    }
}

/** The route body: the ViewModel comes from the composition root. */
@Composable
fun LibraryRoute(container: AppContainer, onOpenRecipe: (String) -> Unit, onAdd: () -> Unit, onSettings: () -> Unit) {
    val viewModel: LibraryViewModel = viewModel(factory = container.viewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    LibraryScreen(
        state = state,
        onOpen = onOpenRecipe,
        onAdd = onAdd,
        onSettings = onSettings,
        onToggleFavorite = viewModel::toggleFavorite,
        notice = notice,
    )
}
