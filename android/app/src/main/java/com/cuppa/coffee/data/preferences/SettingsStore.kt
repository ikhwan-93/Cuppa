package com.cuppa.coffee.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** The three settings doc 02 persists; every one has a default. */
data class Settings(
    val sound: Boolean,
    val haptics: Boolean,
    val backgroundCues: Boolean,
)

/**
 * The settings file. An unreadable file falls back to the defaults rather than
 * throwing. The app has one appearance, so there is no theme setting: a stored
 * `theme` token from an older build is never read and is simply ignored.
 */
class SettingsStore(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<Settings> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { preferences ->
            Settings(
                sound = preferences[KEY_SOUND] ?: true,
                haptics = preferences[KEY_HAPTICS] ?: true,
                backgroundCues = preferences[KEY_BACKGROUND_CUES] ?: false,
            )
        }

    suspend fun setSound(enabled: Boolean) {
        dataStore.edit { it[KEY_SOUND] = enabled }
    }

    suspend fun setHaptics(enabled: Boolean) {
        dataStore.edit { it[KEY_HAPTICS] = enabled }
    }

    suspend fun setBackgroundCues(enabled: Boolean) {
        dataStore.edit { it[KEY_BACKGROUND_CUES] = enabled }
    }

    companion object {

        const val NAME = "cuppa_settings"

        private val KEY_SOUND = booleanPreferencesKey("sound")
        private val KEY_HAPTICS = booleanPreferencesKey("haptics")
        private val KEY_BACKGROUND_CUES = booleanPreferencesKey("background_cues")

        fun create(context: Context): SettingsStore = SettingsStore(
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile(NAME) },
        )
    }
}
