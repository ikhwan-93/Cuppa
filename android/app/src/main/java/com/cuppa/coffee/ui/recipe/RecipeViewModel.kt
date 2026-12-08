package com.cuppa.coffee.ui.recipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Provenance
import com.cuppa.coffee.core.model.Recipe
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.core.model.toTenths
import com.cuppa.coffee.core.scaling.ScaledRecipe
import com.cuppa.coffee.core.scaling.scaleRecipe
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
import kotlinx.coroutines.launch

/** Why the last favourite write was refused. */
enum class RecipeNotice { SAVE_FAILED, LIBRARY_FULL, DELETE_FAILED }

sealed interface RecipeUiState {
    data object Loading : RecipeUiState

    data class Ready(
        val recipe: Recipe,
        val scaled: ScaledRecipe,
        val dose: DoseState,
        val isFavorite: Boolean,
        val revision: Long,
        val storageUnreadable: Boolean,
        val provenance: Provenance?,
        val isCustom: Boolean,
        /** The dose error only appears after a blur or a start attempt. */
        val doseErrorVisible: Boolean,
    ) : RecipeUiState

    /**
     * An id that names nothing. [storageUnreadable] says the library could not
     * be read at all, so the screen can explain that instead of implying the
     * recipe was deleted.
     */
    data class NotFound(val storageUnreadable: Boolean = false) : RecipeUiState
}

/**
 * The recipe detail's state.
 *
 * `scaleRecipe` refuses a dose outside the calculator bounds, and validation
 * already keeps every record's own dose inside them, so the applied dose — the
 * base dose, a valid draft, or a clamped step — can never make the scaler
 * throw here.
 */
class RecipeViewModel(
    private val id: String,
    private val catalog: CatalogRepository,
    private val library: LibraryRepository,
) : ViewModel() {

    private data class Calculator(val recipe: Recipe, val dose: DoseState, val showError: Boolean = false)
    private val doseState = MutableStateFlow<Calculator?>(null)
    private val refreshed = MutableStateFlow<LibrarySnapshot?>(null)
    private val noticeState = MutableStateFlow<RecipeNotice?>(null)

    val notice: StateFlow<RecipeNotice?> = noticeState.asStateFlow()

    /** A refused write pushes one fresh read into the same stream. */
    private val libraryFlow: Flow<LibrarySnapshot> =
        merge(library.observeLibrary(), refreshed.filterNotNull())

    val state: StateFlow<RecipeUiState> = combine(
        flow { emit(catalog.catalog()) },
        libraryFlow,
        doseState,
    ) { catalogResult, snapshot, calculator ->
        when (catalogResult) {
            is Result.Fail -> RecipeUiState.NotFound(snapshot.unreadableIds.isNotEmpty())
            is Result.Ok -> {
                val curated = catalogResult.value.recipes.firstOrNull { it.id == id }
                val custom = snapshot.recipes.firstOrNull { it.wire.id == id }
                val wire = curated ?: custom?.wire

                if (wire == null) {
                    RecipeUiState.NotFound(snapshot.unreadableIds.isNotEmpty())
                } else {
                    val recipe = wire.toDomain()
                    val retained = calculator?.takeIf { it.recipe == recipe }
                    val effective = retained?.dose ?: initialDoseState(toTenths(recipe.doseGrams))
                    RecipeUiState.Ready(
                        recipe = recipe,
                        scaled = scaleRecipe(recipe, effective.appliedTenths),
                        dose = effective,
                        isFavorite = snapshot.favoriteIds.contains(id),
                        revision = snapshot.revision,
                        storageUnreadable = snapshot.unreadableIds.isNotEmpty(),
                        provenance = wire.provenance,
                        isCustom = curated == null,
                        doseErrorVisible = retained?.showError == true,
                    )
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeUiState.Loading)

    /** A keystroke. Partial input never becomes applied state. */
    fun setDraft(text: String) {
        val ready = state.value as? RecipeUiState.Ready ?: return
        val next = ready.dose.withDraft(text, ready.recipe.category)
        doseState.value = Calculator(ready.recipe, next, ready.doseErrorVisible && next.stale)
    }

    fun step(direction: Int) {
        val ready = state.value as? RecipeUiState.Ready ?: return
        doseState.value = Calculator(ready.recipe, ready.dose.withStep(direction, ready.recipe.category))
    }

    fun resetDose() {
        val ready = state.value as? RecipeUiState.Ready ?: return
        doseState.value = Calculator(ready.recipe, ready.dose.reset(ready.scaled.baseDoseTenths))
    }

    /** The field lost focus, so an invalid draft may now show its error. */
    fun onDoseBlur() {
        val ready = state.value as? RecipeUiState.Ready ?: return
        doseState.value = Calculator(ready.recipe, doseState.value?.takeIf { it.recipe == ready.recipe }?.dose ?: ready.dose, true)
    }

    /** Never optimistic: only the observed snapshot can turn the heart filled. */
    fun toggleFavorite() {
        val ready = state.value as? RecipeUiState.Ready ?: return
        if (ready.storageUnreadable) return

        val favorite = !ready.isFavorite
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

    fun delete(expectedRevision: Long, onDeleted: () -> Unit) {
        val ready = state.value as? RecipeUiState.Ready ?: return
        if (!ready.isCustom || ready.storageUnreadable) return
        viewModelScope.launch {
            val result = try {
                library.deleteCustom(id, expectedRevision)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                noticeState.value = RecipeNotice.DELETE_FAILED
                return@launch
            }
            when (result) {
                is Result.Ok -> onDeleted()
                is Result.Fail -> noticeState.value = RecipeNotice.DELETE_FAILED
            }
        }
    }

    private fun noticeFor(code: IssueCode?): RecipeNotice = when (code) {
        IssueCode.LIMIT_EXCEEDED -> RecipeNotice.LIBRARY_FULL
        else -> RecipeNotice.SAVE_FAILED
    }

    companion object {
        /** One ViewModel per route id; the container owns the dependencies. */
        fun factory(
            id: String,
            catalog: CatalogRepository,
            library: LibraryRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
                RecipeViewModel(id, catalog, library) as T
        }
    }
}
