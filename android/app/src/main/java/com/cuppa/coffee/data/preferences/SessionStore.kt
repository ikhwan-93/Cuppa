package com.cuppa.coffee.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok
import com.cuppa.coffee.core.timer.SNAPSHOT_VERSION
import com.cuppa.coffee.core.timer.SessionSnapshot
import kotlinx.coroutines.flow.first
import java.io.IOException

/**
 * The brew snapshot file. Only the application `BrewController` writes it.
 *
 * A stored value that is not a snapshot this app wrote — malformed JSON, a
 * foreign version, or a value outside the restore guards — is refused rather
 * than restored, and the caller clears it.
 */
class SessionStore(private val dataStore: DataStore<Preferences>) {

    suspend fun read(): Result<SessionSnapshot?> {
        val text = try {
            dataStore.data.first()[KEY_SNAPSHOT]
        } catch (unreadable: IOException) {
            return fail(listOf(issue("/snapshot", IssueCode.STORAGE_FAILED)))
        } ?: return ok(null)

        val snapshot = try {
            CuppaJson.decodeFromString(SessionSnapshot.serializer(), text)
        } catch (invalid: IllegalArgumentException) {
            return fail(listOf(issue("/snapshot", IssueCode.STORAGE_FAILED)))
        }

        val wellFormed = snapshot.version == SNAPSHOT_VERSION &&
            snapshot.sessionId.isNotEmpty() &&
            snapshot.elapsedMsAtSave >= 0 &&
            snapshot.lastLogicalCueIndex >= 0
        if (!wellFormed) {
            return fail(listOf(issue("/snapshot", IssueCode.STORAGE_FAILED)))
        }
        return ok(snapshot)
    }

    suspend fun write(snapshot: SessionSnapshot) {
        dataStore.edit {
            it[KEY_SNAPSHOT] = CuppaJson.encodeToString(SessionSnapshot.serializer(), snapshot)
        }
    }

    suspend fun clear() {
        dataStore.edit { it.remove(KEY_SNAPSHOT) }
    }

    companion object {

        const val NAME = "cuppa_session"

        private val KEY_SNAPSHOT = stringPreferencesKey("snapshot_json")

        fun create(context: Context): SessionStore = SessionStore(
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile(NAME) },
        )
    }
}
