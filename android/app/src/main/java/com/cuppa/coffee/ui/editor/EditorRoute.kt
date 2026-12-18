package com.cuppa.coffee.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.ui.components.Segmented
import com.cuppa.coffee.ui.navigation.Routes
import com.cuppa.coffee.ui.theme.*

@Composable
fun EditorRoute(container: AppContainer, editId: String?, fromId: String?, onSaved: (String)->Unit, onBack: ()->Unit) {
    val vm = viewModel<EditorViewModel>(key = "editor:$editId:$fromId") { EditorViewModel(container.library,container.catalog,editId,fromId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val entry = LocalLifecycleOwner.current as? NavBackStackEntry
    SideEffect { entry?.savedStateHandle?.set(Routes.EDITOR_DIRTY, state.dirty) }
    var confirm by remember { mutableStateOf(false) }
    val dismiss: () -> Unit = { if (!state.busy) { if (state.dirty) confirm = true else onBack() } }
    BackHandler(onBack = dismiss)
    LaunchedEffect(state.saved) { state.saved?.let(onSaved) }
    val form: @Composable ()->Unit = {
        Surface(shape = MaterialTheme.shapes.medium) {
            Column(Modifier.imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (editId != null) R.string.edit_recipe else if (fromId != null) R.string.duplicate_recipe else R.string.add_recipe), style = MaterialTheme.typography.headlineMedium)
                state.notice?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                state.issues.firstOrNull()?.let { issue ->
                    val location = issue.path.trim('/').split('/').joinToString(" / ") { part ->
                        part.toIntOrNull()?.let { (it + 1).toString() } ?: label(part)
                    }
                    Text(stringResource(R.string.editor_field_value, location, stringResource(issueMessage(issue.code))), color = MaterialTheme.colorScheme.error)
                }
                val draft = state.draft
                if (draft != null) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorFields(draft, state, vm::change)
                } else if (state.notice == null) CircularProgressIndicator()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = dismiss, enabled = !state.busy) { Text(stringResource(R.string.cancel)) }
                    if (draft != null) Button(onClick = vm::save, enabled = !state.busy) { Text(stringResource(R.string.editor_save)) }
                }
            }
        }
    }
    if (LocalCuppaWidth.current == CuppaWidth.EXPANDED) Dialog(onDismissRequest = dismiss) { form() } else form()
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(stringResource(R.string.editor_discard)) },
        confirmButton = { TextButton(onClick = { confirm = false; onBack() }) { Text(stringResource(R.string.editor_discard_action)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.editor_keep_editing)) } })
}

private fun label(key: String) = when (key) {
    "doseGrams" -> "Coffee dose (g)"
    "atSeconds" -> "Start time (m:ss)"
    "cumulativeWaterGrams" -> "Cumulative water (g)"
    else -> key.replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase().replaceFirstChar { it.uppercase() }
}

private fun issueMessage(code: IssueCode) = when (code) {
    IssueCode.REQUIRED -> R.string.editor_required
    IssueCode.SCHEDULE_INVALID -> R.string.editor_schedule
    IssueCode.OUT_OF_RANGE -> R.string.editor_range
    else -> R.string.editor_format
}

