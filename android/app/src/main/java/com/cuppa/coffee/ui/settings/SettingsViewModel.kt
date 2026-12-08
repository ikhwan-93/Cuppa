package com.cuppa.coffee.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.core.backup.ExportResult
import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.data.backup.BackupTransfer
import com.cuppa.coffee.data.backup.readCapped
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal sealed interface LibraryHealth {
    data object Loading : LibraryHealth
    data object Ready : LibraryHealth
    data class Corrupt(val revision: Long) : LibraryHealth
    data object Unavailable : LibraryHealth
}

internal data class TransferState(
    val busy: Boolean = false,
    val message: String? = null,
    val preview: ImportPreview? = null,
    val export: ExportResult? = null,
    val choosingDestination: Boolean = false,
)

internal class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val transfer = BackupTransfer(container.library, container.catalog)
    private val mutable = MutableStateFlow(TransferState())
    val state = mutable.asStateFlow()

    private val accountMutable = MutableStateFlow<AccountState>(AccountState.SignedOut)
    val account: StateFlow<AccountState> = accountMutable.asStateFlow()

    private val syncMutable = MutableStateFlow<com.cuppa.coffee.data.sync.SyncStatus?>(null)
    val syncLine: StateFlow<com.cuppa.coffee.data.sync.SyncStatus?> = syncMutable.asStateFlow()

    init {
        viewModelScope.launch {
            accountMutable.value = container.account.session()?.let { AccountState.SignedIn(it.email) }
                ?: AccountState.SignedOut
            syncMutable.value = container.sync.syncOnArrival()
        }
    }

    fun signIn(email: String, password: String) = authenticate(isSignUp = false, email) { container.auth.signIn(email, password) }

    fun createAccount(email: String, password: String) = authenticate(isSignUp = true, email) { container.auth.signUp(email, password) }

    /** One round trip, then the silent merge the spec asks for. */
    private fun authenticate(isSignUp: Boolean, email: String, action: suspend () -> com.cuppa.coffee.data.sync.AuthOutcome) {
        if (accountMutable.value is AccountState.Busy) return
        accountMutable.value = AccountState.Busy
        viewModelScope.launch {
            when (val outcome = action()) {
                is com.cuppa.coffee.data.sync.AuthOutcome.SignedIn -> {
                    container.account.replace(outcome.session)
                    accountMutable.value = AccountState.SignedIn(outcome.session.email)
                    syncMutable.value = container.sync.syncOnArrival()
                }

                                com.cuppa.coffee.data.sync.AuthOutcome.InvalidEmail ->
                    accountMutable.value = AccountState.Refused(AccountError.INVALID_EMAIL)

                com.cuppa.coffee.data.sync.AuthOutcome.ShortPassword ->
                    accountMutable.value = AccountState.Refused(AccountError.SHORT_PASSWORD)

                com.cuppa.coffee.data.sync.AuthOutcome.WrongPassword ->
                    accountMutable.value = AccountState.Refused(AccountError.WRONG_PASSWORD)

                is com.cuppa.coffee.data.sync.AuthOutcome.Failed ->
                    accountMutable.value = AccountState.Refused(AccountError.SERVER)

                com.cuppa.coffee.data.sync.AuthOutcome.UnconfirmedEmail ->
                    accountMutable.value =
                        if (isSignUp) AccountState.ConfirmationSent(email) else AccountState.Refused(AccountError.UNCONFIRMED)

                com.cuppa.coffee.data.sync.AuthOutcome.DuplicateSignUp ->
                    accountMutable.value = AccountState.Refused(AccountError.DUPLICATE)

                com.cuppa.coffee.data.sync.AuthOutcome.Offline ->
                    accountMutable.value = AccountState.Refused(AccountError.OFFLINE)

                com.cuppa.coffee.data.sync.AuthOutcome.RateLimited ->
                    accountMutable.value = AccountState.Refused(AccountError.RATE_LIMITED)

                com.cuppa.coffee.data.sync.AuthOutcome.Expired ->
                    accountMutable.value = AccountState.Refused(AccountError.SERVER)
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            container.account.session()?.let { container.auth.signOut(it.accessToken) }
            container.account.clear()
            accountMutable.value = AccountState.SignedOut
            syncMutable.value = null
        }
    }

    fun syncNow() {
        viewModelScope.launch { syncMutable.value = container.sync.syncOnArrival() }
    }

    val health = container.library.observeLibrary().map {
        if (it.unreadableIds.isEmpty()) LibraryHealth.Ready else LibraryHealth.Corrupt(it.revision)
    }.catch { emit(LibraryHealth.Unavailable) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryHealth.Loading)

    private fun runOperation(failure: String, action: suspend () -> TransferState) {
        if (mutable.value.busy) return
        mutable.value = TransferState(busy = true)
        viewModelScope.launch {
            mutable.value = try {
                withContext(Dispatchers.IO) { action() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                TransferState(message = failure)
            }
        }
    }

    fun read(open: () -> InputStream?) = runOperation("Could not read this file. Choose it again.") {
        val bytes = requireNotNull(open()).use { readCapped(it) }
        val result = when (bytes) {
            is Result.Fail -> bytes
            is Result.Ok -> transfer.prepareImport(bytes.value)
        }
        when (result) {
            is Result.Ok -> TransferState(preview = result.value)
            is Result.Fail -> TransferState(message = when (result.issues.firstOrNull()?.code) {
                IssueCode.TOO_LARGE -> "The file is larger than 2 MiB."
                IssueCode.LIMIT_EXCEEDED -> "This import exceeds the library limits."
                IssueCode.STORAGE_FAILED -> "Could not read the file or local library."
                IssueCode.UNSUPPORTED_VERSION -> "This backup version is not supported."
                else -> "This file is not a valid Cuppa backup."
            })
        }
    }

    fun confirmImport() {
        val preview = mutable.value.preview ?: return
        runOperation("Could not save the import. Your library was not changed.") {
            val result = container.library.applyImport(preview, preview.merged.revision)
            TransferState(message = if (result is Result.Ok) "Backup imported." else
                "Could not import into the current library. Choose the file again for a fresh preview.")
        }
    }

    fun prepareExport() = runOperation("Could not prepare a backup.") {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        formatter.timeZone = TimeZone.getTimeZone("UTC")
        when (val result = transfer.export(formatter.format(Date()))) {
            is Result.Ok -> TransferState(export = result.value)
            is Result.Fail -> TransferState(message = "Could not export the library. Check that it is readable and within the backup size limit.")
        }
    }

    fun choosingDestination() { mutable.update { it.copy(choosingDestination = true) } }
    fun dismiss(message: String? = null) { if (!mutable.value.busy) mutable.value = TransferState(message = message) }

    fun write(open: () -> OutputStream?) {
        val document = mutable.value.export ?: return dismiss("Choose Export backup again.")
        runOperation("Could not save the backup. The destination file may be incomplete.") {
            requireNotNull(open()).use { stream -> stream.write(document.json.toByteArray(Charsets.UTF_8)); stream.flush() }
            TransferState(message = "Backup exported.")
        }
    }

    fun reset(expectedRevision: Long) = runOperation("Could not reset the library.") {
        val result = container.library.resetLibrary(expectedRevision)
        TransferState(message = if (result is Result.Ok) "Local library reset." else
            "The library changed or no longer needs recovery. Nothing was reset.")
    }
}

