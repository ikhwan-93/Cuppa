package com.cuppa.coffee.ui.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.data.backup.BackupContracts
import com.cuppa.coffee.data.preferences.ThemeSetting
import com.cuppa.coffee.ui.components.Segmented
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
fun SettingsRoute(container: AppContainer) {
    val vm = viewModel<SettingsViewModel> { SettingsViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val health by vm.health.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val sync by vm.syncLine.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    val resolver = LocalContext.current.applicationContext.contentResolver
    val scope = rememberCoroutineScope()
    var preferenceError by remember { mutableStateOf(false) }
    fun save(change: suspend () -> Unit) {
        scope.launch {
            preferenceError = try { change(); false } catch (_: IOException) { true }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.read { resolver.openInputStream(uri) }
    }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        save { container.settings.setBackgroundCues(granted) }
    }
    val context = LocalContext.current
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupContracts.createDocumentMime)) { uri ->
        if (uri == null) vm.dismiss() else vm.write { resolver.openOutputStream(uri, "wt") }
    }
    LaunchedEffect(state.export, state.choosingDestination) {
        val document = state.export ?: return@LaunchedEffect
        if (!state.choosingDestination) {
            vm.choosingDestination()
            try { create.launch(document.fileName) } catch (_: ActivityNotFoundException) {
                vm.dismiss("No document picker is available.")
            }
        }
    }
    var resetRevision by rememberSaveable { mutableStateOf<Long?>(null) }
    val corrupt = health as? LibraryHealth.Corrupt
    val enabled = health == LibraryHealth.Ready && !state.busy && state.export == null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        settings?.let { current ->
            Heading("Appearance")
            Text("Theme")
            Segmented(ThemeSetting.entries, current.theme, { it.name.lowercase().replaceFirstChar(Char::uppercase) },
                { save { container.settings.setTheme(it) } })
            Heading("Brew cues")
            PreferenceSwitch("Sound", current.sound) { save { container.settings.setSound(it) } }
            PreferenceSwitch("Haptics", current.haptics) { save { container.settings.setHaptics(it) } }
            Text("Background cues use an ongoing notification with timer controls. Device sleep or stopping the app can delay or prevent cues.")
            PreferenceSwitch("Background brew cues", current.backgroundCues) { enabled ->
                if (enabled && android.os.Build.VERSION.SDK_INT >= 33) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                else save { container.settings.setBackgroundCues(enabled) }
            }
            if (permissionDenied || (current.backgroundCues && !com.cuppa.coffee.service.BrewTimerService.permitted(context))) Text("Background cues are off. Elapsed time will recover when you return.")
        }
        if (preferenceError) Text("Could not save the preference. Try again.")
        HorizontalDivider()
        AccountSection(
            account = account,
            sync = sync,
            onSignIn = vm::signIn,
            onCreate = vm::createAccount,
            onSyncNow = vm::syncNow,
            onSignOut = vm::signOut,
        )
        HorizontalDivider()
        Heading("Manual backup")
        Text("Backups include your custom recipe text and favorites. Nothing is uploaded by Cuppa. Clearing app data or uninstalling removes the local library; keep a manual backup to restore it.")
        OutlinedButton(enabled = enabled, onClick = vm::prepareExport) { Text("Export backup") }
        OutlinedButton(enabled = enabled, onClick = {
            try { open.launch(BackupContracts.openDocument) } catch (_: ActivityNotFoundException) {
                vm.dismiss("No document picker is available.")
            }
        }) { Text("Import backup") }
        if (state.busy) LinearProgressIndicator()
        state.message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        if (corrupt != null || health == LibraryHealth.Unavailable) {
            Heading("Library recovery")
            Text("Couldn't load your saved data. Bundled recipes are still available. Your saved records have been left untouched.")
            if (corrupt != null) OutlinedButton(enabled = !state.busy, onClick = { resetRevision = corrupt.revision }) { Text("Reset local library") }
        }
    }
    state.preview?.let { p ->
        Confirmation("Import preview", "Recipes to add: ${p.added.size}\nRecipes to replace: ${p.replaced.size}\nExisting recipes kept: ${p.kept.size}\nFavorites to add: ${p.favoritesAdded.size}\nUnknown favorites skipped: ${p.favoritesSkipped.size}",
            "Confirm import", vm::confirmImport, { vm.dismiss() })
    }
    resetRevision?.takeIf { it == corrupt?.revision }?.let { expectedRevision ->
        Confirmation("Reset local library?", "This permanently deletes all custom recipes and favorites, including unreadable records. Bundled recipes and preferences are kept.",
            "Reset library", { resetRevision = null; vm.reset(expectedRevision) }, { resetRevision = null })
    }
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)

