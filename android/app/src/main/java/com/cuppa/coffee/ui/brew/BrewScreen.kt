package com.cuppa.coffee.ui.brew

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.EspressoRecipe
import com.cuppa.coffee.core.scaling.scaleRecipe
import com.cuppa.coffee.core.timer.TimerStatus
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.validation.isCustomId
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import com.cuppa.coffee.ui.components.CuppaButton
import com.cuppa.coffee.ui.recipe.AssemblyList
import com.cuppa.coffee.ui.recipe.PourSchedule
import com.cuppa.coffee.ui.theme.CuppaTheme

@Composable
fun BrewScreen(container: AppContainer, openRecipe: (String) -> Unit) {
    val controller = container.brew
    val state by controller.state.collectAsStateWithLifecycle()
    val timer = state.timer
    val recipe = state.recipe
    var confirm by rememberSaveable { mutableStateOf(false) }
    fun act(name: String) = controller.action(name, timer.sessionId, userGesture = true)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(CuppaTheme.spacing.margin), verticalArrangement = Arrangement.spacedBy(CuppaTheme.spacing.contentGap)) {
        Text(recipe?.title ?: stringResource(R.string.brew_no_selection), style = MaterialTheme.typography.headlineMedium)
        state.message?.let { Text(it) }
        if (recipe == null) return@Column
        val scaled = remember(recipe, state.dose) { scaleRecipe(recipe, state.dose) }
        val seconds = timer.elapsedMs / 1000
        val clock = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
        Text(clock, style = MaterialTheme.typography.displayMedium)
        val status = stringResource(
            when (timer.status) {
                TimerStatus.IDLE -> R.string.brew_status_idle
                TimerStatus.RUNNING -> R.string.brew_status_running
                TimerStatus.PAUSED -> R.string.brew_status_paused
                TimerStatus.FINISHED -> R.string.brew_status_finished
            },
        )
        Text(stringResource(R.string.brew_status_line, status, state.stage), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (recipe is EspressoRecipe) Text(stringResource(R.string.brew_stop_at_weight, (scaled.yieldTenths ?: 0) / 10.0))
        val stages = scaled.stages.orEmpty()
        stages.getOrNull(timer.stageIndex)?.let { stage ->
            Text(stage.instruction)
            stage.cumulativeTenths?.let { Text(stringResource(R.string.brew_target_pour, it / 10.0, (stage.incrementTenths ?: 0) / 10.0)) }
        }
        stages.getOrNull(timer.stageIndex + 1)?.let { Text(stringResource(R.string.brew_next_stage, it.label)) }
        when (timer.status) {
            TimerStatus.IDLE -> CuppaButton(stringResource(R.string.brew_start), { act("Start") })
            TimerStatus.RUNNING -> CuppaButton(stringResource(R.string.brew_pause), { act("Pause") })
            TimerStatus.PAUSED -> CuppaButton(stringResource(R.string.brew_resume), { act("Resume") })
            TimerStatus.FINISHED -> {
                Text(stringResource(if (recipe is EspressoRecipe) R.string.brew_time_check else R.string.brew_check_drawdown))
                AssemblyList(recipe.assembly)
                CuppaButton(stringResource(R.string.brew_start_over), { act("Reset") })
                key(recipe.id) {
                    val availability = remember(container, recipe.id) {
                        if (isCustomId(recipe.id)) container.library.observeLibrary().map { snapshot ->
                            snapshot.recipes.any { it.wire.id == recipe.id }
                        } else flow {
                            val catalog = container.catalog.catalog() as? Result.Ok
                            emit(catalog?.value?.recipes?.any { it.id == recipe.id } == true)
                        }
                    }
                    val originalExists by remember(availability) { availability.catch { emit(false) } }
                        .collectAsStateWithLifecycle(false)
                    if (originalExists) CuppaButton(stringResource(R.string.brew_back_to_recipe), { act("Reset"); openRecipe(recipe.id) })
                }
            }
        }
        if (state.active) {
            CuppaButton(stringResource(if (recipe is EspressoRecipe) R.string.brew_stop_shot else R.string.brew_finish), { act("Finish") })
            CuppaButton(stringResource(R.string.brew_reset), { confirm = true })
        }
        if (stages.isNotEmpty()) PourSchedule(scaled)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.brew_reset_title)) },
        text = { Text(stringResource(R.string.brew_reset_body)) },
        confirmButton = {
            CuppaButton(stringResource(R.string.brew_reset_confirm), { confirm = false; act("Reset") })
        },
        dismissButton = {
            CuppaButton(stringResource(R.string.brew_keep_brewing), { confirm = false })
        },
    )
}
