package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "vocalive_prefs")

data class UserSettings(
    val sourceLangCode: String = "fr",
    val targetLangCode: String = "en",
    val autoSpeakEnabled: Boolean = true,
    val continuousListening: Boolean = false,
    val speechRate: Float = 1.0f,
    val darkTheme: Boolean = true
)

class UserPreferencesRepository(context: Context) {
    private val store = context.applicationContext.dataStore

    private object Keys {
        val SOURCE_LANG = stringPreferencesKey("source_lang")
        val TARGET_LANG = stringPreferencesKey("target_lang")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val CONTINUOUS = booleanPreferencesKey("continuous_listening")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
    }

    val settingsFlow: Flow<UserSettings> = store.data.map { prefs ->
        UserSettings(
            sourceLangCode = prefs[Keys.SOURCE_LANG] ?: "fr",
            targetLangCode = prefs[Keys.TARGET_LANG] ?: "en",
            autoSpeakEnabled = prefs[Keys.AUTO_SPEAK] ?: true,
            continuousListening = prefs[Keys.CONTINUOUS] ?: false,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            darkTheme = prefs[Keys.DARK_THEME] ?: true
        )
    }

    suspend fun setLanguages(sourceCode: String, targetCode: String) {
        store.edit { prefs ->
            prefs[Keys.SOURCE_LANG] = sourceCode
            prefs[Keys.TARGET_LANG] = targetCode
        }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        store.edit { prefs -> prefs[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setContinuousListening(enabled: Boolean) {
        store.edit { prefs -> prefs[Keys.CONTINUOUS] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        store.edit { prefs -> prefs[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f) }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        store.edit { prefs -> prefs[Keys.DARK_THEME] = dark }
    }
}
