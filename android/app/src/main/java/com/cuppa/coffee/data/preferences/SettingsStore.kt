package com.cuppa.coffee.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeSetting { SYSTEM, LIGHT, DARK }

/** The four settings doc 02 persists; every one has a default. */
data class Settings(
    val theme: ThemeSetting,
    val sound: Boolean,
    val haptics: Boolean,
    val backgroundCues: Boolean,
)

/**
 * The settings file. An unreadable file falls back to the defaults rather than
 * throwing, and an unrecognised theme token falls back to [ThemeSetting.SYSTEM].
 */
class SettingsStore(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<Settings> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { preferences ->
            Settings(
                theme = themeOf(preferences[KEY_THEME]),
                sound = preferences[KEY_SOUND] ?: true,
                haptics = preferences[KEY_HAPTICS] ?: true,
                backgroundCues = preferences[KEY_BACKGROUND_CUES] ?: false,
            )
        }

    suspend fun setTheme(theme: ThemeSetting) {
        dataStore.edit { it[KEY_THEME] = theme.name.lowercase() }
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

    private fun themeOf(token: String?): ThemeSetting =
        ThemeSetting.entries.firstOrNull { it.name.equals(token, ignoreCase = true) } ?: ThemeSetting.SYSTEM

    companion object {

        const val NAME = "cuppa_settings"

        private val KEY_THEME = stringPreferencesKey("theme")
        private val KEY_SOUND = booleanPreferencesKey("sound")
        private val KEY_HAPTICS = booleanPreferencesKey("haptics")
        private val KEY_BACKGROUND_CUES = booleanPreferencesKey("background_cues")

        fun create(context: Context): SettingsStore = SettingsStore(
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile(NAME) },
        )
    }
}
