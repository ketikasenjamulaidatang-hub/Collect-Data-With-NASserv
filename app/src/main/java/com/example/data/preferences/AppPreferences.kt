package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CasaOsConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemePreference(val label: String) {
    SYSTEM("Otomatis"),
    LIGHT("Terang"),
    DARK("Gelap");

    companion object {
        fun fromRaw(raw: String?): ThemePreference =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

private val Context.ftthDataStore: DataStore<Preferences> by preferencesDataStore(name = "ftth_prefs")

object AppPreferences {
    private val THEME_KEY = stringPreferencesKey("theme_preference")
    private val PHOTO_INDEX_KEY = intPreferencesKey("photo_index_counter")
    private val SESSION_USER_KEY = stringPreferencesKey("session_username")
    private val CASA_URL_KEY = stringPreferencesKey("casa_server_url")
    private val CASA_USER_KEY = stringPreferencesKey("casa_username")
    private val CASA_PASS_KEY = stringPreferencesKey("casa_password")
    private val CASA_ROOT_KEY = stringPreferencesKey("casa_root_path")

    fun observeThemePreference(context: Context): Flow<ThemePreference> =
        context.applicationContext.ftthDataStore.data.map { prefs ->
            ThemePreference.fromRaw(prefs[THEME_KEY])
        }

    suspend fun setThemePreference(context: Context, preference: ThemePreference) {
        context.applicationContext.ftthDataStore.edit { prefs ->
            prefs[THEME_KEY] = preference.name
        }
    }

    fun observeSessionUsername(context: Context): Flow<String?> =
        context.applicationContext.ftthDataStore.data.map { prefs ->
            prefs[SESSION_USER_KEY]?.takeIf { it.isNotBlank() }
        }

    suspend fun setSessionUsername(context: Context, username: String?) {
        context.applicationContext.ftthDataStore.edit { prefs ->
            if (username.isNullOrBlank()) {
                prefs.remove(SESSION_USER_KEY)
            } else {
                prefs[SESSION_USER_KEY] = username.trim().lowercase()
            }
        }
    }

    fun observeCasaOsConfig(context: Context): Flow<CasaOsConfig> =
        context.applicationContext.ftthDataStore.data.map { prefs ->
            CasaOsConfig(
                serverUrl = prefs[CASA_URL_KEY].orEmpty(),
                username = prefs[CASA_USER_KEY].orEmpty(),
                password = prefs[CASA_PASS_KEY].orEmpty(),
                rootPath = prefs[CASA_ROOT_KEY]?.takeIf { it.isNotBlank() }
                    ?: "/DATA/Collect Data Foto FTTH"
            )
        }

    suspend fun setCasaOsConfig(context: Context, config: CasaOsConfig) {
        context.applicationContext.ftthDataStore.edit { prefs ->
            prefs[CASA_URL_KEY] = config.serverUrl.trim()
            prefs[CASA_USER_KEY] = config.username.trim()
            prefs[CASA_PASS_KEY] = config.password
            prefs[CASA_ROOT_KEY] = config.rootPath.trim().ifBlank { "/DATA/Collect Data Foto FTTH" }
        }
    }

    fun observeCurrentPhotoIndex(context: Context): Flow<Int> =
        context.applicationContext.ftthDataStore.data.map { prefs ->
            (prefs[PHOTO_INDEX_KEY] ?: 0) + 1
        }

    suspend fun nextPhotoIndexNumber(context: Context): Int {
        var assigned = 1
        context.applicationContext.ftthDataStore.edit { prefs ->
            val current = prefs[PHOTO_INDEX_KEY] ?: 0
            assigned = current + 1
            prefs[PHOTO_INDEX_KEY] = assigned
        }
        return assigned
    }

    suspend fun peekNextPhotoIndex(context: Context): Int {
        val prefs = context.applicationContext.ftthDataStore.data.first()
        return (prefs[PHOTO_INDEX_KEY] ?: 0) + 1
    }
}
