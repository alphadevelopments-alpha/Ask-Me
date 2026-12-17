package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ask_me_preferences")

class UserPreferencesRepository(private val context: Context) {

    private val bootCache = context.getSharedPreferences("ask_me_boot_cache", Context.MODE_PRIVATE)

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_READ_REPLIES = booleanPreferencesKey("auto_read_replies")
        val FIRST_LAUNCH_AUTH_COMPLETED = booleanPreferencesKey("first_launch_auth_completed")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    fun getCachedThemeMode(): ThemeMode {
        val raw = bootCache.getString("theme_mode", null)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    fun getCachedFirstLaunchAuthCompleted(): Boolean {
        return bootCache.getBoolean("first_launch_auth_completed", false)
    }

    fun getCachedOnboardingCompleted(): Boolean {
        return bootCache.getBoolean("onboarding_completed", false)
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data
        .map { prefs ->
            val raw = prefs[Keys.THEME_MODE]
            ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
        }
        .onEach { mode ->
            if (bootCache.getString("theme_mode", null) != mode.name) {
                bootCache.edit().putString("theme_mode", mode.name).apply()
            }
        }

    val autoReadReplies: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_READ_REPLIES] ?: false
    }

    val firstLaunchAuthCompleted: Flow<Boolean> = context.dataStore.data
        .map { prefs ->
            prefs[Keys.FIRST_LAUNCH_AUTH_COMPLETED] ?: false
        }
        .onEach { completed ->
            if (bootCache.getBoolean("first_launch_auth_completed", false) != completed) {
                bootCache.edit().putBoolean("first_launch_auth_completed", completed).apply()
            }
        }

    val onboardingCompleted: Flow<Boolean> = context.dataStore.data
        .map { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] ?: false
        }
        .onEach { completed ->
            if (bootCache.getBoolean("onboarding_completed", false) != completed) {
                bootCache.edit().putBoolean("onboarding_completed", completed).apply()
            }
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        bootCache.edit().putString("theme_mode", mode.name).apply()
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAutoReadReplies(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_READ_REPLIES] = enabled
        }
    }

    suspend fun setFirstLaunchAuthCompleted(completed: Boolean) {
        bootCache.edit().putBoolean("first_launch_auth_completed", completed).apply()
        context.dataStore.edit { prefs ->
            prefs[Keys.FIRST_LAUNCH_AUTH_COMPLETED] = completed
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        bootCache.edit().putBoolean("onboarding_completed", completed).apply()
        context.dataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }
}
