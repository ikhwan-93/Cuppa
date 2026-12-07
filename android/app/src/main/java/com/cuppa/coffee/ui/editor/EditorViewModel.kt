package com.cuppa.coffee.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.validation.isCuratedId
import com.cuppa.coffee.core.validation.isCustomId
import com.cuppa.coffee.data.catalog.CatalogRepository
import com.cuppa.coffee.data.repository.LibraryRepository
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class EditorState(val draft: EditorDraft? = null, val dirty: Boolean = false,
    val busy: Boolean = false, val notice: Int? = null, val issues: List<Issue> = emptyList(), val saved: String? = null)

internal class EditorViewModel(private val library: LibraryRepository, catalog: CatalogRepository,
    private val editId: String?, fromId: String?, private val now: () -> Long = System::currentTimeMillis) : ViewModel() {
    private val mutable = MutableStateFlow(EditorState())
    val state = mutable.asStateFlow()
    private val id = editId ?: "custom-${UUID.randomUUID()}"
    private var original: RecipeWire? = null
    private var initial: EditorDraft? = null

    init {
        viewModelScope.launch {
            try {
                val snapshot = library.readLibrary()
                if (snapshot !is Result.Ok) { notice(R.string.editor_storage); return@launch }
                val source = when {
                    editId != null && isCustomId(editId) -> snapshot.value.recipes.find { it.wire.id == editId }?.wire.also { original = it }
                    editId == null && fromId != null && isCuratedId(fromId) -> {
                        val result = catalog.catalog()
                        if (result !is Result.Ok) { notice(R.string.editor_storage); return@launch }
                        result.value.recipes.find { it.id == fromId }
                    }
                    else -> null
                }
                if ((editId != null || fromId != null) && source == null) notice(R.string.editor_missing)
                else {
                    initial = source?.let(EditorDraft::from) ?: EditorDraft()
                    mutable.value = EditorState(draft = initial)
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { notice(R.string.editor_storage) }
        }
    }

    fun change(draft: EditorDraft) {
        if (!mutable.value.busy) mutable.value = mutable.value.copy(draft = draft, dirty = draft != initial, issues = emptyList(), notice = null)
    }

    private fun notice(message: Int) { mutable.value = mutable.value.copy(notice = message, busy = false) }

    fun save() {
        val current = mutable.value
        val draft = current.draft ?: return
        if (current.busy || current.saved != null) return
        mutable.value = current.copy(busy = true, notice = null)
        viewModelScope.launch {
            try {
                val stamp = editTimestamp(now(), original?.updatedAt)
                val recipe = draft.validate(id, original?.createdAt ?: stamp, stamp)
                if (recipe is Result.Fail) {
                    mutable.value = current.copy(issues = recipe.issues, notice = R.string.editor_invalid)
                    return@launch
                }
                val snapshot = library.readLibrary()
                if (snapshot !is Result.Ok) { notice(R.string.editor_storage); return@launch }
                val existing = snapshot.value.recipes.find { it.wire.id == id }?.wire
                if (existing != original) { notice(R.string.editor_conflict); return@launch }
                when (val result = library.upsertCustom((recipe as Result.Ok).value, snapshot.value.revision)) {
                    is Result.Ok -> mutable.value = current.copy(saved = id, dirty = false)
                    is Result.Fail -> notice(if (result.issues.any { it.path.endsWith("/revision") }) R.string.editor_retry else R.string.editor_storage)
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { notice(R.string.editor_storage) }
        }
    }
}

internal fun editTimestamp(now: Long, previous: String?): String {
    val utc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    return utc.format(Date(maxOf(now, previous?.let { utc.parse(it)!!.time + 1 } ?: now)))
}
