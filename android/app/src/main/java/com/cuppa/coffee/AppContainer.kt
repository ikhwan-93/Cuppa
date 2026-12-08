package com.cuppa.coffee

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.data.catalog.CatalogRepository
import com.cuppa.coffee.data.preferences.SessionStore
import com.cuppa.coffee.data.preferences.SettingsStore
import com.cuppa.coffee.data.repository.LibraryRepository
import com.cuppa.coffee.data.repository.RoomLibraryRepository
import com.cuppa.coffee.data.repository.SyncingLibraryRepository
import com.cuppa.coffee.data.room.CuppaDatabase
import com.cuppa.coffee.data.sync.AccountStore
import com.cuppa.coffee.data.sync.LibrarySync
import com.cuppa.coffee.data.sync.SupabaseAuth
import com.cuppa.coffee.data.sync.SupabaseTransport
import com.cuppa.coffee.ui.explorer.ExplorerViewModel
import com.cuppa.coffee.ui.library.LibraryViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The hand-written composition root. Doc 04 forbids a DI framework, so every
 * dependency is built here once and shared for the process lifetime.
 *
 * The database and the two DataStore-backed stores are parameters so an
 * instrumented test can supply an in-memory database and reuse the process's
 * existing stores â€” DataStore refuses two live instances on one file.
 */
class AppContainer(
    context: Context,
    database: CuppaDatabase = CuppaDatabase.build(context),
    settings: SettingsStore = SettingsStore.create(context),
    session: SessionStore = SessionStore.create(context),
    account: AccountStore = (context.applicationContext as? CuppaApplication)?.account
        ?: AccountStore.create(context),
) {

    val catalog: CatalogRepository = CatalogRepository.create(context)

    val settings: SettingsStore = settings

    val session: SessionStore = session

    /** The token file, kept apart from settings and the brew snapshot. */
    val account: AccountStore = account

    val brew by lazy { com.cuppa.coffee.service.BrewController(context.applicationContext, session, settings) }

    /**
     * The curated ids are resolved lazily, so building the container never
     * blocks on the catalog load. A catalog that fails to load yields no
     * curated ids, which refuses a curated favourite rather than writing an id
     * nothing can resolve.
     */
    private val roomLibrary: LibraryRepository = RoomLibraryRepository(database) {
        when (val ids = catalog.curatedIds()) {
            is Result.Ok -> ids.value
            is Result.Fail -> emptyList()
        }
    }

    /** Doc 04: the timer controller's scope, alive for the whole process. */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val transport = SupabaseTransport()

    val auth: SupabaseAuth = SupabaseAuth(
        transport = transport,
        baseUrl = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY,
    )

    val sync: LibrarySync = LibrarySync(
        transport = transport,
        baseUrl = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY,
        sessions = account,
        library = roomLibrary,
        curatedIds = {
            when (val ids = catalog.curatedIds()) {
                is Result.Ok -> ids.value
                is Result.Fail -> emptyList()
            }
        },
        state = account,
    )

    /** Every successful local write is followed by a non-blocking push. */
    val library: LibraryRepository = SyncingLibraryRepository(roomLibrary, sync, applicationScope)

    init {
        applicationScope.launch { sync.syncOnArrival() }
    }

    private val viewModels = mutableMapOf<Class<*>, () -> ViewModel>()

    init {
        register(ExplorerViewModel::class.java) { ExplorerViewModel(catalog, library) }
        register(LibraryViewModel::class.java) { LibraryViewModel(library) }
    }

    /** Each screen registers its own ViewModel; the factory stays closed. */
    fun <T : ViewModel> register(modelClass: Class<T>, create: () -> T) {
        viewModels[modelClass] = create
    }

    val viewModelFactory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
            val create = viewModels[modelClass]
                ?: error("no ViewModel registered for ${modelClass.name}")
            return create() as T
        }
    }
}

