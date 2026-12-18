package com.cuppa.coffee.ui.recipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.ui.components.CuppaButton
import com.cuppa.coffee.ui.components.CuppaButtonVariant
import com.cuppa.coffee.ui.components.Skeleton
import com.cuppa.coffee.ui.components.StorageNotice
import com.cuppa.coffee.ui.components.StorageNoticeState
import com.cuppa.coffee.ui.navigation.NotFoundScreen
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.CuppaWidth

/**
 * The recipe detail screen, in doc 03's order: title/method/temperature →
 * figures and the ratio calculator → preparation/schedule/assembly →
 * attribution.
 *
 * The sticky compact start area is deliberately not rendered here: it belongs to
 * plan F's brew screen.
 */
@Composable
fun RecipeDetailScreen(
    state: RecipeUiState,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDraft: (String) -> Unit,
    onStep: (Int) -> Unit,
    onResetDose: () -> Unit,
    onDoseBlur: () -> Unit,
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
    notice: RecipeNotice? = null,
    onEdit: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onDelete: (Long) -> Unit = {},
    onBrew: (() -> Unit)? = null,
    openSource: (String) -> SourceOpenResult = rememberSourceOpener(),
) {
    val spacing = CuppaTheme.spacing

    when (state) {
        RecipeUiState.Loading -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(spacing.margin),
        ) {
            Skeleton(Modifier.fillMaxWidth())
        }

        is RecipeUiState.NotFound -> Column(
            modifier = modifier
                .fillMaxSize()
                .padding(spacing.margin),
            verticalArrangement = Arrangement.spacedBy(spacing.contentGap),
        ) {
            if (state.storageUnreadable) StorageNotice(StorageNoticeState.UNREADABLE, onSettings = onSettings)
            NotFoundScreen(onBack = onBack)
        }

        is RecipeUiState.Ready -> {
            var sourceMessage by remember { mutableStateOf<SourceMessage?>(null) }
            val wide = CuppaTheme.width == CuppaWidth.EXPANDED

            Column(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .testTag("recipe-detail")
                    .padding(spacing.margin),
                verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
            ) {
                if (state.storageUnreadable) StorageNotice(StorageNoticeState.UNREADABLE, onSettings = onSettings)

                RecipeHeader(
                    recipe = state.recipe,
                    isFavorite = state.isFavorite,
                    favoriteEnabled = !state.storageUnreadable,
                    onToggleFavorite = onToggleFavorite,
                )

                onBrew?.let { start -> CuppaButton(stringResource(R.string.recipe_start_brew), { if (state.dose.draftResult is DoseDraft.Valid && !state.scaled.tooSmall) start() else onDoseBlur() }) }
                if (state.isCustom) {
                    var revision by androidx.compose.runtime.saveable.rememberSaveable(state.recipe.id) { mutableStateOf<Long?>(null) }
                    CuppaButton(stringResource(R.string.edit_recipe), onEdit, enabled = !state.storageUnreadable)
                    CuppaButton(stringResource(R.string.recipe_delete_recipe), { revision = state.revision }, variant = CuppaButtonVariant.DESTRUCTIVE, enabled = !state.storageUnreadable)
                    revision?.let { expected ->
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { revision = null },
                            title = { Text(stringResource(R.string.recipe_delete_title, state.recipe.title)) },
                            text = { Text(stringResource(R.string.recipe_delete_body)) },
                            confirmButton = { CuppaButton(stringResource(R.string.recipe_delete_action), { revision = null; onDelete(expected) }, variant = CuppaButtonVariant.DESTRUCTIVE) },
                            dismissButton = { CuppaButton(stringResource(R.string.cancel), { revision = null }, variant = CuppaButtonVariant.NEUTRAL) },
                        )
                    }
                } else {
                    CuppaButton(stringResource(R.string.duplicate_recipe), onDuplicate, enabled = !state.storageUnreadable)
                }

                if (notice != null) {
                    Text(
                        text = stringResource(
                            when (notice) {
                                RecipeNotice.LIBRARY_FULL -> R.string.notice_library_full
                                RecipeNotice.SAVE_FAILED -> R.string.notice_save_failed
                                RecipeNotice.DELETE_FAILED -> R.string.notice_delete_failed
                            },
                        ),
                        style = CuppaTheme.type.meta,
                        color = CuppaTheme.colors.errorInk,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }

                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s24),
                    ) {
                        Box(Modifier.weight(7f)) {
                            FiguresColumn(state, onDraft, onStep, onResetDose, onDoseBlur)
                        }
                        Box(Modifier.weight(5f)) { MethodColumn(state, openSource) { sourceMessage = it } }
                    }
                } else {
                    FiguresColumn(state, onDraft, onStep, onResetDose, onDoseBlur)
                    MethodColumn(state, openSource) { sourceMessage = it }
                }

                SourceMessageBanner(sourceMessage)

                CuppaButton(
                    text = stringResource(R.string.recipe_back_to_explore),
                    onClick = onBack,
                    variant = CuppaButtonVariant.NEUTRAL,
                )
            }
        }
    }
}

