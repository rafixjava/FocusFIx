package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.focusLockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focuslock_prefs",
)

data class StoredPreferences(
    val onboardingCompleted: Boolean = false,
    val monitoringEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastDayKey: String = "",
    val lastWallClockMs: Long = 0L,
    val lastElapsedMs: Long = 0L,
    val lastTimeZoneId: String = "",
    val debugTestPackage: String? = null,
    val debugTestLimitMs: Long = 0L,
    val strictModeEnabled: Boolean = false,
)

enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(raw: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == raw } ?: SYSTEM
    }
}

class FocusPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_DAY_KEY = stringPreferencesKey("last_day_key")
        val LAST_WALL_CLOCK_MS = longPreferencesKey("last_wall_clock_ms")
        val LAST_ELAPSED_MS = longPreferencesKey("last_elapsed_ms")
        val LAST_TIME_ZONE_ID = stringPreferencesKey("last_time_zone_id")
        val DEBUG_TEST_PACKAGE = stringPreferencesKey("debug_test_package")
        val DEBUG_TEST_LIMIT_MS = longPreferencesKey("debug_test_limit_ms")
        val STRICT_MODE_ENABLED = booleanPreferencesKey("strict_mode_enabled")
    }

    val preferencesFlow: Flow<StoredPreferences> = context.focusLockDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            StoredPreferences(
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                monitoringEnabled = prefs[Keys.MONITORING_ENABLED] ?: false,
                themeMode = ThemeMode.fromStorage(prefs[Keys.THEME_MODE]),
                lastDayKey = prefs[Keys.LAST_DAY_KEY] ?: "",
                lastWallClockMs = prefs[Keys.LAST_WALL_CLOCK_MS] ?: 0L,
                lastElapsedMs = prefs[Keys.LAST_ELAPSED_MS] ?: 0L,
                lastTimeZoneId = prefs[Keys.LAST_TIME_ZONE_ID] ?: "",
                debugTestPackage = prefs[Keys.DEBUG_TEST_PACKAGE]?.takeIf { it.isNotBlank() },
                debugTestLimitMs = prefs[Keys.DEBUG_TEST_LIMIT_MS] ?: 0L,
                strictModeEnabled = prefs[Keys.STRICT_MODE_ENABLED] ?: false,
            )
        }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.focusLockDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        context.focusLockDataStore.edit { it[Keys.MONITORING_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.focusLockDataStore.edit { it[Keys.THEME_MODE] = mode.storageValue }
    }

    suspend fun updateEngineClockCheckpoint(
        dayKey: String,
        wallClockMs: Long,
        elapsedMs: Long,
        timeZoneId: String,
    ) {
        context.focusLockDataStore.edit { prefs ->
            prefs[Keys.LAST_DAY_KEY] = dayKey
            prefs[Keys.LAST_WALL_CLOCK_MS] = wallClockMs
            prefs[Keys.LAST_ELAPSED_MS] = elapsedMs
            prefs[Keys.LAST_TIME_ZONE_ID] = timeZoneId
        }
    }

    suspend fun setDebugTestRule(packageName: String?, limitMs: Long) {
        context.focusLockDataStore.edit { prefs ->
            if (packageName.isNullOrBlank() || limitMs <= 0L) {
                prefs.remove(Keys.DEBUG_TEST_PACKAGE)
                prefs.remove(Keys.DEBUG_TEST_LIMIT_MS)
            } else {
                prefs[Keys.DEBUG_TEST_PACKAGE] = packageName
                prefs[Keys.DEBUG_TEST_LIMIT_MS] = limitMs
            }
        }
    }

    suspend fun setStrictModeEnabled(enabled: Boolean) {
        context.focusLockDataStore.edit { it[Keys.STRICT_MODE_ENABLED] = enabled }
    }

    suspend fun clearAll() {
        context.focusLockDataStore.edit { it.clear() }
    }
}
