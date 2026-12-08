package com.cuppa.coffee.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.data.repository.LibraryRepository
import com.cuppa.coffee.data.repository.LibrarySnapshot
import com.cuppa.coffee.ui.explorer.sortLibrary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Why the last favourite write was refused. */
enum class LibraryNotice { SAVE_FAILED, LIBRARY_FULL }

sealed interface LibraryUiState {
    data object Loading : LibraryUiState

    data class Ready(
        val recipes: List<RecipeWire>,
        val favoriteIds: Set<String>,
        val revision: Long,
        val storageUnreadable: Boolean,
    ) : LibraryUiState
}

/**
 * The user's own recipes. Only custom records are listed — the curated catalog
 * lives in the Explorer — and the order is `sortLibrary`'s, so the library list
 * and the Explorer's tail cannot disagree.
 */
class LibraryViewModel(private val library: LibraryRepository) : ViewModel() {

    private val refreshed = MutableStateFlow<LibrarySnapshot?>(null)
    private val noticeState = MutableStateFlow<LibraryNotice?>(null)

    val notice: StateFlow<LibraryNotice?> = noticeState.asStateFlow()

    private val libraryFlow: Flow<LibrarySnapshot> =
        merge(library.observeLibrary(), refreshed.filterNotNull())

    val state: StateFlow<LibraryUiState> = libraryFlow
        .map { snapshot ->
            LibraryUiState.Ready(
                recipes = sortLibrary(curated = emptyList(), custom = snapshot.recipes),
                favoriteIds = snapshot.favoriteIds.toSet(),
                revision = snapshot.revision,
                storageUnreadable = snapshot.unreadableIds.isNotEmpty(),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState.Loading)

    /** Never optimistic: only the observed snapshot can turn the heart filled. */
    fun toggleFavorite(id: String) {
        val ready = state.value as? LibraryUiState.Ready ?: return
        if (ready.storageUnreadable) return

        val favorite = !ready.favoriteIds.contains(id)
        viewModelScope.launch {
            val result = library.setFavorite(id, favorite, ready.revision)
            if (result is Result.Ok) {
                noticeState.value = null
                return@launch
            }
            noticeState.value = noticeFor((result as Result.Fail).issues.firstOrNull()?.code)
            when (val reread = library.readLibrary()) {
                is Result.Ok -> refreshed.value = reread.value
                is Result.Fail -> Unit
            }
        }
    }

    private fun noticeFor(code: IssueCode?): LibraryNotice = when (code) {
        IssueCode.LIMIT_EXCEEDED -> LibraryNotice.LIBRARY_FULL
        else -> LibraryNotice.SAVE_FAILED
    }
}