@Composable
private fun FiguresColumn(
    state: RecipeUiState.Ready,
    onDraft: (String) -> Unit,
    onStep: (Int) -> Unit,
    onResetDose: () -> Unit,
    onDoseBlur: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CuppaTheme.spacing.contentGap)) {
        AtAGlance(recipe = state.recipe, scaled = state.scaled)

        if (state.scaled.tooSmall) {
            Text(
                text = stringResource(R.string.recipe_too_small),
                style = CuppaTheme.type.body,
                color = CuppaTheme.colors.errorInk,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }

        ScaleCalculator(
            category = state.recipe.category,
            dose = state.dose,
            baseTenths = state.scaled.baseDoseTenths,
            errorVisible = state.doseErrorVisible,
            onDraft = onDraft,
            onStep = onStep,
            onReset = onResetDose,
            onBlur = onDoseBlur,
        )
    }
}

@Composable
private fun MethodColumn(
    state: RecipeUiState.Ready,
    openSource: (String) -> SourceOpenResult,
    onSourceMessage: (SourceMessage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CuppaTheme.spacing.contentGap)) {
        PreparationList(state.recipe.preparation)

        if (state.recipe.category == Category.POUR_OVER) {
            PourSchedule(state.scaled)
        } else {
            ShotSpec(state.scaled)
        }

        AssemblyList(state.recipe.assembly)

        val provenance = state.provenance
        if (provenance != null && !state.isCustom) {
            ProvenanceDisclosure(
                sources = provenance.sources,
                onOpen = { url ->
                    when (openSource(url)) {
                        SourceOpenResult.OPENED -> Unit
                        SourceOpenResult.NO_APP -> onSourceMessage(SourceMessage.NO_APP)
                        SourceOpenResult.INVALID -> onSourceMessage(SourceMessage.INVALID)
                    }
                },
                onInvalid = { onSourceMessage(SourceMessage.INVALID) },
                kind = provenance.kind,
                note = provenance.note,
            )
        }
    }
}

/** The route body: one ViewModel per id, built by the composition root. */
@Composable
fun RecipeRoute(container: AppContainer, id: String, onBack: () -> Unit, onEdit: () -> Unit, onDuplicate: () -> Unit, onSettings: () -> Unit, openBrew: () -> Unit = {}) {
    val viewModel: RecipeViewModel = viewModel(
        key = id,
        factory = RecipeViewModel.factory(id, container.catalog, container.library),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    var conflict by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    fun prepare() {
        val ready = state as? RecipeUiState.Ready ?: return
        container.brew.prepare(ready.recipe, ready.dose.appliedTenths)
        openBrew()
    }
    if (conflict) androidx.compose.material3.AlertDialog(
        onDismissRequest = { conflict = false },
        title = { Text(stringResource(R.string.recipe_brew_conflict)) },
        confirmButton = {
            CuppaButton(stringResource(R.string.return_to_brew), { conflict = false; openBrew() })
        },
        dismissButton = {
            CuppaButton(stringResource(R.string.recipe_brew_conflict_discard), {
                conflict = false
                container.brew.action("Reset", container.brew.state.value.timer.sessionId)
                prepare()
            })
        },
    )

    RecipeDetailScreen(
        state = state,
        onBack = onBack,
        onToggleFavorite = viewModel::toggleFavorite,
        onEdit = onEdit,
        onDuplicate = onDuplicate,
        onSettings = onSettings,
        onBrew = { if (container.brew.state.value.active) conflict = true else prepare() },
        onDelete = { revision -> viewModel.delete(revision, onBack) },
        onDraft = viewModel::setDraft,
        onStep = viewModel::step,
        onResetDose = viewModel::resetDose,
        onDoseBlur = viewModel::onDoseBlur,
        notice = notice,
    )
}