/**
 * Sign in, the one sync line, and sign out. Nothing is written until the
 * account answers; the merge itself is silent, as the spec requires.
 *
 * The section renders from state and reports through callbacks, so an
 * instrumented test can show every state without a network or a real session.
 */
@Composable
internal fun AccountSection(
    account: AccountState,
    sync: com.cuppa.coffee.data.sync.SyncStatus?,
    onSignIn: (String, String) -> Unit,
    onCreate: (String, String) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    configured: Boolean = com.cuppa.coffee.BuildConfig.SUPABASE_URL.isNotBlank() &&
        com.cuppa.coffee.BuildConfig.SUPABASE_ANON_KEY.isNotBlank(),
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    Heading(stringResource(com.cuppa.coffee.R.string.account_heading))
    Text(stringResource(com.cuppa.coffee.R.string.account_body))

    if (!configured) {
        Text(stringResource(com.cuppa.coffee.R.string.account_unavailable))
        return
    }

    when (account) {
        is AccountState.SignedIn -> {
            Text(
                text = stringResource(
                    com.cuppa.coffee.R.string.account_signed_in,
                    account.email,
                ),
            )
            OutlinedButton(onClick = onSyncNow) {
                Text(stringResource(com.cuppa.coffee.R.string.account_sync_now))
            }
            OutlinedButton(onClick = onSignOut) {
                Text(stringResource(com.cuppa.coffee.R.string.account_sign_out))
            }
        }

        else -> {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                singleLine = true,
                label = { Text(stringResource(com.cuppa.coffee.R.string.account_email)) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                ),
                modifier = Modifier.fillMaxWidth().testTag("account-email"),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                singleLine = true,
                label = { Text(stringResource(com.cuppa.coffee.R.string.account_password)) },
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                ),
                modifier = Modifier.fillMaxWidth().testTag("account-password"),
            )
            val enabled = account !is AccountState.Busy
            OutlinedButton(onClick = { onSignIn(email, password) }, enabled = enabled) {
                Text(stringResource(com.cuppa.coffee.R.string.account_sign_in))
            }
            OutlinedButton(onClick = { onCreate(email, password) }, enabled = enabled) {
                Text(stringResource(com.cuppa.coffee.R.string.account_create))
            }
        }
    }

    val accountLine = when (val current = account) {
        is AccountState.Refused -> when (current.error) {
            AccountError.INVALID_EMAIL -> com.cuppa.coffee.R.string.account_err_invalid_email
            AccountError.SHORT_PASSWORD -> com.cuppa.coffee.R.string.account_err_short_password
            AccountError.WRONG_PASSWORD -> com.cuppa.coffee.R.string.account_err_wrong_password
            AccountError.UNCONFIRMED -> com.cuppa.coffee.R.string.account_err_unconfirmed
            AccountError.DUPLICATE -> com.cuppa.coffee.R.string.account_err_duplicate
            AccountError.OFFLINE -> com.cuppa.coffee.R.string.account_err_offline
            AccountError.RATE_LIMITED -> com.cuppa.coffee.R.string.account_err_rate_limited
            AccountError.SERVER -> com.cuppa.coffee.R.string.account_err_server
        }

        is AccountState.ConfirmationSent -> null
        else -> null
    }
    if (accountLine != null) {
        Text(
            text = stringResource(accountLine),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("account-status").semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    (account as? AccountState.ConfirmationSent)?.let { sent ->
        Text(
            text = stringResource(com.cuppa.coffee.R.string.account_confirmation_sent, sent.email),
            modifier = Modifier.testTag("account-status").semantics { liveRegion = LiveRegionMode.Polite },
        )
    }

    val syncLine = when (sync) {
        com.cuppa.coffee.data.sync.SyncStatus.SYNCED -> com.cuppa.coffee.R.string.sync_synced
        com.cuppa.coffee.data.sync.SyncStatus.OFFLINE -> com.cuppa.coffee.R.string.sync_offline
        com.cuppa.coffee.data.sync.SyncStatus.NOT_ON_ACCOUNT -> com.cuppa.coffee.R.string.sync_not_on_account
        com.cuppa.coffee.data.sync.SyncStatus.SIGNED_OUT -> com.cuppa.coffee.R.string.sync_signed_out
        com.cuppa.coffee.data.sync.SyncStatus.UNAVAILABLE -> null
        null -> null
    }
    if (syncLine != null) {
        Text(
            text = stringResource(syncLine),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("sync-status"),
        )
    }
}

@Composable
private fun PreferenceSwitch(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun Confirmation(title: String, description: String, action: String, confirm: () -> Unit, cancel: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text(title) }, text = { Text(description, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = confirm) { Text(action) } },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } })
}

