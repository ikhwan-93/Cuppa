package com.cuppa.coffee.data.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.first
import java.io.IOException

/**
 * The account token file. It is its own DataStore — never `cuppa_settings` and
 * never `cuppa_session` — so clearing settings or a brew snapshot can never drop
 * a session, and no preference export ever contains a token.
 */
class AccountStore(private val dataStore: DataStore<Preferences>) : SessionProvider, SyncStateStore {

    override suspend fun session(): AccountSession? {
        val preferences = try {
            dataStore.data.first()
        } catch (_: IOException) {
            return null
        }
        val userId = preferences[KEY_USER_ID] ?: return null
        val access = preferences[KEY_ACCESS] ?: return null
        val refresh = preferences[KEY_REFRESH] ?: return null
        return AccountSession(
            userId = userId,
            email = preferences[KEY_EMAIL].orEmpty(),
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochSeconds = preferences[KEY_EXPIRES] ?: 0L,
        )
    }

    override suspend fun replace(session: AccountSession) {
        dataStore.edit {
            it[KEY_USER_ID] = session.userId
            it[KEY_EMAIL] = session.email
            it[KEY_ACCESS] = session.accessToken
            it[KEY_REFRESH] = session.refreshToken
            it[KEY_EXPIRES] = session.expiresAtEpochSeconds
        }
    }

    override suspend fun clear() {
        dataStore.edit {
            it.remove(KEY_USER_ID)
            it.remove(KEY_EMAIL)
            it.remove(KEY_ACCESS)
            it.remove(KEY_REFRESH)
            it.remove(KEY_EXPIRES)
        }
    }

    override suspend fun read(): SyncState {
        val preferences = try {
            dataStore.data.first()
        } catch (_: IOException) {
            return SyncState()
        }
        return SyncState(
            syncedIds = preferences[KEY_SYNCED_IDS].orEmpty(),
            remoteRevision = preferences[KEY_REMOTE_REVISION] ?: 0L,
            hasAccountCopy = preferences[KEY_HAS_COPY] ?: false,
        )
    }

    override suspend fun write(state: SyncState) {
        dataStore.edit {
            it[KEY_SYNCED_IDS] = state.syncedIds
            it[KEY_REMOTE_REVISION] = state.remoteRevision
            it[KEY_HAS_COPY] = state.hasAccountCopy
        }
    }

    companion object {

        const val NAME = "cuppa_account"

        private val KEY_USER_ID = stringPreferencesKey("user_id")
        private val KEY_EMAIL = stringPreferencesKey("email")
        private val KEY_ACCESS = stringPreferencesKey("access_token")
        private val KEY_REFRESH = stringPreferencesKey("refresh_token")
        private val KEY_EXPIRES = longPreferencesKey("expires_at")

        private val KEY_SYNCED_IDS = stringSetPreferencesKey("synced_ids")
        private val KEY_REMOTE_REVISION = longPreferencesKey("remote_revision")
        private val KEY_HAS_COPY = androidx.datastore.preferences.core.booleanPreferencesKey("has_account_copy")

        fun create(context: Context): AccountStore = AccountStore(
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile(NAME) },
        )
    }
}
