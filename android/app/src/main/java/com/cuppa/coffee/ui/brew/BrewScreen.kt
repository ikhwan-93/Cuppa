package com.cuppa.coffee.ui.brew

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
        Text(recipe?.title ?: "No brew selected", style = MaterialTheme.typography.headlineMedium)
        state.message?.let { Text(it) }
        if (recipe == null) return@Column
        val scaled = remember(recipe, state.dose) { scaleRecipe(recipe, state.dose) }
        val seconds = timer.elapsedMs / 1000
        Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.displayMedium)
        Text("${timer.status.name.lowercase().replaceFirstChar { it.uppercase() }} · ${state.stage}", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (recipe is EspressoRecipe) Text("Stop at target weight: ${(scaled.yieldTenths ?: 0) / 10.0} g")
        val stages = scaled.stages.orEmpty()
        stages.getOrNull(timer.stageIndex)?.let { stage ->
            Text(stage.instruction)
            stage.cumulativeTenths?.let { Text("Target ${it / 10.0} g · this pour ${(stage.incrementTenths ?: 0) / 10.0} g") }
        }
        stages.getOrNull(timer.stageIndex + 1)?.let { Text("Next: ${it.label}") }
        when (timer.status) {
            TimerStatus.IDLE -> CuppaButton("Start", { act("Start") })
            TimerStatus.RUNNING -> CuppaButton("Pause", { act("Pause") })
            TimerStatus.PAUSED -> CuppaButton("Resume", { act("Resume") })
            TimerStatus.FINISHED -> {
                Text(if (recipe is EspressoRecipe) "Time check — stop at target weight" else "Check drawdown")
                AssemblyList(recipe.assembly)
                CuppaButton("Start over", { act("Reset") })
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
                    if (originalExists) CuppaButton("Back to recipe", { act("Reset"); openRecipe(recipe.id) })
                }
            }
        }
        if (state.active) {
            CuppaButton(if (recipe is EspressoRecipe) "Stop shot" else "Finish brew", { act("Finish") })
            CuppaButton("Reset", { confirm = true })
        }
        if (stages.isNotEmpty()) PourSchedule(scaled)
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Reset this brew?") }, text = { Text("Elapsed time will be cleared.") }, confirmButton = { CuppaButton("Reset brew", { confirm = false; act("Reset") }) }, dismissButton = { CuppaButton("Keep brewing", { confirm = false }) })
}
