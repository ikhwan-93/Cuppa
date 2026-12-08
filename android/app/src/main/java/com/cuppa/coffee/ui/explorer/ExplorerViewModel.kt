package com.cuppa.coffee.ui.explorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.data.catalog.CatalogRepository
import com.cuppa.coffee.data.repository.LibraryRepository
import com.cuppa.coffee.data.repository.LibrarySnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Why the last favourite write was refused. The screen maps these to localized
 * copy; no issue code or path ever reaches the UI as text.
 */
enum class ExplorerNotice { SAVE_FAILED, LIBRARY_FULL }

sealed interface ExplorerUiState {
    data object Loading : ExplorerUiState
    data class Ready(val content: ExplorerContent) : ExplorerUiState
    data class Failed(val issues: List<com.cuppa.coffee.core.model.Issue>) : ExplorerUiState
}

/**
 * The Explorer's state. The catalog and the observed library are combined with
 * the filters, so a favourite the database does not have can never appear as a
 * checkmark: nothing here is optimistic.
 */
class ExplorerViewModel(
    private val catalog: CatalogRepository,
    private val library: LibraryRepository,
) : ViewModel() {

    private val filterState = MutableStateFlow(ExplorerFilters())

    /**
     * A refused write pushes one fresh read into the same stream, so a revision
     * that moved under the screen is picked up without waiting for the next row
     * change.
     */
    private val refreshed = MutableStateFlow<LibrarySnapshot?>(null)

    private val noticeState = MutableStateFlow<ExplorerNotice?>(null)

    val filters: StateFlow<ExplorerFilters> = filterState.asStateFlow()

    val notice: StateFlow<ExplorerNotice?> = noticeState.asStateFlow()

    private val libraryFlow: Flow<LibrarySnapshot> =
        merge(library.observeLibrary(), refreshed.filterNotNull())

    val state: StateFlow<ExplorerUiState> = combine(
        flow { emit(catalog.catalog()) },
        libraryFlow,
        filterState,
    ) { catalogResult, snapshot, filters ->
        when (catalogResult) {
            is Result.Fail -> ExplorerUiState.Failed(catalogResult.issues)
            is Result.Ok -> ExplorerUiState.Ready(
                explorerContent(
                    curated = catalogResult.value.recipes,
                    custom = snapshot.recipes,
                    favoriteIds = snapshot.favoriteIds,
                    filters = filters,
                    revision = snapshot.revision,
                    storageUnreadable = snapshot.unreadableIds.isNotEmpty(),
                ),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExplorerUiState.Loading)

    fun setCategory(value: CategoryFilter) = filterState.update { it.copy(category = value) }

    fun setTemperature(value: TemperatureFilter) = filterState.update { it.copy(temperature = value) }

    fun setFavoritesOnly(value: Boolean) = filterState.update { it.copy(favoritesOnly = value) }

    fun clearFilters() {
        filterState.value = ExplorerFilters()
    }

    /**
     * Writes through the revision-checked repository. A refusal is never turned
     * into a checkmark: the control keeps whatever the last snapshot said, and
     * the library is re-read so a moved revision is picked up.
     */
    fun toggleFavorite(id: String) {
        val content = (state.value as? ExplorerUiState.Ready)?.content ?: return
        if (content.storageUnreadable) return

        val favorite = !content.favoriteIds.contains(id)
        viewModelScope.launch {
            val result = library.setFavorite(id, favorite, content.revision)
            if (result is Result.Ok) {
                noticeState.value = null
                return@launch
            }
            noticeState.value = noticeFor((result as Result.Fail).issues.firstOrNull()?.code)
            when (val reread = library.readLibrary()) {
                is Result.Ok -> refreshed.value = reread.value
                // An unreadable library is already reported through the observed
                // snapshot, and `readLibrary` refuses it by design.
                is Result.Fail -> Unit
            }
        }
    }

    private fun noticeFor(code: IssueCode?): ExplorerNotice = when (code) {
        IssueCode.LIMIT_EXCEEDED -> ExplorerNotice.LIBRARY_FULL
        else -> ExplorerNotice.SAVE_FAILED
    }
}