@Composable
private fun EditorFields(d: EditorDraft, state: EditorState, change: (EditorDraft)->Unit) {
    val draftIssues = remember(d) { lazy {
        val stamp = "2000-01-01T00:00:00.000Z"
        (d.validate("custom-00000000-0000-4000-8000-000000000000",stamp,stamp) as? Result.Fail)?.issues.orEmpty()
    } }
    val field: @Composable (String,String,String,(String)->Unit)->Unit = { path, name, value, update ->
        var focused by remember(path) { mutableStateOf(false) }
        var blurred by remember(path) { mutableStateOf(false) }
        val issue = state.issues.firstOrNull { it.path == path } ?: if (blurred) draftIssues.value.firstOrNull { it.path == path } else null
        val keyboard = when {
            path.endsWith("Seconds") -> KeyboardType.Text // accepts both seconds and m:ss
            path.endsWith("Celsius") -> KeyboardType.Number
            path.endsWith("Grams") || path.endsWith("Ml") -> KeyboardType.Decimal
            else -> KeyboardType.Text
        }
        OutlinedTextField(value, update, Modifier.fillMaxWidth().onFocusChanged {
            if (focused && !it.isFocused) blurred = true
            focused = it.isFocused
        }, label = { Text(name) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            isError = issue != null, supportingText = if (issue == null) null else ({ Text(stringResource(issueMessage(issue.code))) }))
    }
    listOf("title","summary","doseGrams").forEach { k -> field("/$k",label(k),d.common[k].orEmpty()) { change(d.copy(common = d.common + (k to it))) } }
    Segmented(listOf("pour-over","espresso"), d.category, { it.replaceFirstChar(Char::uppercase) }, { change(d.copy(category = it)) })
    Segmented(listOf("hot","iced"), d.temperature, { it.replaceFirstChar(Char::uppercase) }, { change(d.copy(temperature = it)) })
    d.methodKeys.forEach { k ->
        val choices = when(k) {
            "brewer" -> listOf("v60","kalita-wave","chemex","other")
            "grind" -> listOf("fine","medium-fine","medium","medium-coarse","coarse")
            else -> emptyList()
        }
        if (choices.isEmpty()) field("/method/$k",label(k),d.method[k].orEmpty()) { change(d.setMethod(k,it)) }
        else Box {
            var open by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { open = true }) { Text(stringResource(R.string.editor_field_value, label(k), d.method[k].orEmpty())) }
            DropdownMenu(open,{ open = false }) { choices.forEach { option -> DropdownMenuItem({ Text(option) },{ change(d.setMethod(k,option)); open = false }) } }
        }
    }
    if (d.isPour) {
        d.stages.forEachIndexed { i, stage -> key(stage.key) {
            fun replace(value: StageDraft) = change(d.copy(stages = d.stages.toMutableList().apply { set(i,value) }))
            Text(stringResource(R.string.editor_stage_heading, i + 1), style = MaterialTheme.typography.titleMedium)
            Segmented(listOf("pour","action"), stage.kind, { it.replaceFirstChar(Char::uppercase) }, { replace(stage.copy(kind = it)) })
            val fields = listOf("atSeconds","label","instruction") + if (stage.kind == "pour") listOf("cumulativeWaterGrams") else emptyList()
            fields.forEach { k -> field("/method/stages/$i/$k", label(k),stage.fields[k].orEmpty()) { replace(stage.copy(fields = stage.fields + (k to it))) } }
            if (stage.kind == "action") Text(stringResource(R.string.editor_actions_no_water))
            listOf(-1,1).forEach { delta -> if (i + delta in d.stages.indices) TextButton(onClick = {
                change(d.copy(stages = d.stages.toMutableList().apply { add(i+delta,removeAt(i)) }))
            }) { Text(stringResource(R.string.editor_move_stage, i + 1, stringResource(if (delta < 0) R.string.editor_move_up else R.string.editor_move_down))) } }
            TextButton(onClick = { change(d.copy(stages = d.stages - stage)) },enabled = d.stages.size > 1) { Text(stringResource(R.string.editor_remove_stage, i + 1)) }
        } }
        Row { listOf("pour","action").forEach { kind -> TextButton(onClick = { change(d.copy(stages = d.stages + StageDraft(kind = kind))) },enabled = d.stages.size < 20) { Text(stringResource(R.string.editor_add_kind, kind)) } } }
    }
    listOf("preparation","assembly").forEach { group ->
        val steps = if (group == "preparation") d.preparation else d.assembly
        fun set(items: List<StepDraft>) = change(if (group == "preparation") d.copy(preparation = items) else d.copy(assembly = items))
        steps.forEachIndexed { i, step -> key(step.key) {
            field("/$group/$i", stringResource(R.string.editor_step_name, label(group), i + 1),step.text) { set(steps.toMutableList().apply { set(i,step.copy(text = it)) }) }
            if (steps.size > 1) TextButton(onClick = { set(steps - step) }) { Text(stringResource(R.string.editor_remove_step, group, i + 1)) }
        } }
        TextButton(onClick = { set(steps + StepDraft()) },enabled = steps.size < 12) { Text(stringResource(R.string.editor_add_step, group)) }
    }
}
